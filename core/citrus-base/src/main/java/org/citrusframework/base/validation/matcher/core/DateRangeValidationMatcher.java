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
import java.util.Date;
import java.util.Calendar;
import java.util.List;

import org.citrusframework.CitrusSettings;
import org.citrusframework.context.TestContext;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.exceptions.ValidationException;
import org.citrusframework.validation.matcher.ParameterizedValidationMatcher;
import org.citrusframework.api.yaml.SchemaProperty;
import org.citrusframework.api.yaml.SchemaType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Validation matcher for verifying a date is within the specified range. The following check is made when performing
 * the validation: <br />
 * {@code from-date >= date-to-validate <= to-date}
 *
 * @since 2.5
 */
@SchemaType(description = "Validates that a date lies between expected start and end dates.")
public class DateRangeValidationMatcher implements ParameterizedValidationMatcher<DateRangeValidationMatcher.Parameters> {

    /**
     * Logger
     */
    private static final Logger logger = LoggerFactory.getLogger(DateRangeValidationMatcher.class);

    @Override
    public void validate(String fieldName, String value, Parameters params, TestContext context) throws ValidationException {
        logger.debug("Validating date range for date '{}' using control data: from: {} to: {} format: {}", value,
                params.getDateFrom(), params.getDateTo(), params.getDateFormat());

        try {
            String dateFromParam = params.getDateFrom();
            String dateToParam = params.getDateTo();
            String dateFormat = params.getDateFormat();

            boolean lenient = params.getLenient() != null
                    ? params.getLenient()
                    : CitrusSettings.isValidationMatcherDateLenient();

            Calendar dateFrom = toCalender(dateFromParam, dateFormat, lenient);
            Calendar dateTo = toCalender(dateToParam, dateFormat, lenient);
            Calendar dateToValidate = toCalender(value, dateFormat, lenient);

            if (!checkInRange(dateFrom, dateTo, dateToValidate)) {
                String validationErr = String.format("%s failed for field '%s'. Date '%s' not in range: %s - %s",
                        this.getClass().getSimpleName(),
                        fieldName,
                        value,
                        dateFromParam,
                        dateToParam
                );
                throw new ValidationException(validationErr);
            }
        } catch (Exception e) {
            if (e instanceof ValidationException) {
                throw e;
            } else {
                String validationErr = String.format("%s failed for field '%s'",
                        this.getClass().getSimpleName(),
                        fieldName
                );
                throw new ValidationException(validationErr, e);
            }
        }
    }

    /**
     * Converts the supplied date to its calendar representation. The {@code datePattern} is
     * used for parsing the date.
     *
     * @param date        the date to parse
     * @param datePattern the date format to use when parsing the date
     * @return the calendar representation
     */
    protected Calendar toCalender(String date, String datePattern) {
        return toCalender(date, datePattern, CitrusSettings.isValidationMatcherDateLenient());
    }

    protected Calendar toCalender(String date, String datePattern, boolean lenient) {
        SimpleDateFormat dateFormat = new SimpleDateFormat(datePattern);
        // Strict parsing (default) rejects impossible dates (e.g. February
        // 30) instead of rolling them over into the next month, and requires
        // the whole value to match. Lenient parsing restores the legacy
        // behavior.
        dateFormat.setLenient(lenient);
        ParsePosition position = new ParsePosition(0);
        Date parsed = dateFormat.parse(date, position);
        if (parsed == null || (!lenient && position.getIndex() != date.length())) {
            throw new CitrusRuntimeException(String.format("Error parsing date '%s' using pattern '%s'", date, datePattern));
        }
        Calendar cal = Calendar.getInstance();
        cal.setTime(parsed);
        return cal;
    }

    private boolean checkInRange(Calendar dateFrom, Calendar dateTo, Calendar dateToCheck) {
        return checkGreaterOrEqualTo(dateFrom, dateToCheck)
                && checkGreaterOrEqualTo(dateToCheck, dateTo);
    }

    private boolean checkGreaterOrEqualTo(Calendar referenceDate, Calendar dateToCheck) {
        return referenceDate.compareTo(dateToCheck) <= 0;
    }

    @Override
    public Parameters getParameters() {
        return new Parameters();
    }

    public static class Parameters implements ParameterizedValidationMatcher.ControlParameters {
        private static final String FALLBACK_DATE_PATTERN = "yyyy-MM-dd";

        private String dateFrom;
        private String dateTo;
        private String dateFormat = FALLBACK_DATE_PATTERN;
        private Boolean lenient;

        @Override
        public void configure(List<String> parameterList, TestContext context) {
            if (!parameterList.isEmpty()) {
                setDateFrom(parameterList.get(0));
            }

            if (parameterList.size() > 1) {
                setDateTo(parameterList.get(1));
            }

            if (parameterList.size() > 2) {
                setDateFormat(parameterList.get(2));
            }

            if (parameterList.size() > 3) {
                setLenient(parseLenient(parameterList.get(3)));
            }
        }

        private Boolean parseLenient(String parameter) {
            if ("true".equalsIgnoreCase(parameter) || "false".equalsIgnoreCase(parameter)) {
                return Boolean.valueOf(parameter);
            }
            throw new IllegalArgumentException(
                    "Invalid lenient parameter '" + parameter + "', expected 'true' or 'false'");
        }

        public String getDateFrom() {
            return dateFrom;
        }

        @SchemaProperty(position = 0, required = true, description = "The expected data range start value.")
        public void setDateFrom(String dateFrom) {
            this.dateFrom = dateFrom;
        }

        public String getDateTo() {
            return dateTo;
        }

        @SchemaProperty(position = 1, required = true, description = "The expected data range end value.")
        public void setDateTo(String dateTo) {
            this.dateTo = dateTo;
        }

        public String getDateFormat() {
            return dateFormat;
        }

        @SchemaProperty(position = 2, description = "The date format string.", defaultValue = FALLBACK_DATE_PATTERN)
        public void setDateFormat(String dateFormat) {
            this.dateFormat = dateFormat;
        }

        public Boolean getLenient() {
            return lenient;
        }

        @SchemaProperty(position = 3, description = "Parse dates leniently, rolling impossible dates over into the next month. "
                + "Overrides the global citrus.validation.matcher.date.lenient setting.")
        public void setLenient(Boolean lenient) {
            this.lenient = lenient;
        }
    }
}

