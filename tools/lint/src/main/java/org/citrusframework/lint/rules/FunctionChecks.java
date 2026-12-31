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

import org.citrusframework.lint.model.Diagnostic;
import org.citrusframework.lint.spi.LintRuleContext;

/** Shared function analysis of one file, so the three function rules do not repeat the work. */
final class FunctionChecks {
    private LintRuleContext context;
    private List<Diagnostic> findings = List.of();

    /** The function findings for the file, computed once per context and shared by all function rules. */
    List<Diagnostic> findings(LintRuleContext context) {
        synchronized (this) {
            if (this.context != context) {
                var functions = new FunctionRules(context.source());
                var parsed = new ArrayList<Diagnostic>();
                for (var expression : context.expressions()) {
                    parsed.addAll(functions.check(expression, context.catalog()));
                }
                this.context = context;
                findings = List.copyOf(parsed);
            }
            return findings;
        }
    }
}
