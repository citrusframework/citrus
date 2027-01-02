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
import java.util.Set;

import org.citrusframework.lint.model.Diagnostic;
import org.citrusframework.lint.rules.Rule;
import org.citrusframework.lint.spi.NoHardcodedUrlsRule;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.citrusframework.lint.LintResult.Outcome.FINDINGS;
import static org.citrusframework.lint.LintResult.Outcome.INCOMPLETE;
import static org.citrusframework.lint.LintResult.Outcome.PASS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LintConfigTest {
    private static final Set<String> KNOWN = java.util.stream.Stream.concat(
            java.util.Arrays.stream(Rule.values()).map(Rule::id),
            java.util.stream.Stream.of("no-hardcoded-urls")).collect(java.util.stream.Collectors.toSet());

    @TempDir
    Path base;

    private final LintRunner runner = new LintRunner();

    private LintConfig read(String yaml) throws IOException {
        if (yaml != null) {
            Files.writeString(base.resolve(".citrus-lint.yaml"), yaml);
        }
        return LintConfig.read(base, KNOWN);
    }

    @Test
    void leavesEveryRuleAsItIsWithoutAConfigurationFile() throws IOException {
        assertEquals(LintConfig.none(), read(null));
        assertEquals(LintConfig.none(), read(""));
        assertEquals(LintConfig.none(), read("# only a comment\n"));
        assertTrue(read(null).apply(List.of()).isEmpty());
    }

    @Test
    void acceptsOffWithAndWithoutQuotesAndBothSeverities() throws IOException {
        var quoted = read("rules:\n  variable-undefined: 'off'\n  variable-duplicate: 'error'\n");
        assertTrue(quoted.disabledRules().contains("variable-undefined"));
        assertEquals(Rule.Severity.ERROR, quoted.apply(List.of(finding("variable-duplicate"))).getFirst().severity());

        var plain = read("rules:\n  variable-undefined: off\n  variable-duplicate: warning\n");
        assertTrue(plain.disabledRules().contains("variable-undefined"));
        assertEquals(Rule.Severity.WARNING, plain.apply(List.of(finding("variable-duplicate"))).getFirst().severity());
    }

    @Test
    void removesFindingsOfDisabledRulesAndReplacesSeverities() throws IOException {
        var config = read("rules:\n  variable-undefined: off\n  variable-duplicate: warning\n");
        var applied = config.apply(List.of(finding("variable-undefined"), finding("variable-duplicate"),
                finding("variable-undefined")));
        assertEquals(List.of("variable-duplicate"), applied.stream().map(finding -> finding.rule().id()).toList());
        assertEquals(Rule.Severity.WARNING, applied.getFirst().severity());
        assertEquals("test", applied.getFirst().message());
    }

    @Test
    void reportsInvalidConfigurationAsLintInput() throws IOException {
        for (String yaml : List.of(
                "rules: [unclosed",
                "unknown-key: {}",
                "rules: variable-undefined",
                "rules:\n  variable-undefined: maybe\n",
                "rules:\n  typo-rule: off\n",
                "rules:\n  lint-input: off\n",
                "rules:\n  dsl-parse-error: off\n",
                "rules:\n  1: off\n")) {
            var config = read(yaml);
            assertEquals(1, config.errors().size(), yaml);
            assertEquals(Rule.LINT_INPUT, config.errors().getFirst().rule(), yaml);
            assertTrue(config.disabledRules().isEmpty(), yaml);
        }
        assertEquals("The operational rule 'lint-input' cannot be configured", read(
                "rules:\n  lint-input: off\n").errors().getFirst().message());
        assertEquals("Unknown rule identifier 'typo-rule' in the lint rule configuration", read(
                "rules:\n  typo-rule: off\n").errors().getFirst().message());
    }

    @Test
    void disablesBuiltInRulesAndChangesTheirSeverity() throws IOException {
        var resources = Files.createDirectories(base.resolve("src/test/resources"));
        Files.writeString(resources.resolve("Order.citrus.yaml"), """
                name: Order
                actions:
                  - echo: {message: "${missing}"}
                """);
        assertEquals(List.of(Rule.VARIABLE_UNDEFINED), runner.run(LintRequest.defaults(base)).diagnostics()
                .stream().map(Diagnostic::rule).toList());

        Files.writeString(base.resolve(".citrus-lint.yaml"), "rules:\n  variable-undefined: off\n");
        var off = runner.run(LintRequest.defaults(base));
        assertEquals(PASS, off.outcome(), off::toString);
        assertTrue(off.diagnostics().isEmpty(), off::toString);

        Files.writeString(base.resolve(".citrus-lint.yaml"), "rules:\n  variable-undefined: warning\n");
        var warning = runner.run(LintRequest.defaults(base));
        assertEquals(PASS, warning.outcome(), warning::toString);
        assertEquals(0, warning.errors());
        assertEquals(1, warning.warnings(), warning::toString);

        var failOnWarning = new LintRequest(base, List.of(), List.of(), List.of(), List.of(), false, true);
        assertEquals(FINDINGS, runner.run(failOnWarning).outcome());
    }

    @Test
    void turnsCustomRulesOffAndReplacesTheirSeverity() throws IOException {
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
            var runner = new LintRunner(loader);
            assertEquals(1, runner.run(LintRequest.defaults(base)).warnings());

            Files.writeString(base.resolve(".citrus-lint.yaml"), "rules:\n  no-hardcoded-urls: off\n");
            var off = runner.run(LintRequest.defaults(base));
            assertEquals(PASS, off.outcome(), off::toString);
            assertEquals(0, off.warnings(), off::toString);

            Files.writeString(base.resolve(".citrus-lint.yaml"), "rules:\n  no-hardcoded-urls: error\n");
            var error = runner.run(LintRequest.defaults(base));
            assertEquals(FINDINGS, error.outcome(), error::toString);
            assertEquals(1, error.errors(), error::toString);
            assertEquals(0, error.warnings(), error::toString);
            assertEquals("no-hardcoded-urls", error.diagnostics().getFirst().rule().id());
        }
    }

    @Test
    void keepsTheCheckIncompleteWhenTheConfigurationIsInvalid() throws IOException {
        var resources = Files.createDirectories(base.resolve("src/test/resources"));
        Files.writeString(resources.resolve("Order.citrus.yaml"), "name: Order\nactions:\n  - echo: {message: hi}\n");
        Files.writeString(base.resolve(".citrus-lint.yaml"), "rules:\n  variable-undefined: maybe\n");
        var result = runner.run(LintRequest.defaults(base));
        assertEquals(INCOMPLETE, result.outcome());
        assertEquals(Rule.LINT_INPUT, result.diagnostics().getFirst().rule());
        assertTrue(result.diagnostics().getFirst().message().contains("Unknown severity"));
        assertTrue(result.diagnostics().getFirst().path().toString().endsWith(".citrus-lint.yaml"));
    }

    private static Diagnostic finding(String ruleId) {
        return Diagnostic.at(new org.citrusframework.lint.rules.CustomRule(ruleId, Rule.Severity.ERROR),
                Path.of("test.yaml"), "test");
    }
}
