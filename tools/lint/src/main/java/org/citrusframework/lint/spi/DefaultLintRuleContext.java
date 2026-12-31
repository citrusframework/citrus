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

import org.citrusframework.lint.catalog.CatalogBundle;
import org.citrusframework.lint.model.Diagnostic;
import org.citrusframework.lint.model.DslFile;
import org.citrusframework.lint.model.Source;
import org.citrusframework.lint.model.Span;
import org.citrusframework.lint.rules.CustomRule;
import org.citrusframework.lint.rules.Rule;

record DefaultLintRuleContext(DslFile file, CatalogBundle catalog, List<String> externalVariables,
                              List<String> externalEndpoints) implements LintRuleContext {
    DefaultLintRuleContext {
        externalVariables = List.copyOf(externalVariables);
        externalEndpoints = List.copyOf(externalEndpoints);
    }

    @Override
    public Source source() {
        return file.source();
    }

    @Override
    public Diagnostic diagnostic(Rule.Severity severity, String ruleId, Span span, String message) {
        return Diagnostic.at(new CustomRule(ruleId, severity), source(), span, message);
    }
}
