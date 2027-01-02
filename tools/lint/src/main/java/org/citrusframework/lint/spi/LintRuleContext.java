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
import org.citrusframework.lint.model.Expression;
import org.citrusframework.lint.model.Source;
import org.citrusframework.lint.model.Span;
import org.citrusframework.lint.rules.Rule;

/** Read-only view on the file that a custom rule analyzes. */
public interface LintRuleContext {

    /** The source file being analyzed. */
    Source source();

    /** The parsed file. YAML and XML share the same model with action and property names in kebab-case. */
    DslFile file();

    /** Catalog of known actions, endpoints, functions, etc. */
    CatalogBundle catalog();

    /**
     * The expressions the built-in analysis parsed in the scanned values of this file: function calls, their
     * arguments and variable references. Values in script or metadata fields are not scanned.
     */
    List<Expression> expressions();

    /** Variables supplied at runtime for this file. */
    List<String> externalVariables();

    /** Endpoint names and patterns supplied at runtime. */
    List<String> externalEndpoints();

    /** Create a diagnostic anchored to a specific span in this source. */
    Diagnostic diagnostic(Rule.Severity severity, String ruleId, Span span, String message);
}
