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

package org.citrusframework.lint.schema;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.citrusframework.lint.catalog.CatalogBundle;
import org.citrusframework.lint.catalog.CatalogLoader;
import org.citrusframework.lint.model.ActionNode;
import org.citrusframework.lint.model.Diagnostic;
import org.citrusframework.lint.model.DslFile;
import org.citrusframework.lint.model.DslFile.Kind;
import org.citrusframework.lint.model.Source;
import org.citrusframework.lint.model.Suite;
import org.citrusframework.lint.model.Template;
import org.citrusframework.lint.model.TestCase;
import org.citrusframework.lint.parser.Limits;
import org.citrusframework.lint.parser.Lowering;
import org.citrusframework.lint.parser.XmlParser;
import org.citrusframework.lint.parser.YamlParser;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SchemaChecksTest {
    private static CatalogBundle assets;
    private final List<Diagnostic> issues = new ArrayList<>();

    @BeforeAll
    static void load() throws IOException {
        var loader = SchemaChecksTest.class.getClassLoader();
        try (var input = loader.getResourceAsStream("META-INF/citrus-lint/version.txt")) {
            assets = CatalogLoader.load(loader, new String(input.readAllBytes(), StandardCharsets.UTF_8).strip());
        }
    }

    @Test
    void acceptsLoaderActionExamples() {
        var dir = Path.of(System.getProperty("basedir", "."), "../../runtime/citrus-yaml/src/test/resources/org/citrusframework/yaml");
        assertAll("YAML actions",
                () -> example(dir, "container/iterate.citrus.it.yaml", Kind.TEST),
                () -> example(dir, "actions/purge-endpoints.citrus.it.yaml", Kind.TEST),
                () -> example(dir, "container/wait-for.citrus.it.yaml", Kind.TEST),
                () -> example(dir, "actions/receive.citrus.it.yaml", Kind.TEST));
    }

    @Test
    void acceptsRuntimeYamlBindings() {
        check("""
                name: bindings
                endpoints:
                  - direct: {name: inbox, queue-name: incoming, auto-create-queue: true}
                  - rmi: {server: {name: service, remote-interfaces: example.Service, create-registry: true}}
                  - rmi: {client: {name: caller, host: localhost, port: 2199}}
                actions:
                  - jbang: {command: version, args: [{value: "--verbose"}]}
                  - testcontainers: {compose: {down: {}}}
                  - purgeQueues: {queue: incoming}
                  - sql: {dataSource: db, statements: [{statement: query}], ignoreErrors: "true"}
                  - http: {client: client, sendRequest: {fork: "false", GET: {}}}
                  - createEndpoint: {type: direct, properties: {queue-name: incoming, timeout: 2000}}
                """, Kind.TEST);
        assertTrue(issues.isEmpty(), issues::toString);
    }

    @Test
    void rejectsInvalidRuntimeYamlBindings() {
        for (var field : List.of(
                "actions: [{jbang: {args: [{name: flag}]}}]",
                "actions: [{jbang: {systemProperties: [{value: x}]}}]",
                "actions: [{sql: {dataSource: db, statements: [{statement: query}], ignoreErrors: 'invalid'}}]",
                "actions: [{createEndpoint: {type: direct, properties: {timeout: [1]}}}]",
                "actions: []\nendpoints: [{rmi: {client: {bad: value}}}]",
                "actions: []\nendpoints: [{direct: {queue-typo: incoming}}]")) {
            check("name: t\n" + field, Kind.TEST);
            assertTrue(issues.stream().anyMatch(issue -> issue.rule().id().equals("dsl-schema-error")), field);
        }
    }

    @Test
    void acceptsGraphQlAndGrpcXmlActions() throws IOException {
        for (var endpoint : List.of("graphql", "grpc")) {
            var dir = Path.of(System.getProperty("basedir", "."), "../../endpoints/citrus-" + endpoint,
                    "src/test/resources/org/citrusframework", endpoint, "integration");
            example(dir, endpoint + "-xml.citrus.it.xml", Kind.TEST);
            assertTrue(assets.isXmlAction(endpoint));
        }
    }

    @Test
    void rejectsMalformedQuotedIntegers() {
        for (String value : List.of("5.0", "1e2", "1_0", "none")) {
            check("name: t\nactions: [{iterate: {step: '" + value + "', times: 1, actions: []}}]", Kind.TEST);
            assertIssue("dsl-schema-error");
        }
    }

    @Test
    void normalizesOnlyDslFieldsAndRetainsValidSiblings() {
        String yaml = """
                name: t
                variables: {My_ID: abc}
                actions:
                  - echo: {message: "${My_ID}"}
                  - send:
                      endpoint: queue
                      message:
                        headers: {X-Custom_ID: yes}
                  - create-variables: {variables: {myId: 1}}
                """;
        var test = (TestCase) check(yaml, Kind.TEST);
        assertEquals("My_ID", test.variables().getFirst().text("name"));
        var echo = test.actions().getFirst();
        assertEquals(yaml.indexOf('$'), echo.field("message").orElseThrow().offset(0));
        assertEquals("X-Custom_ID", test.actions().get(1).field("message").orElseThrow()
                .entries("headers").getFirst().key());
        assertEquals("create-variables", test.actions().getLast().kind());
        assertTrue(issues.isEmpty(), issues::toString);
        var xml = (TestCase) check("<test><actions><echo message='${My_ID}'/></actions></test>", Kind.TEST);
        assertEquals(echo.kind(), xml.actions().getFirst().kind());
        assertTrue(issues.isEmpty(), issues::toString);

        var invalid = (TestCase) check("name: t\nactions:\n  - echo: {}\n  - echo: {message: ok}", Kind.TEST);
        assertIssue("dsl-schema-error");
        assertEquals(3, issues.getFirst().line());
        assertEquals(1, invalid.actions().stream().filter(action -> !action.invalid()).count());
        check("name: t\nactions: [{apply-template: {}}]", Kind.TEST);
        assertIssue("dsl-schema-error");
        check("<test><actions><apply-template/></actions></test>", Kind.TEST);
        assertIssue("xml-schema-error");
        check("<test><actions><send/></actions></test>", Kind.TEST);
        assertIssue("xml-schema-error");
        check("name: t\ntest-suite: {tests: [{name: t}]}", Kind.SUITE);
        assertIssue("dsl-root-error");
        check("<test-suite><tests><test name='t'><before-all/></test></tests></test-suite>", Kind.SUITE);
        assertIssue("dsl-root-error");
        check("<test xmlns='urn:other'/>", Kind.TEST);
        assertIssue("dsl-root-error");
        check("test-suite: {before-all: [], beforeAll: [], tests: [{name: t}]}", Kind.SUITE);
        assertIssue("dsl-schema-error");
    }

    @Test
    void locatesIndividualInvalidFields() {
        String yaml = "name: t\nactions:\n  - myAction: {}\n  - echo: {bad: value, message: ok}";
        check(yaml, Kind.TEST);
        assertEquals(List.of(yaml.indexOf("myAction"), yaml.indexOf("bad")),
                issues.stream().map(issue -> issue.span().start()).sorted().toList(), issues::toString);
        check("actions: []", Kind.TEST);
        assertIssue("dsl-schema-error");
        check("name: t\nvariables: [{value: test}]", Kind.TEST);
        assertIssue("dsl-schema-error");
        check("test-suite: {tests: [{name: t, before-all: []}]}", Kind.SUITE);
        assertIssue("dsl-root-error");
        check("<test><actions><echo xmlns='urn:other'/></actions></test>", Kind.TEST);
        assertIssue("dsl-root-error");
        String xml = "<test status='abc'/>";
        check(xml, Kind.TEST);
        assertIssue("xml-schema-error");
        assertEquals(xml.indexOf("abc"), issues.getFirst().span().start());
        check("<test><actions><conditional when='true'><tests/></conditional></actions></test>", Kind.TEST);
        assertIssue("dsl-root-error");
    }

    @Test
    void preservesBranchBoundariesAndTemplateMode() {
        var template = (Template) check("""
                name: local
                global-context: false
                parameters: {myKey: abc}
                actions:
                  - async:
                      actions: [{echo: {message: test}}]
                      error: [{echo: {message: error}}]
                      success: [{echo: {message: ok}}]
                """, Kind.TEMPLATE);
        assertTrue(issues.isEmpty(), issues::toString);
        assertFalse(template.globalContext());
        assertEquals("myKey", template.parameters().getFirst().text("name"));
        assertEquals("abc", template.parameters().getFirst().text("value"));
        assertEquals(List.of("actions", "error", "success"), template.actions().getFirst().groups()
                .stream().map(ActionNode.Group::name).toList());
    }

    @Test
    void readsYamlContextFlagsConsistently() {
        for (String flag : List.of("FALSE", "off", "no", "true", "ON", "Yes")) {
            var template = (Template) check("name: t\nglobal-context: " + flag + "\nactions: []", Kind.TEMPLATE);
            assertTrue(issues.isEmpty(), issues::toString);
            assertEquals(List.of("true", "ON", "Yes").contains(flag), template.globalContext(), flag);
        }
    }

    @Test
    void rejectsInvalidFieldSpellings() {
        for (String field : List.of("actions-", "actions--", "Actions")) {
            var test = (TestCase) check("name: t\n" + field + ": [{echo: {message: ok}}]", Kind.TEST);
            assertIssue("dsl-schema-error");
            assertTrue(test.actions().isEmpty());
        }
    }

    @Test
    void readsLoaderExamples() throws IOException {
        for (String format : List.of("yaml", "xml")) {
            var dir = Path.of(System.getProperty("basedir", "."), "../../runtime/citrus-" + format + "/src/test/resources/org/citrusframework/" + format);
            var suite = (Suite) example(dir, "multi/hooks.citrus.it." + format, Kind.SUITE);
            assertEquals(3, suite.tests().size());
            assertEquals(1, suite.beforeAll().size());
            var template = (Template) example(dir, "template." + format, Kind.TEMPLATE);
            assertEquals("message", template.parameters().getFirst().text("name"));
            var calls = (TestCase) example(dir, "actions/apply-template.citrus.it." + format, Kind.TEST);
            ActionNode call = calls.actions().getLast();
            assertTrue(call.text("file").startsWith("classpath:"));
            assertEquals("Citrus rocks!", call.entries("parameters").getFirst().text("value"));
            var nested = (TestCase) example(dir, "container/conditional.citrus.it." + format, Kind.TEST);
            assertEquals("echo", nested.actions().getFirst().groups().getFirst().actions().getFirst().kind());
        }
    }

    private DslFile.Root example(Path dir, String file, Kind kind) throws IOException {
        var root = check(Files.readString(dir.resolve(file)), kind);
        assertTrue(issues.isEmpty(), () -> file + issues);
        return root;
    }

    private void assertIssue(String rule) {
        assertEquals(List.of(rule), issues.stream().map(issue -> issue.rule().id()).toList(), issues::toString);
    }

    private DslFile.Root check(String text, Kind kind) {
        issues.clear();
        boolean xml = text.startsWith("<");
        var source = new Source(Path.of("sample"), xml ? Source.Format.XML : Source.Format.YAML, text);
        var parsed = xml ? XmlParser.parse(source, Limits.defaults()) : YamlParser.parse(source, Limits.defaults());
        issues.addAll(parsed.diagnostics());
        if (parsed.root().isEmpty()) {
            return null;
        }
        issues.addAll(SchemaChecks.validate(parsed, kind, assets));
        return Lowering.lower(source, parsed, kind, issues).root();
    }
}
