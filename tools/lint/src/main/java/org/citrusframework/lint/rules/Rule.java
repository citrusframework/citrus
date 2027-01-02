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

import java.util.Locale;

public enum Rule implements RuleDescriptor {
    DSL_PARSE_ERROR,
    DSL_SCHEMA_ERROR,
    XML_SCHEMA_ERROR,
    DSL_ROOT_ERROR,
    ACTION_UNKNOWN,
    CONTAINER_UNKNOWN,
    ENDPOINT_TYPE_UNKNOWN,
    FUNCTION_UNKNOWN,
    MATCHER_UNKNOWN,
    VARIABLE_UNDEFINED,
    VARIABLE_USE_BEFORE_DECLARATION,
    ENDPOINT_UNRESOLVED,
    ENDPOINT_USE_BEFORE_DECLARATION,
    FUNCTION_ARITY,
    FUNCTION_ARGUMENT,
    TEMPLATE_UNRESOLVED,
    TEMPLATE_AMBIGUOUS,
    TEMPLATE_PARAMETER_MISSING,
    TEMPLATE_CYCLE,
    VARIABLE_DUPLICATE(Severity.WARNING),
    VARIABLE_POSSIBLY_UNDEFINED(Severity.WARNING),
    ENDPOINT_POSSIBLY_UNRESOLVED(Severity.WARNING),
    LINT_INPUT(Severity.OPERATIONAL),
    LINT_IO(Severity.OPERATIONAL),
    LINT_CATALOG(Severity.OPERATIONAL),
    LINT_INTERNAL(Severity.OPERATIONAL),
    LINT_CUSTOM_RULE(Severity.OPERATIONAL);

    public enum Severity { ERROR, WARNING, OPERATIONAL }

    private final String id = name().toLowerCase(Locale.ROOT).replace('_', '-');
    private final Severity severity;

    Rule() {
        this(Severity.ERROR);
    }

    Rule(Severity severity) {
        this.severity = severity;
    }

    @Override
    public String id() {
        return id;
    }

    @Override
    public Severity severity() {
        return severity;
    }
}
