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

package org.citrusframework.base.functions.core;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

import org.citrusframework.api.yaml.SchemaProperty;
import org.citrusframework.api.yaml.SchemaType;
import org.citrusframework.context.TestContext;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.exceptions.InvalidFunctionUsageException;
import org.citrusframework.functions.ParameterizedFunction;

import static java.lang.String.format;

/**
 * A function for generating random double values with specified decimal places and range. This
 * function includes options to specify the number of decimal places, minimum and maximum values,
 * and whether to include or exclude the minimum and maximum values.
 * <p>
 * Parameters:
 * <ol>
 *     <li>Decimal places: The number of decimal places in the generated random number (optional, default: 0). Note that definition of 0 results in an integer.</li>
 *     <li>Min value: The minimum value for the generated random number (optional, default: {@link #DEFAULT_MIN_VALUE}).</li>
 *     <li>Max value: The maximum value for the generated random number (optional, default: {@link #DEFAULT_MAX_VALUE}).</li>
 *     <li>Exclude min: Whether to exclude the minimum value (optional, default: false).</li>
 *     <li>Exclude max: Whether to exclude the maximum value (optional, default: false).</li>
 *     <li>Multiple of: The generated number will be a multiple of this value (optional).</li>
 *     <li>Format pattern: The format pattern for the returned string (optional, default: null)</li>
 * </ol>
 * <p>
 */
@SchemaType(description = "Generates a random number with configurable range, decimal places, bounds, multiples, and formatting.")
public class AdvancedRandomNumberFunction implements ParameterizedFunction<AdvancedRandomNumberFunction.Parameters> {

    private static final BigDecimal DEFAULT_MAX_VALUE = new BigDecimal(1000000);
    private static final BigDecimal DEFAULT_MIN_VALUE = DEFAULT_MAX_VALUE.negate();

    @Override
    public Parameters getParameters() {
        return new Parameters();
    }

    @Override
    public String execute(Parameters parameters, TestContext context) {
        BigDecimal randomValue = getRandomNumber(parameters.getDecimalPlaces(),
                parameters.getMinValue(),
                parameters.getMaxValue(),
                parameters.isExcludeMin(),
                parameters.isExcludeMax(),
                parameters.getMultiple());

        return formatRandomNumber(randomValue, parameters.getDecimalPlaces(), parameters.getFormatPattern());
    }

    /**
     * Function parameters for the advanced random number function.
     */
    public static class Parameters implements ParameterizedFunction.FunctionParameters {

        private int decimalPlaces = 2;
        private BigDecimal minValue = DEFAULT_MIN_VALUE;
        private BigDecimal maxValue = DEFAULT_MAX_VALUE;
        private boolean excludeMin;
        private boolean excludeMax;
        private BigDecimal multiple;
        private String formatPattern;

        @Override
        public void configure(List<String> parameterList, TestContext context) {
            if (parameterList == null) {
                throw new InvalidFunctionUsageException("Function parameters must not be null.");
            }

            decimalPlaces = getParameter(parameterList, 0, Integer.class, Integer::parseInt, 2);
            if (decimalPlaces < 0) {
                throw new InvalidFunctionUsageException(
                    "Decimal places must be a non-negative integer value.");
            }

            minValue = getParameter(parameterList, 1, BigDecimal.class, BigDecimal::new, DEFAULT_MIN_VALUE);
            maxValue = getParameter(parameterList, 2, BigDecimal.class, BigDecimal::new, DEFAULT_MAX_VALUE);
            if (minValue.compareTo(maxValue) > 0) {
                throw new InvalidFunctionUsageException("Min value must be less than max value.");
            }

            excludeMin = getParameter(parameterList, 3, Boolean.class, Boolean::parseBoolean, false);
            excludeMax = getParameter(parameterList, 4, Boolean.class, Boolean::parseBoolean, false);
            multiple = getParameter(parameterList, 5, BigDecimal.class, BigDecimal::new, null);
            formatPattern = getParameter(parameterList, 6, String.class, v -> v, null);
        }

        private <T> T getParameter(List<String> params, int index, Class<T> type,
            java.util.function.Function<String, T> parser, T defaultValue) {
            if (index < params.size()) {
                String param = params.get(index);
                return "null".equals(param) ? defaultValue
                    : parseParameter(index + 1, param, type, parser);
            }
            return defaultValue;
        }

        private <T> T parseParameter(int index, String text, Class<T> type,
            java.util.function.Function<String, T> parseFunction) {
            T value;
            try {
                value = parseFunction.apply(text);
                if (value == null) {
                    throw new CitrusRuntimeException(
                        "Text '%s' could not be parsed to '%s'. Resulting value is null".formatted(text, type.getSimpleName()));
                }
                return value;
            } catch (Exception e) {
                throw new InvalidFunctionUsageException(
                    format("Invalid parameter at index %d. %s must be parsable to %s.", index, text, type.getSimpleName()));
            }
        }

        public int getDecimalPlaces() {
            return decimalPlaces;
        }

        @SchemaProperty(position = 0, description = "The number of decimal places in the generated random number (default 2, 0 generates an integer).")
        public void setDecimalPlaces(int decimalPlaces) {
            this.decimalPlaces = decimalPlaces;
        }

        public BigDecimal getMinValue() {
            return minValue;
        }

        @SchemaProperty(position = 1, description = "The minimum value for the generated random number.")
        public void setMinValue(BigDecimal minValue) {
            this.minValue = minValue;
        }

        public BigDecimal getMaxValue() {
            return maxValue;
        }

        @SchemaProperty(position = 2, description = "The maximum value for the generated random number.")
        public void setMaxValue(BigDecimal maxValue) {
            this.maxValue = maxValue;
        }

        public boolean isExcludeMin() {
            return excludeMin;
        }

        @SchemaProperty(position = 3, description = "When enabled the minimum value is excluded from the generated random number.")
        public void setExcludeMin(boolean excludeMin) {
            this.excludeMin = excludeMin;
        }

        public boolean isExcludeMax() {
            return excludeMax;
        }

        @SchemaProperty(position = 4, description = "When enabled the maximum value is excluded from the generated random number.")
        public void setExcludeMax(boolean excludeMax) {
            this.excludeMax = excludeMax;
        }

        public BigDecimal getMultiple() {
            return multiple;
        }

        @SchemaProperty(position = 5, description = "The generated number will be a multiple of this value.")
        public void setMultiple(BigDecimal multiple) {
            this.multiple = multiple;
        }

        public String getFormatPattern() {
            return formatPattern;
        }

        @SchemaProperty(position = 6, description = "The format pattern for the returned string.")
        public void setFormatPattern(String formatPattern) {
            this.formatPattern = formatPattern;
        }
    }

    /**
     * Static number generator method.
     */
    private BigDecimal getRandomNumber(int decimalPlaces,
                                   BigDecimal minValue,
                                   BigDecimal maxValue,
                                   boolean excludeMin,
                                   boolean excludeMax,
                                   BigDecimal multiple) {
        minValue = excludeMin ? incrementToExclude(minValue) : minValue;
        maxValue = excludeMax ? decrementToExclude(maxValue) : maxValue;

        BigDecimal range = maxValue.subtract(minValue);

        BigDecimal randomValue;
        if (multiple != null) {
            randomValue = createMultipleOf(minValue, maxValue, multiple);
        } else {
            randomValue = createRandomValue(minValue, range,
                ThreadLocalRandom.current().nextDouble());
            randomValue = randomValue.setScale(decimalPlaces, RoundingMode.HALF_UP);
        }

        return randomValue;
    }

    public static String formatRandomNumber(BigDecimal randomValue, int decimalPlaces, String formatPattern) {

        if (randomValue == null) {
            // May only happen if multiple is out of range of min/max
            return format("%s", Double.POSITIVE_INFINITY);
        }

        if (formatPattern != null && !formatPattern.isEmpty()) {
            DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.US); // Ensure '.' as decimal separator
            DecimalFormat decimalFormat = new DecimalFormat(formatPattern, symbols);
            return decimalFormat.format(randomValue);
        }

        // Default behavior: round to decimalPlaces if no format is provided
        return decimalPlaces == 0 ?
            randomValue.toPlainString() :
            randomValue.setScale(decimalPlaces, RoundingMode.HALF_UP).toPlainString();
    }

    private static boolean isWithinDoubleRange(BigDecimal value) {
        BigDecimal maxDouble = BigDecimal.valueOf(Double.MAX_VALUE);
        BigDecimal minDouble = maxDouble.negate(); // -Double.MAX_VALUE

        return value.compareTo(minDouble) >= 0 && value.compareTo(maxDouble) <= 0;
    }

    // Pass in random for testing
    BigDecimal createRandomValue(BigDecimal minValue, BigDecimal range, double random) {
        BigDecimal offset = range.multiply(BigDecimal.valueOf(random));
        BigDecimal value = minValue.add(offset);
        return value.compareTo(BigDecimal.valueOf(Double.MAX_VALUE)) > 0 ? BigDecimal.valueOf(Double.MAX_VALUE)
                : value;
    }

    private BigDecimal largestMultipleOf(BigDecimal highest, BigDecimal multipleOf) {
        RoundingMode roundingMode = highest.compareTo(BigDecimal.ZERO) < 0 ? RoundingMode.UP : RoundingMode.DOWN;
        BigDecimal factor = highest.divide(multipleOf, 0, roundingMode);
        return multipleOf.multiply(factor);
    }

    private BigDecimal lowestMultipleOf(BigDecimal lowest, BigDecimal multipleOf) {
        RoundingMode roundingMode = lowest.compareTo(java.math.BigDecimal.ZERO) < 0 ? RoundingMode.DOWN : RoundingMode.UP;
        BigDecimal factor = lowest.divide(multipleOf, 0, roundingMode);
        return multipleOf.multiply(factor);
    }

    private BigDecimal incrementToExclude(BigDecimal val) {
        return val.add(determineIncrement(val))
            .setScale(findLeastSignificantDecimalPlace(val), RoundingMode.HALF_DOWN);
    }

    private BigDecimal decrementToExclude(BigDecimal val) {
        return val.subtract(determineIncrement(val))
            .setScale(findLeastSignificantDecimalPlace(val), RoundingMode.HALF_DOWN);
    }

    private BigDecimal determineIncrement(BigDecimal number) {
        return BigDecimal.valueOf(1.0d / (Math.pow(10d, findLeastSignificantDecimalPlace(number))));
    }

    private int findLeastSignificantDecimalPlace(BigDecimal number) {
        number = number.stripTrailingZeros();

        String[] parts = number.toPlainString().split("\\.");

        if (parts.length == 1) {
            return 0;
        }

        return parts[1].length();
    }

    private BigDecimal createMultipleOf(BigDecimal minimum,
        BigDecimal maximum,
        BigDecimal multipleOf) {
        BigDecimal lowestMultiple = lowestMultipleOf(minimum, multipleOf);
        BigDecimal largestMultiple = largestMultipleOf(maximum, multipleOf);

        // Check if there are no valid multiples in the range
        if (lowestMultiple.compareTo(largestMultiple) > 0) {
            return null;
        }

        BigDecimal range = largestMultiple.subtract(lowestMultiple)
            .divide(multipleOf, RoundingMode.DOWN);

        // Don't go for incredible large numbers
        if (range.compareTo(BigDecimal.valueOf(11)) > 0) {
            range = BigDecimal.valueOf(10);
        }

        long factor = 0;
        if (range.compareTo(BigDecimal.ZERO) != 0) {
            factor = ThreadLocalRandom.current().nextLong(1, range.longValue() + 1);
        }
        BigDecimal randomMultiple = lowestMultiple.add(
            multipleOf.multiply(BigDecimal.valueOf(factor)));
        randomMultiple = randomMultiple.setScale(findLeastSignificantDecimalPlace(multipleOf),
            RoundingMode.HALF_UP);

        return randomMultiple;
    }
}
