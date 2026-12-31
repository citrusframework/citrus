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

package org.citrusframework.lint.rules;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.citrusframework.lint.analysis.Operation;
import org.citrusframework.lint.analysis.Operations;
import org.citrusframework.lint.catalog.CatalogBundle;
import org.citrusframework.lint.catalog.CatalogLoader;
import org.citrusframework.lint.model.ActionNode;
import org.citrusframework.lint.model.Diagnostic;
import org.citrusframework.lint.model.DslFile;
import org.citrusframework.lint.model.Source;
import org.citrusframework.lint.model.TestCase;
import org.citrusframework.lint.parser.Limits;
import org.citrusframework.lint.parser.Lowering;
import org.citrusframework.lint.parser.XmlParser;
import org.citrusframework.lint.parser.YamlParser;
import org.citrusframework.lint.spi.DefaultLintRuleContext;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ComponentRulesTest {
    private static CatalogBundle assets;
    private ComponentRules rules;
    private Operations operations;
    private Source source;

    @BeforeAll
    static void load() throws IOException {
        var loader = ComponentRulesTest.class.getClassLoader();
        try (var input = loader.getResourceAsStream("META-INF/citrus-lint/version.txt")) {
            assets = CatalogLoader.load(loader, new String(input.readAllBytes(), StandardCharsets.UTF_8).strip());
        }
    }

    @Test
    void checksXmlActionsAgainstTheTestActionsSchema() throws IOException {
        var dir = Path.of(System.getProperty("basedir", "."), "../../runtime/citrus-xml/src/test/resources/org/citrusframework/xml");
        for (String name : List.of("actions/input", "actions/java-class", "actions/purge-endpoints",
                "actions/trace-variables", "container/do-finally")) {
            var actions = parse(Files.readString(dir.resolve(name + ".citrus.it.xml"))).actions();
            assertFalse(actions.isEmpty(), name);
            actions.forEach(action -> assertTrue(rules.known(action, assets, false), name));
            actions.forEach(action -> assertEquals(List.of(), rules.endpointTypes(action, assets), name));
            actions.forEach(action -> assertEquals(List.of(), rules.endpointProperties(action, assets), name));
        }
        var unknown = parse("<test><actions><inpoot/></actions></test>").actions().getFirst();
        assertFalse(rules.known(unknown, assets, false));
        var receive = parse("""
                <test><actions><receive endpoint="direct:in">
                  <message><data>@typo()@</data></message>
                </receive></actions></test>
                """).actions().getFirst();
        assertEquals(List.of("matcher-unknown"), ids(rules.matchers(rules.matcherFields(receive), assets)));
        var yaml = parse("name: t\nactions: [{inpoot: {}}]").actions().getFirst();
        assertFalse(rules.known(yaml, assets, false));
    }

    @Test
    void preservesParallelActionBoundaries() {
        var action = parse("""
                name: t
                actions:
                  - parallel:
                      actions:
                        - echo: {message: "${one} ${two}"}
                        - echo: {message: "${three}"}
                """).actions().getFirst();
        var group = (Operation.Group) read(action).getLast();
        assertEquals(List.of(2, 1), group.groups().stream().map(branch -> branch.actions().size()).toList());
    }

    @Test
    void emitsOneSpecificFindingPerInvalidComponent() {
        String text = """
                name: t
                actions:
                  - echho: {message: "${ignored}"}
                  - createEndpoint: {name: a, type: typoo}
                  - receive:
                      endpoint: direct:in
                      message:
                        headers: {id: "@notEmpty()@"}
                        body: {data: 'echho: @typo()@'}
                  - send: {endpoint: "https://example.org", message: {body: {data: "@typo()@"}}}
                  - sequential: {actions: []}
                """;
        var actions = parse(text).actions();
        assertFalse(rules.known(actions.get(0), assets, false));
        assertEquals(List.of("container-unknown"), ids(rules.checkContainer(actions.get(0), assets)));
        assertEquals(List.of("endpoint-type-unknown"), ids(rules.endpointTypes(actions.get(1), assets)));
        var matcher = rules.matchers(rules.matcherFields(actions.get(2)), assets);
        assertEquals(List.of("matcher-unknown"), ids(matcher));
        assertEquals(text.indexOf("@typo"), matcher.getFirst().span().start());
        assertTrue(read(actions.get(3)).isEmpty());
        assertTrue(rules.checkContainer(actions.get(4), assets).isEmpty());
        assertTrue(((Operation.Write) read(actions.get(1)).getLast()).invalid());
    }

    @Test
    void scansExtractExpressionsBeforePublishingAnyOutputs() {
        var action = parse("""
                name: t
                actions:
                  - receive:
                      endpoint: direct:orders
                      extract:
                        header: [{name: "id-${header}", variable: index}]
                        body: [{path: "$.items[${index}]", variable: item}]
                """).actions().getFirst();
        assertEquals(List.of("header", "index", "+index", "+item"), symbols(action));
    }

    @Test
    void findsMatcherEndOutsideQuotedArguments() {
        String text = """
                name: t
                actions:
                  - receive:
                      endpoint: direct:orders
                      message:
                        body:
                          data: "@typo('user@example.org')@ @contains(')@ @fake()@')@ @oops(')@')@"
                """;
        var action = parse(text).actions().getFirst();
        var findings = rules.matchers(rules.matcherFields(action), assets);
        assertEquals(List.of("matcher-unknown", "matcher-unknown"), ids(findings));
        assertEquals(List.of("@typo('user@example.org')@", "@oops(')@')@"), findings.stream()
                .map(issue -> text.substring(issue.span().start(), issue.span().end())).toList());
    }

    @Test
    void selectsInputsAndIgnoresMetadataAndOpaqueScriptSubtrees() {
        var actions = parse("""
                name: t
                actions:
                  - echo: {description: "citrus:typo() ${ignored}", message: "${ok} @typo()@"}
                  - groovy: {script: {data: "citrus:typo() ${ignored}"}}
                  - receive:
                      endpoint: "${target}"
                      actor: "${actor}"
                      message: {body: {script: {data: "citrus:typo() ${ignored} @typo()@"}}}
                      validate: [{script: {data: "${ignored}"}}]
                  - echo: {message: "citrus:typo(${arg})"}
                """).actions();
        assertEquals(List.of("ok"), symbols(actions.get(0)));
        assertTrue(read(actions.get(1)).isEmpty());
        assertEquals(List.of("target"), symbols(actions.get(2)));
        assertEquals(List.of("arg"), symbols(actions.get(3)));
        assertEquals(List.of("function-unknown"), ids(functionFindings()));
    }

    @Test
    void keepsInputsBeforeWritesAndRetainsLoopAndCallSites() {
        var test = parse("""
                name: t
                variables: {id: "${initial}"}
                endpoints: [{direct: {asynchronous: {name: orders}}}]
                actions:
                  - create-variables: {variables: {key: "${id}"}}
                  - receive:
                      endpoint: orders
                      message: {body: {data: "${key}"}}
                      extract:
                        header: [{name: id, variable: id}]
                        body: [{path: $.value, variable: result}]
                  - repeat:
                      index: j
                      until: "${result}"
                      actions:
                        - applyTemplate: {file: example.yaml, parameters: {x: "${id}"}}
                """);
        assertEquals(List.of("initial", "+id"), symbols(operations.variable(test.variables().getFirst(), assets)));
        assertEquals(List.of("+@orders"), symbols(operations.endpoint(test.endpoints().getFirst(), assets)));
        assertEquals(List.of("id", "+key"), symbols(test.actions().getFirst()));
        assertEquals(List.of("@orders", "key", "+id", "+result"), symbols(test.actions().get(1)));
        var group = (Operation.Group) read(test.actions().getLast()).getFirst();
        assertEquals("j", group.index());
        assertEquals(List.of("result"), symbols(group.condition()));
        var branch = group.groups().getFirst();
        assertEquals("actions", branch.name());
        var call = (Operation.Call) branch.actions().getLast();
        assertEquals(group.node().groups().getFirst().actions().getFirst().span(), call.span());
        assertEquals("x", call.parameters().getFirst().text("name"));
        assertEquals(1, branch.actions().size());
        assertEquals(List.of("id", "+x"), symbols(call.bindings().get("x")));
    }

    @Test
    void checksOnlyCompatibleEndpointPropertiesAndStaticStartOutputs() {
        var actions = parse("""
                name: t
                actions:
                  - createEndpoint: {name: a, type: http-client, properties: {timeout: nope}}
                  - createEndpoint: {name: b, type: direct, properties: {timeout: nope}}
                  - createEndpoint: {name: c, type: http-client, properties: {timeout: "${wait}"}}
                  - testcontainers: {start: {kafka: {}}}
                  - testcontainers: {stop: {kafka: {}}}
                """).actions();
        assertEquals(List.of("dsl-schema-error", "+@a"), symbols(actions.get(0)));
        assertEquals(List.of("+@b"), symbols(actions.get(1)));
        assertEquals(List.of("wait", "+@c"), symbols(actions.get(2)));
        var writes = symbols(actions.get(3));
        assertTrue(writes.contains("+CITRUS_TESTCONTAINERS_KAFKA_HOST"));
        assertTrue(writes.stream().noneMatch(name -> name.contains("_SERVICE_")));
        assertTrue(read(actions.get(4)).isEmpty());
    }

    @Test
    void readsXmlExtractsAndNestedEndpointDeclarations() {
        var test = parse("""
                <test name="t"><endpoints><direct><synchronous name="sync"/></direct></endpoints>
                  <actions>
                    <create-endpoint><direct name="queue"/></create-endpoint>
                    <receive endpoint="queue"><extract>
                      <header name="source" variable="src"/><body path="$.id" variable="id"/>
                    </extract></receive>
                  </actions>
                </test>
                """);
        assertEquals(List.of("+@sync"), symbols(operations.endpoint(test.endpoints().getFirst(), assets)));
        assertEquals(List.of("+@queue"), symbols(test.actions().getFirst()));
        assertEquals(List.of("@queue", "+src", "+id"), symbols(test.actions().getLast()));
    }

    private List<Diagnostic> functionFindings() {
        var checks = new FunctionChecks();
        return checks.findings(new DefaultLintRuleContext(file, assets, List.of(), List.of(), operations.scanData()));
    }

    private DslFile file;

    private List<String> ids(List<Diagnostic> findings) {
        return findings.stream().map(d -> d.rule().id()).toList();
    }

    private List<Operation> read(ActionNode node) {
        return operations.read(node, assets);
    }

    private List<String> symbols(ActionNode node) {
        return symbols(read(node));
    }

    private List<String> symbols(List<Operation> items) {
        return items.stream().map(item -> switch (item) {
            case Operation.Read r -> (r.endpoint() ? "@" : "") + r.name();
            case Operation.Write w -> (w.endpoint() ? "+@" : "+") + w.name();
            case Operation.Finding f -> f.diagnostic().rule().id();
            default -> throw new AssertionError(item);
        }).toList();
    }

    private TestCase parse(String text) {
        boolean xml = text.startsWith("<");
        source = new Source(Path.of("test"), xml ? Source.Format.XML : Source.Format.YAML, text);
        rules = new ComponentRules(source);
        operations = new Operations(source);
        var parsed = xml ? XmlParser.parse(source, Limits.defaults()) : YamlParser.parse(source, Limits.defaults());
        file = (DslFile) Lowering.lower(source, parsed, DslFile.Kind.TEST, List.of());
        return (TestCase) file.root();
    }
}
