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

import java.util.ArrayList;
import java.util.List;

import org.citrusframework.lint.model.Diagnostic;
import org.citrusframework.lint.model.ValueNode;
import org.citrusframework.lint.rules.Rule;

/** Example of a custom rule. */
public class NoHardcodedUrlsRule implements LintRule {

    @Override
    public String id() {
        return "no-hardcoded-urls";
    }

    @Override
    public Rule.Severity severity() {
        return Rule.Severity.WARNING;
    }

    @Override
    public String description() {
        return "Flags hardcoded HTTP URLs that should use variables or properties";
    }

    @Override
    public List<Diagnostic> analyze(LintRuleContext context) {
        var findings = new ArrayList<Diagnostic>();
        for (var action : context.file().actions()) {
            action.values().stream().flatMap(ValueNode::stream)
                    .filter(value -> value.text().matches("https?://[^$].*"))
                    .forEach(value -> findings.add(context.diagnostic(severity(), id(), value.span(),
                            "Hardcoded URL '" + value.text() + "'")));
        }
        return findings;
    }
}
