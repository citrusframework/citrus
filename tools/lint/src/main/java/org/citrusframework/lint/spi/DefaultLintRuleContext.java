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

import java.util.List;

import org.citrusframework.lint.analysis.FileScan;
import org.citrusframework.lint.catalog.CatalogBundle;
import org.citrusframework.lint.model.ActionNode;
import org.citrusframework.lint.model.Diagnostic;
import org.citrusframework.lint.model.DslFile;
import org.citrusframework.lint.model.Expression;
import org.citrusframework.lint.model.Source;
import org.citrusframework.lint.model.Span;
import org.citrusframework.lint.model.ValueNode;
import org.citrusframework.lint.rules.CustomRule;
import org.citrusframework.lint.rules.Rule;

/** The default read-only view on a file, backed by the data the built-in analysis collected for it. */
public record DefaultLintRuleContext(DslFile file, CatalogBundle catalog, List<String> externalVariables,
                                    List<String> externalEndpoints, FileScan scan) implements BuiltInRuleContext {
    public DefaultLintRuleContext {
        externalVariables = List.copyOf(externalVariables);
        externalEndpoints = List.copyOf(externalEndpoints);
        scan = scan == null ? new FileScan() : scan;
    }

    @Override
    public Source source() {
        return file.source();
    }

    @Override
    public List<Expression> expressions() {
        return scan.expressions();
    }

    @Override
    public List<ActionNode> visitedActions() {
        return scan.actions();
    }

    @Override
    public List<ActionNode> visitedContainers() {
        return scan.containers();
    }

    @Override
    public List<ValueNode> matcherFields() {
        return scan.matcherFields();
    }

    @Override
    public Diagnostic diagnostic(Rule.Severity severity, String ruleId, Span span, String message) {
        return Diagnostic.at(new CustomRule(ruleId, severity), source(), span, message);
    }
}
