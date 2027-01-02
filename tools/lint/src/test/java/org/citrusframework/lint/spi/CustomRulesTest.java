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

package org.citrusframework.lint.spi;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.citrusframework.lint.LintRequest;
import org.citrusframework.lint.LintResult;
import org.citrusframework.lint.LintRunner;
import org.citrusframework.lint.model.ActionNode;
import org.citrusframework.lint.model.Diagnostic;
import org.citrusframework.lint.model.Span;
import org.citrusframework.lint.report.TextReport;
import org.citrusframework.lint.rules.Rule;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.citrusframework.lint.LintResult.Outcome.FINDINGS;
import static org.citrusframework.lint.LintResult.Outcome.INCOMPLETE;
import static org.citrusframework.lint.LintResult.Outcome.PASS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CustomRulesTest {
    private static final String URL_TEST = """
            name: Order
            actions:
              - http:
                  client: "http://localhost:8080"
              - sequential:
                  actions:
                    - echo: {message: "https://example.org"}
                    - echo: {message: "${missing}"}
            """;

    @TempDir
    Path base;

    @TempDir
    Path classpath;

    private ClassLoader original;
    private URLClassLoader loader;

    @BeforeEach
    void extendClasspath() throws IOException {
        original = Thread.currentThread().getContextClassLoader();
        loader = new URLClassLoader(new URL[] {classpath.toUri().toURL()}, original);
        Thread.currentThread().setContextClassLoader(loader);
    }

    @AfterEach
    void restoreClasspath() throws IOException {
        Thread.currentThread().setContextClassLoader(original);
        loader.close();
    }

    @Test
    void reportsCustomFindingsWithBuiltInFindings() throws IOException {
        register("no-hardcoded-urls", NoHardcodedUrlsRule.class.getName());
        source("Order.citrus.yaml", URL_TEST);

        var result = lint();

        assertEquals(FINDINGS, result.outcome(), result::toString);
        assertEquals(1, result.errors());
        assertEquals(2, result.warnings());
        assertEquals(List.of("no-hardcoded-urls", "no-hardcoded-urls", "variable-undefined"), ids(result));
        assertEquals(List.of(4, 7, 8), result.diagnostics().stream().map(Diagnostic::line).toList());
        var line = TextReport.diagnostic(result.diagnostics().getFirst());
        assertEquals(TextReport.Level.WARN, line.level());
        assertTrue(line.text().startsWith("src/test/resources/Order.citrus.yaml:[4,"), line::text);
        assertTrue(line.text().endsWith("warning [no-hardcoded-urls] Hardcoded URL 'http://localhost:8080'"), line::text);
    }

    @Test
    void checksXmlSuitesAndTemplates() throws IOException {
        register("no-hardcoded-urls", NoHardcodedUrlsRule.class.getName());
        source("OrderTest.xml", "<test name='order'><actions><echo><message>http://one</message></echo></actions></test>");
        source("print.citrus.template.yaml", "name: print\nactions:\n  - echo: {message: 'http://two'}\n");
        source("suite.citrus.yaml", """
                test-suite:
                  name: suite
                  beforeAll:
                    - echo: {message: 'http://three'}
                  tests:
                    - name: nested
                      actions:
                        - echo: {message: 'http://four'}
                      finally:
                        - echo: {message: 'http://five'}
                """);

        var result = lint();

        assertEquals(5, result.warnings(), result::toString);
        assertEquals(PASS, result.outcome(), result::toString);
    }

    @Test
    void checksInlineContent() throws IOException {
        register("no-hardcoded-urls", NoHardcodedUrlsRule.class.getName());
        var result = new LintRunner().runInline(LintRequest.defaults(base),
                Path.of("src/test/resources/Order.citrus.yaml"), URL_TEST);
        assertEquals(2, result.warnings(), result::toString);
    }

    @Test
    void providesFileCatalogAndExternalNames() throws IOException {
        register("context", ContextRule.class.getName());
        source("Order.citrus.yaml", "name: Order\nactions:\n  - echo: {message: hi}\n");
        var file = base.resolve("src/test/resources/Order.citrus.yaml").toRealPath();
        var request = new LintRequest(base, List.of(), List.of(), List.of("region"), List.of("payments-*"), true, false,
                Map.of(file, new LintRequest.Bindings(Set.of("orderId"), Set.of())));

        var result = new LintRunner().run(request);

        assertEquals(List.of("Order [echo] true [region, orderId] [payments-*]"),
                result.diagnostics().stream().map(Diagnostic::message).toList(), result::toString);
    }

    @Test
    void continuesAfterFailingRules() throws IOException {
        for (var rule : List.of(ThrowingRule.class, NullRule.class, ForeignIdRule.class, LinkageRule.class,
                NullMessageRule.class, AssertionRule.class)) {
            register(rule.getSimpleName(), rule.getName());
        }
        register("no-hardcoded-urls", NoHardcodedUrlsRule.class.getName());
        source("Order.citrus.yaml", URL_TEST);

        var result = lint();

        assertEquals(INCOMPLETE, result.outcome());
        assertEquals(1, result.errors());
        assertEquals(2, result.warnings());
        var failures = messages(result);
        assertEquals(6, failures.size(), failures::toString);
        assertTrue(failures.contains("Custom lint rule 'throwing-rule' failed: java.lang.IllegalStateException"), failures::toString);
        assertTrue(failures.contains("Custom lint rule 'assertion-rule' failed: java.lang.AssertionError"), failures::toString);
        // Exception messages can quote test content.
        assertFalse(TextReport.lines(result).toString().contains("sensitive"));
    }

    @Test
    void reportsRulesThatCannotBeLoaded() throws IOException {
        register("absent", "com.example.AbsentRule");
        register("no-rule", String.class.getName());
        register("built-in", BuiltInIdRule.class.getName());
        register("bad-id", BadIdRule.class.getName());
        register("first", NoHardcodedUrlsRule.class.getName());
        register("second", NoHardcodedUrlsRule.class.getName());
        Files.writeString(classpath.resolve("META-INF/citrus/lint/rule/untyped"), "name=foo");
        source("Order.citrus.yaml", URL_TEST);

        var result = lint();

        assertEquals(INCOMPLETE, result.outcome());
        assertEquals(1, result.errors());
        assertEquals(2, result.warnings(), result::toString);
        var failures = messages(result);
        assertEquals(6, failures.size(), failures::toString);
        for (String name : List.of("absent", "no-rule", "built-in", "bad-id", "second", "untyped")) {
            assertTrue(failures.stream().anyMatch(message ->
                    message.startsWith("Cannot load custom lint rule '" + name + "': ")), failures::toString);
        }
    }

    @Test
    void loadsRulesOncePerRunner() throws IOException {
        register("counting", CountingRule.class.getName());
        source("One.citrus.yaml", URL_TEST);
        source("Two.citrus.yaml", URL_TEST);
        CountingRule.instances = 0;
        var runner = new LintRunner();
        runner.run(LintRequest.defaults(base));
        runner.run(LintRequest.defaults(base));
        assertEquals(1, CountingRule.instances);
    }

    @Test
    void sanitizesLoadFailuresAndDoesNotRegisterInvalidRules() throws IOException {
        for (var rule : List.of(ThrowingIdRule.class, ThrowingDescriptionRule.class,
                ThrowingConstructorRule.class, ErrorIdRule.class)) {
            register(rule.getSimpleName(), rule.getName());
        }
        source("Order.citrus.yaml", "name: Order\nactions:\n  - echo: {message: hi}\n");

        var result = lint();

        assertEquals(INCOMPLETE, result.outcome(), result::toString);
        var failures = messages(result);
        assertEquals(4, failures.size(), failures::toString);
        assertEquals(4, result.diagnostics().size(), result::toString);
        for (String failure : List.of(
                "Cannot load custom lint rule 'ThrowingIdRule': java.lang.IllegalStateException",
                "Cannot load custom lint rule 'ThrowingDescriptionRule': java.lang.IllegalStateException",
                "Cannot load custom lint rule 'ThrowingConstructorRule': org.citrusframework.exceptions.CitrusRuntimeException",
                "Cannot load custom lint rule 'ErrorIdRule': java.lang.AssertionError")) {
            assertTrue(failures.contains(failure), failures::toString);
        }
        // Exception messages can contain test content.
        assertFalse(TextReport.lines(result).toString().contains("sensitive"));
    }

    private void register(String name, String type) throws IOException {
        var directory = Files.createDirectories(classpath.resolve("META-INF/citrus/lint/rule"));
        Files.writeString(directory.resolve(name), "type=" + type);
    }

    private void source(String name, String content) throws IOException {
        Files.writeString(Files.createDirectories(base.resolve("src/test/resources")).resolve(name), content);
    }

    private LintResult lint() {
        return new LintRunner().run(LintRequest.defaults(base));
    }

    private static List<String> ids(LintResult result) {
        return result.diagnostics().stream().map(issue -> issue.rule().id()).toList();
    }

    private static List<String> messages(LintResult result) {
        return result.diagnostics().stream().filter(issue -> issue.rule() == Rule.LINT_CUSTOM_RULE)
                .map(Diagnostic::message).toList();
    }

    abstract static class TestRule implements LintRule {
        private final String id;

        TestRule(String id) {
            this.id = id;
        }

        @Override
        public String id() {
            return id;
        }

        @Override
        public Rule.Severity severity() {
            return Rule.Severity.WARNING;
        }

        @Override
        public String description() {
            return "Test rule";
        }

        @Override
        public List<Diagnostic> analyze(LintRuleContext context) {
            return List.of();
        }
    }

    public static class ContextRule extends TestRule {
        public ContextRule() {
            super("context-rule");
        }

        @Override
        public List<Diagnostic> analyze(LintRuleContext context) {
            try {
                String message = context.file().root().name() + " "
                        + context.file().actions().stream().map(ActionNode::kind).toList() + " "
                        + context.catalog().entries("actions").has("echo") + " "
                        + context.externalVariables() + " " + context.externalEndpoints();
                return List.of(context.diagnostic(severity(), id(), new Span(context.source().path(), 0, 4), message));
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    public static class ThrowingRule extends TestRule {
        public ThrowingRule() {
            super("throwing-rule");
        }

        @Override
        public List<Diagnostic> analyze(LintRuleContext context) {
            throw new IllegalStateException("sensitive");
        }
    }

    public static class NullRule extends TestRule {
        public NullRule() {
            super("null-rule");
        }

        @Override
        public List<Diagnostic> analyze(LintRuleContext context) {
            return new ArrayList<>(Arrays.asList((Diagnostic) null));
        }
    }

    public static class NullMessageRule extends TestRule {
        public NullMessageRule() {
            super("null-message-rule");
        }

        @Override
        public List<Diagnostic> analyze(LintRuleContext context) {
            return List.of(context.diagnostic(severity(), id(), new Span(context.source().path(), 0, 1), null));
        }
    }

    public static class ForeignIdRule extends TestRule {
        public ForeignIdRule() {
            super("foreign-id-rule");
        }

        @Override
        public List<Diagnostic> analyze(LintRuleContext context) {
            return List.of(Diagnostic.at(Rule.VARIABLE_UNDEFINED, context.source().path(), "sensitive"));
        }
    }

    public static class LinkageRule extends TestRule {
        public LinkageRule() {
            super("linkage-rule");
        }

        @Override
        public List<Diagnostic> analyze(LintRuleContext context) {
            throw new NoSuchMethodError("sensitive");
        }
    }

    public static class AssertionRule extends TestRule {
        public AssertionRule() {
            super("assertion-rule");
        }

        @Override
        public List<Diagnostic> analyze(LintRuleContext context) {
            throw new AssertionError("sensitive");
        }
    }

    public static class BuiltInIdRule extends TestRule {
        public BuiltInIdRule() {
            super("variable-undefined");
        }
    }

    public static class BadIdRule extends TestRule {
        public BadIdRule() {
            super("Bad Id");
        }
    }

    public static class ThrowingIdRule extends TestRule {
        public ThrowingIdRule() {
            super("throwing-id");
        }

        @Override
        public String id() {
            throw new IllegalStateException("sensitive");
        }
    }

    public static class ThrowingDescriptionRule extends TestRule {
        public ThrowingDescriptionRule() {
            super("throwing-description");
        }

        @Override
        public String description() {
            throw new IllegalStateException("sensitive");
        }

        @Override
        public List<Diagnostic> analyze(LintRuleContext context) {
            return List.of(context.diagnostic(severity(), id(),
                    new Span(context.source().path(), 0, 1), "ran"));
        }
    }

    public static class ThrowingConstructorRule extends TestRule {
        public ThrowingConstructorRule() {
            super("throwing-constructor");
            throw new IllegalStateException("sensitive");
        }
    }

    public static class ErrorIdRule extends TestRule {
        public ErrorIdRule() {
            super("error-id");
        }

        @Override
        public String id() {
            throw new AssertionError("sensitive");
        }
    }

    public static class CountingRule extends TestRule {
        static int instances;

        public CountingRule() {
            super("counting-rule");
            instances++;
        }
    }
}
