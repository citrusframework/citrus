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

import org.citrusframework.lint.model.Diagnostic;
import org.citrusframework.lint.rules.Rule;

/**
 * Custom lint rule contributed from the classpath. Register an implementation with a public default constructor in a
 * property file <code>META-INF/citrus/lint/rule/my-custom-check</code>:
 * <pre>
 * type=com.example.lint.MyCustomCheckRule
 * </pre>
 * Lint creates one instance per runner and uses it for all files, so implementations should not keep state.
 * Calls to {@link #analyze(LintRuleContext)} on the same instance are serialized.
 */
public interface LintRule {

    /** Unique rule identifier in kebab-case, e.g. "my-custom-check". Must not equal the name of a built-in rule. */
    String id();

    /** Default severity for this rule. */
    Rule.Severity severity();

    /** Human-readable description of what the rule detects. */
    String description();

    /**
     * Analyze a single test, suite or template. Called once per file after the built-in analysis, also for files with
     * findings. Files that cannot be parsed are skipped.
     * @return the findings, all with the identifier of this rule. An empty list if there are none.
     */
    List<Diagnostic> analyze(LintRuleContext context);
}
