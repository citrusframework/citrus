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

import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.util.List;

import org.citrusframework.CitrusSettings;
import org.citrusframework.api.yaml.SchemaProperty;
import org.citrusframework.api.yaml.SchemaType;
import org.citrusframework.context.TestContext;
import org.citrusframework.exceptions.ValidationException;
import org.citrusframework.validation.matcher.ParameterizedValidationMatcher;

/**
 * ValidationMatcher checking for valid date format.
 *
 * <p>By default dates are parsed strictly: impossible dates such as
 * February 30 are rejected instead of rolling over into the next month,
 * and the whole value must match the pattern. The optional second
 * {@code lenient} parameter ({@code true}/{@code false}) overrides the
 * global {@code citrus.validation.matcher.date.lenient} setting for a
 * single matcher invocation; lenient parsing restores the legacy
 * behavior.
 */
@SchemaType(description = "Validates that the received value is a date in the expected format.")
public class DatePatternValidationMatcher implements ParameterizedValidationMatcher<DatePatternValidationMatcher.Parameters> {

    @Override
    public void validate(String fieldName, String value, Parameters params, TestContext context) throws ValidationException {
        boolean lenient = params.getLenient() != null
                ? params.getLenient()
                : CitrusSettings.isValidationMatcherDateLenient();
        validate(fieldName, value, params.getDateFormat(), lenient);
    }

    /**
     * Validate with the given date pattern, using the global lenient
     * setting ({@code citrus.validation.matcher.date.lenient}).
     */
    public void validate(String fieldName, String value, String control, TestContext context) throws ValidationException {
        validate(fieldName, value, control, CitrusSettings.isValidationMatcherDateLenient());
    }

    private void validate(String fieldName, String value, String control, boolean lenient) throws ValidationException {
        SimpleDateFormat dateFormat;
        try {
            dateFormat = new SimpleDateFormat(control);
        } catch (IllegalArgumentException e) {
            throw new ValidationException(this.getClass().getSimpleName()
                    + " failed for field '" + fieldName + "' " +
                    ". Found invalid date format", e);
        }
        if (value == null) {
            throw new ValidationException(this.getClass().getSimpleName()
                    + " failed for field '" + fieldName + "'" +
                    ". Received null value, expected date format is '" + control + "'");
        }

        dateFormat.setLenient(lenient);
        ParsePosition position = new ParsePosition(0);
        // Strict parsing also requires the whole value to match, so
        // trailing garbage is rejected. Lenient parsing restores the
        // legacy behavior, including rollover of impossible dates.
        if (dateFormat.parse(value, position) == null
                || (!lenient && position.getIndex() != value.length())) {
            throw new ValidationException(this.getClass().getSimpleName()
                    + " failed for field '" + fieldName + "'" +
                            ". Received invalid date format for value '" + value
                    + "', expected date format is '" + control + "'");
        }
    }

    @Override
    public Parameters getParameters() {
        return new Parameters();
    }

    public static class Parameters implements ParameterizedValidationMatcher.ControlParameters {

        private String dateFormat;
        private Boolean lenient;

        @Override
        public void configure(List<String> parameterList, TestContext context) {
            if (!parameterList.isEmpty()) {
                setDateFormat(resolve(parameterList.get(0), context));
            }

            if (parameterList.size() > 1) {
                setLenient(parseLenient(resolve(parameterList.get(1), context)));
            }
        }

        private String resolve(String parameter, TestContext context) {
            return context != null ? context.resolveDynamicValue(parameter) : parameter;
        }

        private Boolean parseLenient(String parameter) {
            if ("true".equalsIgnoreCase(parameter) || "false".equalsIgnoreCase(parameter)) {
                return Boolean.valueOf(parameter);
            }
            throw new IllegalArgumentException(
                    "Invalid lenient parameter '" + parameter + "', expected 'true' or 'false'");
        }

        public String getDateFormat() {
            return dateFormat;
        }

        @SchemaProperty(position = 0, required = true, description = "The date format string.")
        public void setDateFormat(String dateFormat) {
            this.dateFormat = dateFormat;
        }

        public Boolean getLenient() {
            return lenient;
        }

        @SchemaProperty(position = 1, description = "Parse dates leniently, rolling impossible dates over into the next month. "
                + "Overrides the global citrus.validation.matcher.date.lenient setting.")
        public void setLenient(Boolean lenient) {
            this.lenient = lenient;
        }
    }
}
