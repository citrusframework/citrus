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

import java.util.List;

import org.citrusframework.lint.model.Diagnostic;
import org.citrusframework.lint.spi.LintRule;
import org.citrusframework.lint.spi.LintRuleContext;

/** Base for the function rules, which share the parsing and schema lookup of one file. */
abstract class FunctionRule implements LintRule {
    private final FunctionChecks checks;
    private final String id;
    private final Rule.Severity severity;
    private final String description;

    FunctionRule(FunctionChecks checks, Rule rule, String description) {
        this.checks = checks;
        this.id = rule.id();
        this.severity = rule.severity();
        this.description = description;
    }

    @Override
    public final String id() {
        return id;
    }

    @Override
    public final Rule.Severity severity() {
        return severity;
    }

    @Override
    public final String description() {
        return description;
    }

    @Override
    public final List<Diagnostic> analyze(LintRuleContext context) {
        return checks.findings(context).stream().filter(finding -> finding.rule().id().equals(id)).toList();
    }
}
