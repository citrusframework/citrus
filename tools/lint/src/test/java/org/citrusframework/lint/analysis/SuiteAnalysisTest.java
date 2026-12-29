/*
 * Copyright the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.citrusframework.lint.analysis;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;

import org.citrusframework.lint.LintRequest;
import org.citrusframework.lint.catalog.CatalogBundle;
import org.citrusframework.lint.catalog.CatalogLoader;
import org.citrusframework.lint.model.DslFile;
import org.citrusframework.lint.model.Source;
import org.citrusframework.lint.parser.Limits;
import org.citrusframework.lint.parser.Lowering;
import org.citrusframework.lint.parser.XmlParser;
import org.citrusframework.lint.parser.YamlParser;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SuiteAnalysisTest {
    private static CatalogBundle assets;

    @BeforeAll
    static void load() throws IOException {
        var loader = SuiteAnalysisTest.class.getClassLoader();
        try (var input = loader.getResourceAsStream("META-INF/citrus-lint/version.txt")) {
            assets = CatalogLoader.load(loader, new String(input.readAllBytes(), StandardCharsets.UTF_8).strip());
        }
    }

    @Test
    void isolatesTestVariablesAndModelsCleanup() {
        String suite = """
                test-suite:
                  name: suite
                  before-all: %s
                  before-each: %s
                  after-all: %s
                  tests:
                    - name: A
                      actions: %s
                    - name: B
                      actions: [{echo: {message: "${id}"}}]
                """;
        String write = "[{create-variables: {variables: {id: value}}}]";
        String read = "[{echo: {message: \"${id}\"}}]";
        assertAll(
                () -> assertEquals(List.of("variable-undefined"), check(suite.formatted("[]", "[]", "[]", write))),
                () -> assertTrue(check(suite.formatted(write, "[]", read, "[]")).isEmpty()),
                () -> assertEquals(List.of("variable-undefined"), check(suite.formatted("[]", write, read, "[]"))),
                () -> assertEquals(List.of("variable-possibly-undefined"), check("""
                        name: standalone
                        actions:
                          - echo: {message: "${citrus.test.id}"}
                          - create-variables: {variables: {id: value}}
                        finally:
                          - echo: {message: "${id}"}
                        """)));
    }

    @Test
    void definesVariablesStoredByInputActions() {
        assertTrue(check("""
                name: t
                actions:
                  - input: {variable: answer}
                  - input: {}
                  - echo: {message: "${answer} ${userinput}"}
                """).isEmpty());
        assertEquals(List.of("variable-undefined"), check("""
                name: t
                actions:
                  - input: {variable: answer}
                  - echo: {message: "${userinput}"}
                """));
    }

    @Test
    void initializesBeforeHooksAndKeepsCleanupOnFailurePaths() {
        assertEquals(List.of("variable-possibly-undefined"), check("""
                <test-suite name="suite">
                  <before-all>
                    <echo><message>${citrus.test.name} ${citrus.test.package}</message></echo>
                    <create-variables><variable name="id" value="file"/></create-variables>
                  </before-all>
                  <before-each><echo><message>${local} ${citrus.test.id}</message></echo></before-each>
                  <after-each><echo><message>${id} ${late}</message></echo></after-each>
                  <tests>
                    <test name="A">
                      <variables>
                        <variable name="id" value="override"/>
                        <variable name="local" value="${id}"/>
                      </variables>
                      <actions>
                        <echo><message>${local}</message></echo>
                        <create-variables><variable name="late" value="done"/></create-variables>
                      </actions>
                    </test>
                  </tests>
                </test-suite>
                """));
    }

    @Test
    void distinguishesFileAndSiblingEndpoints() {
        assertEquals(List.of("endpoint-possibly-unresolved"), check("""
                test-suite:
                  name: suite
                  before-all:
                    - create-endpoint: {direct: {name: shared}}
                  tests:
                    - name: A
                      endpoints: [{direct: {asynchronous: {name: orders}}}]
                      actions:
                        - receive: {endpoint: orders}
                    - name: B
                      actions:
                        - receive: {endpoint: shared}
                        - receive: {endpoint: orders}
                """));
    }

    @Test
    void readsKafkaSendOperation() {
        assertAll(
                () -> assertEquals(List.of("endpoint-unresolved", "variable-undefined", "variable-undefined"), check("""
                        <test name="kafka"><actions>
                          <kafka><send endpoint="unknown" key="${missingKey}">
                            <message><body><data>${missingBody}</data></body></message>
                            <extract><header name="id" variable="orderId"/></extract>
                          </send></kafka>
                          <echo><message>${orderId}</message></echo>
                        </actions></test>
                        """).stream().sorted().toList()),
                () -> assertEquals(List.of("endpoint-unresolved", "variable-undefined", "variable-undefined",
                        "variable-undefined"), check("""
                        name: kafka
                        actions:
                          - kafka:
                              send:
                                endpoint: unknown
                                key: "${missingKey}"
                                headers: [{name: id, value: "${missingHeader}"}]
                                body: {data: "${missingBody}"}
                                extract: {header: [{name: id, variable: orderId}]}
                          - echo: {message: "${orderId}"}
                        """).stream().sorted().toList()));
    }

    @Test
    void readsActionOutputsAfterExtractionAndResolvesSegmentPaths() {
        assertEquals(List.of("variable-undefined"), check("""
                <test name="outputs"><actions>
                  <soap><receive-response><extract><header name="id" variable="token"/></extract></receive-response></soap>
                  <receive endpoint="direct:in">
                    <validate path="$.name" value="@variable('name')@"/>
                    <extract><body path="//order" variable="${order}"/></extract>
                  </receive>
                  <kubernetes><execute><list-pods>
                    <validate path="$.id" value="@variable('pod')@"/>
                  </list-pods></execute></kubernetes>
                  <transform variable="result"/>
                  <echo><message>${token} ${name} ${pod} ${order.jsonPath($.id)} ${result.xpath(//item)} ${missing.xpath(//id)}</message></echo>
                </actions></test>
                """));
    }

    @Test
    void modelsServerSettingsAndSeleniumOutputsOnlyForProducers() {
        assertEquals(List.of("variable-undefined", "variable-undefined"), check("""
                name: outputs
                endpoints:
                  - http: {server: {name: probe, autoStart: true}}
                  - http: {client: {name: client}}
                actions:
                  - selenium: {javascript: {variable: heading}}
                  - selenium: {cookies: {command: read, variable: cookie}}
                  - selenium: {extract: {value: title, variable: title}}
                  - selenium: {cookies: {command: verify, variable: other}}
                  - echo: {message: "${probe.port} ${probe.url} ${heading} ${cookie} ${title} ${client.port} ${other}"}
                """));
    }

    @Test
    void modelsSavedReplyOfCamelCliSend() {
        assertEquals(List.of("variable-use-before-declaration", "variable-undefined"), check("""
                name: outputs
                actions:
                  - echo: {message: "${reply}"}
                  - camel: {cli: {cmd: {send: {integration: quote, saveReply: reply, body: {data: Hello}}}}}
                  - echo: {message: "${reply} ${missing}"}
                """));
        assertEquals(List.of("variable-undefined"), check("""
                <test name="outputs"><actions>
                  <camel><cli><cmd><send integration="quote" save-reply="reply"><body><data>Hello</data></body></send></cmd></cli></camel>
                  <echo><message>${reply} ${missing}</message></echo>
                </actions></test>
                """));
    }

    @Test
    void defersRegisteredCleanupAndExposesTimerIndexInBody() {
        assertEquals(List.of("variable-possibly-undefined"), check("""
                name: timing
                actions:
                  - doFinally:
                      actions: [{echo: {message: "${late}"}}]
                  - timer:
                      id: ticks
                      actions: [{echo: {message: "${ticks-index}"}}]
                  - createVariables: {variables: {late: done}}
                """));
    }

    private List<String> check(String text) {
        boolean xml = text.startsWith("<");
        var source = new Source(Path.of("test"), xml ? Source.Format.XML : Source.Format.YAML, text);
        var parsed = xml ? XmlParser.parse(source, Limits.defaults()) : YamlParser.parse(source, Limits.defaults());
        var kind = text.contains("test-suite") ? DslFile.Kind.SUITE : DslFile.Kind.TEST;
        var file = Lowering.lower(source, parsed, kind, List.of());
        var seed = State.seed(LintRequest.defaults(Path.of(".")));
        return SuiteAnalysis.check(file, seed, (call, state) -> { throw new AssertionError(); }, assets)
                .stream().map(d -> d.rule().id()).toList();
    }
}
