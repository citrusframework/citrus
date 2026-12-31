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

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.citrusframework.lint.model.Diagnostic;
import org.citrusframework.lint.spi.BuiltInRuleContext;
import org.citrusframework.lint.spi.LintRule;

/** Runs the built-in rules that report on a single parsed file, like the custom rules. */
public final class BuiltInRules {
    private final FunctionChecks functionChecks = new FunctionChecks();
    private final List<LintRule> rules = List.of(
            new ActionUnknownRule(),
            new ContainerUnknownRule(),
            new EndpointTypeUnknownRule(),
            new ValidationMatcherRule(),
            new FunctionUnknownRule(functionChecks),
            new FunctionArityRule(functionChecks),
            new FunctionArgumentRule(functionChecks));

    /** Run the built-in rules for one file. A rule that fails is reported as lint-internal. */
    public List<Diagnostic> analyze(BuiltInRuleContext context) {
        var issues = new ArrayList<Diagnostic>();
        for (LintRule rule : rules) {
            try {
                List<Diagnostic> findings;
                synchronized (rule) {
                    findings = List.copyOf(rule.analyze(context));
                }
                findings.forEach(finding -> verify(rule, finding));
                issues.addAll(findings);
            } catch (Throwable e) {
                issues.add(Diagnostic.at(Rule.LINT_INTERNAL, context.file().path(),
                        "Built-in lint rule '" + rule.id() + "' failed: " + e.getClass().getName()));
            }
        }
        return issues;
    }

    private static void verify(LintRule rule, Diagnostic finding) {
        if (!rule.id().equals(finding.rule().id())) {
            throw new IllegalArgumentException("Finding does not use the rule identifier '" + rule.id() + "'");
        }
        Objects.requireNonNull(finding.severity());
        Objects.requireNonNull(finding.message());
        Objects.requireNonNull(finding.path());
    }
}
