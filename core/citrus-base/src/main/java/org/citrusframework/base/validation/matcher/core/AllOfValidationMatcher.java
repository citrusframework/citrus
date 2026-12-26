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

package org.citrusframework.base.validation.matcher.core;

import org.citrusframework.api.yaml.SchemaProperty;
import org.citrusframework.api.yaml.SchemaType;
import org.citrusframework.CitrusSettings;
import org.citrusframework.context.TestContext;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.exceptions.ValidationException;
import org.citrusframework.validation.matcher.CombinatorExpressionParser;
import org.citrusframework.validation.matcher.ControlExpressionParser;
import org.citrusframework.validation.matcher.ParameterizedValidationMatcher;
import org.citrusframework.validation.matcher.ValidationMatcherUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * Conjunction combinator matcher. Requires ALL sub-matcher expressions to pass. All sub-matchers
 * are evaluated even when some fail, and every failure is included in the reported error.
 *
 * <p>Usage: {@code @allOf(startsWith('hello'), endsWith('world'))@}</p>
 */
@SchemaType(description = "Validates that all nested validation matcher expressions pass and reports every failure.")
public class AllOfValidationMatcher implements ParameterizedValidationMatcher<AllOfValidationMatcher.Parameters>, ControlExpressionParser {

    @Override
    public Parameters getParameters() {
        return new Parameters();
    }

    @Override
    public void validate(String fieldName, String value, Parameters controlParameters, TestContext context)
            throws ValidationException {
        validate(fieldName, value, controlParameters.getExpressions(), context);
    }

    /**
     * Parameters for the allOf validation matcher.
     */
    public static class Parameters implements ParameterizedValidationMatcher.ControlParameters {

        private List<String> expressions = new ArrayList<>();

        @Override
        public void configure(List<String> controlParameters, TestContext context) {
            this.expressions = controlParameters;
        }

        public List<String> getExpressions() {
            return expressions;
        }

        @SchemaProperty(position = 0, required = true, description = "The two or more nested validation matcher expressions to combine, e.g. startsWith('hello'), endsWith('world').")
        public void setExpressions(List<String> expressions) {
            this.expressions = expressions;
        }
    }

    @Override
    public List<String> extractControlValues(String controlExpression, Character delimiter) {
        return CombinatorExpressionParser.splitSubExpressions(controlExpression);
    }

    @Override
    public void validate(String fieldName, String value, List<String> controlParameters, TestContext context)
            throws ValidationException {
        if (controlParameters == null || controlParameters.size() < 2) {
            throw new CitrusRuntimeException(
                    "allOf() requires at least 2 sub-matcher expressions but got: "
                    + (controlParameters == null ? 0 : controlParameters.size()));
        }

        List<String> failures = new ArrayList<>();
        for (String subExpr : controlParameters) {
            try {
                ValidationMatcherUtils.resolveValidationMatcher(fieldName, value,
                        CitrusSettings.VALIDATION_MATCHER_PREFIX + subExpr + CitrusSettings.VALIDATION_MATCHER_SUFFIX,
                        context);
            } catch (ValidationException e) {
                failures.add("'" + subExpr + "' -> " + e.getMessage());
            }
        }

        if (!failures.isEmpty()) {
            throw new ValidationException(
                    "allOf() failed for field '" + fieldName + "' with value '" + value + "': ["
                    + String.join(", ", failures) + "]");
        }
    }
}
