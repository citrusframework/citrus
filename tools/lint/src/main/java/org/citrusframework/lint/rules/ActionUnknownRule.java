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

import org.citrusframework.lint.model.ActionNode;
import org.citrusframework.lint.model.Diagnostic;
import org.citrusframework.lint.spi.BuiltInRuleContext;
import org.citrusframework.lint.spi.LintRuleContext;
import org.citrusframework.lint.spi.LintRule;

/** Reports actions the built-in analysis visited whose name is not in the catalog. */
public final class ActionUnknownRule implements LintRule {

    @Override
    public String id() {
        return Rule.ACTION_UNKNOWN.id();
    }

    @Override
    public Rule.Severity severity() {
        return Rule.ACTION_UNKNOWN.severity();
    }

    @Override
    public String description() {
        return "Reports actions the built-in analysis visited whose name is not in the catalog.";
    }

    @Override
    public List<Diagnostic> analyze(LintRuleContext context) {
        var builtIn = (BuiltInRuleContext) context;
        var components = new ComponentRules(context.source());
        if (components.catalogError(context.catalog()) != null) {
            return List.of();
        }
        var findings = new ArrayList<Diagnostic>();
        for (ActionNode node : builtIn.visitedActions()) {
            if (!components.known(node, context.catalog(), false)) {
                findings.add(Diagnostic.at(Rule.ACTION_UNKNOWN, context.source(), node.span(),
                        "Unknown action '" + node.kind() + "'"));
            }
        }
        return List.copyOf(findings);
    }
}
