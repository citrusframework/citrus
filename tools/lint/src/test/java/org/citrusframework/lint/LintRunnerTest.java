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

package org.citrusframework.lint;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

import org.citrusframework.lint.model.Diagnostic;
import org.citrusframework.lint.report.TextReport;
import org.citrusframework.lint.rules.Rule;
import org.citrusframework.lint.spi.NoHardcodedUrlsRule;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.api.parallel.Resources;

import static org.citrusframework.lint.LintResult.Outcome.FINDINGS;
import static org.citrusframework.lint.LintResult.Outcome.INCOMPLETE;
import static org.citrusframework.lint.LintResult.Outcome.PASS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class LintRunnerTest {
    @TempDir
    Path base;

    private final LintRunner runner = new LintRunner();

    private LintRequest request(List<Path> sources) {
        return new LintRequest(base, sources, List.of(), List.of(), List.of(), true, false);
    }

    @Test
    void loadsOnlyLocalPropertyNamesAtTheLoadAction() throws IOException {
        Path resources = Files.createDirectories(base.resolve("src/test/resources"));
        Files.writeString(resources.resolve("local.properties"), "color=blue");
        Path source = Files.writeString(resources.resolve("Order.citrus.yaml"), """
                name: Order
                actions:
                  - echo: {message: "${color}"}
                  - load: {properties: {file: 'classpath:local.properties'}}
                  - echo: {message: "${color}"}
                """);
        var result = runner.run(LintRequest.defaults(base));
        assertEquals(List.of(3), result.diagnostics().stream().map(Diagnostic::line).toList(), result::toString);
        Files.writeString(resources.resolve("LoadTest.xml"), """
                <test name="load"><actions>
                  <load><properties file="classpath:local.properties"/></load>
                  <echo message="${color}"/>
                </actions></test>
                """);
        assertEquals(1, runner.run(LintRequest.defaults(base)).errors());
        Files.writeString(base.resolve("outside.properties"), "color=red");
        Files.writeString(source, Files.readString(source).replace("local.properties", "../../../outside.properties"));
        assertEquals(2, runner.run(LintRequest.defaults(base)).errors());
    }

    @Test
    void resolvesOnlyKnownUriSchemesAndLocalEndpointBuilders() throws IOException {
        var resources = Files.createDirectories(base.resolve("src/test/resources"));
        var registrations = Files.createDirectories(resources.resolve("META-INF/citrus/endpoint/builder"));
        Files.writeString(registrations.resolve("custom"), "type=example.Builder");
        String yaml = """
                name: test
                endpoints:
                  - name: foo
                    custom: {beanName: bar}
                actions:
                  - createEndpoint: {name: inbox, type: 'direct:orders'}
                """;
        var nested = Files.createDirectory(resources.resolve("nested"));
        var file = Files.writeString(nested.resolve("Order.citrus.yaml"), yaml);
        assertEquals(PASS, runner.run(request(List.of(file))).outcome());
        var result = runner.run(LintRequest.defaults(base));
        assertEquals(PASS, result.outcome(), result::toString);
        var other = Files.createDirectories(base.resolve("other"));
        Files.writeString(other.resolve("Another.citrus.yaml"), yaml.replace("direct:", "typo:"));
        var invalid = runner.run(request(List.of(resources, other)));
        assertEquals(List.of(Rule.ENDPOINT_TYPE_UNKNOWN, Rule.ENDPOINT_TYPE_UNKNOWN),
                invalid.diagnostics().stream().map(Diagnostic::rule).toList(), invalid::toString);
    }

    @Test
    void resolvesTemplatesOfInlineContent() throws IOException {
        var resources = Files.createDirectories(base.resolve("src/test/resources"));
        Files.writeString(resources.resolve("Unrelated.citrus.yaml"), "name: [broken");
        Files.writeString(resources.resolve("print.citrus.template.yaml"), "name: print\nactions:\n  - echo: {message: hi}\n");
        String caller = "name: test\nactions:\n  - apply-template: {name: print}\n";
        var file = Path.of("src/test/resources/Order.citrus.yaml");
        var result = runner.runInline(LintRequest.defaults(base), file, caller);
        assertEquals(PASS, result.outcome(), result::toString);
        Files.writeString(resources.resolve("copy.citrus.template.yaml"), "name: print\nactions:\n  - echo: {message: hi}\n");
        result = runner.runInline(LintRequest.defaults(base), file, caller);
        assertEquals(List.of(Rule.TEMPLATE_AMBIGUOUS), result.diagnostics().stream().map(Diagnostic::rule).toList());

        // The stored template refers back to content that is not on disk.
        Files.writeString(resources.resolve("second.citrus.template.yaml"),
                "name: second\nactions:\n  - apply-template: {file: first.citrus.template.yaml}\n");
        result = runner.runInline(LintRequest.defaults(base), Path.of("src/test/resources/first.citrus.template.yaml"),
                "name: first\nactions:\n  - apply-template: {file: second.citrus.template.yaml}\n");
        assertEquals(List.of(Rule.TEMPLATE_CYCLE), result.diagnostics().stream().map(Diagnostic::rule).toList());
    }

    @Test
    @ResourceLock(Resources.LOCALE)
    void rendersIdenticalResultsAcrossInputOrder() throws IOException {
        var broken = Files.writeString(base.resolve("broken.yml"), "name: [sensitive");
        var payment = Files.writeString(base.resolve("PaymentTest.xml"),
                "<test name='payment'><actions><receive endpoint=\"paymentEndpoint\"/></actions></test>");
        var alias = Files.createSymbolicLink(base.resolve("alias.xml"), payment);
        for (String name : List.of("A", "B")) {
            String other = name.equals("A") ? "B" : "A";
            Files.writeString(base.resolve(name + ".citrus.template.yaml"),
                    "name: " + name + "\nactions:\n  - apply-template: {name: " + other + "}");
        }
        var sources = List.of(broken, alias, payment, base);
        var first = runner.run(request(sources));
        assertEquals(FINDINGS, first.outcome(), first::toString);
        assertEquals(3, first.yamlFiles());
        assertEquals(1, first.xmlFiles());
        assertEquals(List.of(Rule.TEMPLATE_CYCLE, Rule.ENDPOINT_UNRESOLVED, Rule.DSL_PARSE_ERROR),
                first.diagnostics().stream().map(Diagnostic::rule).toList());
        var report = TextReport.lines(first);
        assertFalse(report.toString().contains("sensitive"));
        var locale = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            var reversed = runner.run(request(sources.reversed()));
            assertEquals(first, reversed);
            assertEquals(report, TextReport.lines(reversed));
        } finally {
            Locale.setDefault(locale);
        }
        Files.writeString(payment, "<test name='payment'><actions><receive endpoint='other'/></actions></test>");
        var allowed = new LintRequest(base, List.of(payment), List.of(), List.of(), List.of("other"), true, false);
        assertEquals(PASS, runner.run(allowed).outcome());
    }

    @Test
    void loadsCustomRulesWithRunnerClassLoader() throws IOException {
        var rules = Files.createDirectories(base.resolve("rules/META-INF/citrus/lint/rule"));
        Files.writeString(rules.resolve("no-hardcoded-urls"), "type=" + NoHardcodedUrlsRule.class.getName());
        var resources = Files.createDirectories(base.resolve("src/test/resources"));
        Files.writeString(resources.resolve("Order.citrus.yaml"), """
                name: Order
                actions:
                  - echo: {message: "http://localhost:8080"}
                """);
        try (var loader = new URLClassLoader(new URL[] {base.resolve("rules").toUri().toURL()},
                getClass().getClassLoader())) {
            var result = new LintRunner(loader).run(LintRequest.defaults(base));
            assertEquals(1, result.warnings(), result::toString);
            assertEquals("no-hardcoded-urls", result.diagnostics().getFirst().rule().id());
        }
    }

    @Test
    void distinguishesOperationalFailuresFromFindings() throws IOException {
        assertEquals(PASS, runner.run(LintRequest.defaults(base)).outcome());
        var missing = runner.run(request(List.of(Path.of("src/test/resources"))));
        assertEquals(INCOMPLETE, missing.outcome());
        assertEquals(Rule.LINT_INPUT, missing.diagnostics().getFirst().rule());
        var blank = new LintRequest(base, List.of(), List.of(), List.of(" "), List.of(), false, false);
        assertEquals(Rule.LINT_INPUT, runner.run(blank).diagnostics().getFirst().rule());
        var failed = new LintRunner(new ClassLoader(null) { }).run(LintRequest.defaults(base));
        assertEquals(Rule.LINT_CATALOG, failed.diagnostics().getFirst().rule());
        var unreadable = Files.write(base.resolve("bad.yaml"), new byte[] {(byte) 0xff});
        var unknown = Files.writeString(base.resolve("unknown.yaml"), "name: t\nactions:\n  - echho: {message: sensitive}");
        var partial = runner.run(request(List.of(unreadable, unknown)));
        assertEquals(INCOMPLETE, partial.outcome());
        assertEquals(1, partial.errors(), partial::toString);
        assertEquals(List.of(Rule.LINT_IO, Rule.ACTION_UNKNOWN), partial.diagnostics().stream().map(Diagnostic::rule).toList());
        assertFalse(TextReport.lines(partial).toString().contains("sensitive"));
    }

    @Test
    void omitsValuesFromParserAndValidatorFailures() throws IOException {
        var xml = Files.writeString(base.resolve("bad.xml"), "<template name='t' global-context='sensitive'/>");
        var yaml = Files.writeString(base.resolve("bad.yml"), "sensitive: a\nsensitive: b");
        var result = runner.run(request(List.of(xml, yaml)));
        assertEquals(List.of(Rule.XML_SCHEMA_ERROR, Rule.DSL_PARSE_ERROR),
                result.diagnostics().stream().map(Diagnostic::rule).toList());
        assertFalse(TextReport.lines(result).toString().contains("sensitive"));
    }

    @Test
    void matchesPackagedAdapterGoldenReport() throws Exception {
        var fixtures = Path.of(getClass().getResource("/parity").toURI());
        var resources = Files.createDirectories(base.resolve("src/test/resources"));
        for (String name : List.of("OrderTest.citrus.yaml", "PaymentTest.xml")) {
            Files.copy(fixtures.resolve(name), resources.resolve(name));
        }
        var invalid = runner.run(request(List.of(resources)));
        var lines = TextReport.lines(invalid).stream().map(TextReport.Line::text).toList();
        assertEquals(Files.readAllLines(fixtures.resolve("expected.txt")), lines);
        assertEquals(FINDINGS, invalid.outcome());
        assertEquals(2, invalid.errors());
        assertEquals(0, invalid.warnings());

        Files.delete(resources.resolve("OrderTest.citrus.yaml"));
        Files.delete(resources.resolve("PaymentTest.xml"));
        for (String name : List.of("valid.citrus.yaml", "valid.citrus.xml")) {
            Files.copy(fixtures.resolve(name), resources.resolve(name));
        }
        var valid = runner.run(request(List.of(resources)));
        assertEquals(PASS, valid.outcome());
        assertEquals(List.of("Analyzing 1 YAML and 1 XML test files", "Validating Citrus DSL semantics",
                "Analyzed 2 files", "0 errors, 0 warnings"),
                TextReport.lines(valid).stream().map(TextReport.Line::text).toList());
    }
}
