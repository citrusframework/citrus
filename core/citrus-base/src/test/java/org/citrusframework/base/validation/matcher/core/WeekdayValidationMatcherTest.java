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

import org.citrusframework.base.UnitTestSupport;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.validation.matcher.ValidationMatcherUtils;
import org.citrusframework.exceptions.ValidationException;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.List;

import static java.util.Collections.singletonList;
import static org.junit.jupiter.api.Assertions.assertThrows;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
public class WeekdayValidationMatcherTest extends UnitTestSupport {

    private WeekdayValidationMatcher matcher = new WeekdayValidationMatcher();

    private SimpleDateFormat defaultDateFormat = new SimpleDateFormat("dd.MM.yyyy");

    @Test
    public void testValidationMatcher() {
        matcher.validate("fieldName", defaultDateFormat.format(getNext(Calendar.MONDAY).getTime()), singletonList("MONDAY"), context);
        matcher.validate("fieldName", defaultDateFormat.format(getNext(Calendar.TUESDAY).getTime()), singletonList("TUESDAY"), context);
        matcher.validate("fieldName", defaultDateFormat.format(getNext(Calendar.WEDNESDAY).getTime()), singletonList("WEDNESDAY"), context);
        matcher.validate("fieldName", defaultDateFormat.format(getNext(Calendar.THURSDAY).getTime()), singletonList("THURSDAY"), context);
        matcher.validate("fieldName", defaultDateFormat.format(getNext(Calendar.FRIDAY).getTime()), singletonList("FRIDAY"), context);
        matcher.validate("fieldName", defaultDateFormat.format(getNext(Calendar.SATURDAY).getTime()), singletonList("SATURDAY"), context);
        matcher.validate("fieldName", defaultDateFormat.format(getNext(Calendar.SUNDAY).getTime()), singletonList("SUNDAY"), context);

        try {
            matcher.validate("fieldName", defaultDateFormat.format(getNext(Calendar.MONDAY).getTime()), singletonList("SUNDAY"), context);
            Assertions.fail("Missing validation matcher failed exception");
        } catch (CitrusRuntimeException e) {
            Assertions.assertTrue(e.getMessage().endsWith("expected date to be a 'SUNDAY'"));
        }
    }

    @Test
    public void testCustomDateFormat() {
        SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd");

        matcher.validate("fieldName", dateFormat.format(getNext(Calendar.MONDAY).getTime()), List.of("MONDAY", "yyyy-MM-dd"), context);
        matcher.validate("fieldName", dateFormat.format(getNext(Calendar.TUESDAY).getTime()), List.of("TUESDAY", "yyyy-MM-dd"), context);
        matcher.validate("fieldName", dateFormat.format(getNext(Calendar.WEDNESDAY).getTime()), List.of("WEDNESDAY", "yyyy-MM-dd"), context);
        matcher.validate("fieldName", dateFormat.format(getNext(Calendar.THURSDAY).getTime()), List.of("THURSDAY", "yyyy-MM-dd"), context);
        matcher.validate("fieldName", dateFormat.format(getNext(Calendar.FRIDAY).getTime()), List.of("FRIDAY", "yyyy-MM-dd"), context);
        matcher.validate("fieldName", dateFormat.format(getNext(Calendar.SATURDAY).getTime()), List.of("SATURDAY", "yyyy-MM-dd"), context);
        matcher.validate("fieldName", dateFormat.format(getNext(Calendar.SUNDAY).getTime()), List.of("SUNDAY", "yyyy-MM-dd"), context);

        try {
            matcher.validate("fieldName", dateFormat.format(getNext(Calendar.MONDAY).getTime()), List.of("SUNDAY", "yyyy-MM-dd"), context);
            Assertions.fail("Missing validation matcher failed exception");
        } catch (CitrusRuntimeException e) {
            Assertions.assertTrue(e.getMessage().endsWith("expected date to be a 'SUNDAY'"));
        }
    }

    @Test
    public void testInvalidDefaultDateFormat() {
        SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd");
        assertThrows(CitrusRuntimeException.class, () -> {
            matcher.validate("fieldName", dateFormat.format(getNext(Calendar.MONDAY).getTime()), singletonList("MONDAY"), context);
        });
    }

    @Test
    public void testInvalidCustomDateFormat() {
        assertThrows(CitrusRuntimeException.class, () -> {
            matcher.validate("fieldName", defaultDateFormat.format(getNext(Calendar.MONDAY).getTime()), List.of("MONDAY", "dd-MM-yyyy"), context);
        });
    }

    @Test
    public void testInvalidDateFormatSyntax() {
        assertThrows(IllegalArgumentException.class, () -> {
            matcher.validate("fieldName", defaultDateFormat.format(getNext(Calendar.MONDAY).getTime()), List.of("MONDAY", "ABC"), context);
        });
    }

    @Test
    public void testNullValue() {
        assertThrows(ValidationException.class, () -> {
            matcher.validate("fieldName", null, List.of("MONDAY", "yyyy-MM-dd"), context);
        });
    }

    public Object[][] validParameters() {
        return new Object[][]{
                {"MONDAY", singletonList("MONDAY")},
                {"MONDAY('yyyy-MM-dd')", List.of("MONDAY", "yyyy-MM-dd")},
                {"MONDAY(yyyy-MM-dd)", List.of("MONDAY", "yyyy-MM-dd")},
        };
    }

    @Test
    public void shouldResolveUnquotedDateFormatEndToEnd() {
        SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd");

        ValidationMatcherUtils.resolveValidationMatcher("fieldName",
                dateFormat.format(getNext(Calendar.MONDAY).getTime()),
                "@isWeekday(MONDAY(yyyy-MM-dd))@", context);
        ValidationMatcherUtils.resolveValidationMatcher("fieldName",
                dateFormat.format(getNext(Calendar.MONDAY).getTime()),
                "@isWeekday(MONDAY('yyyy-MM-dd'))@", context);
    }
    @ParameterizedTest
    @MethodSource("validParameters")
    public void shouldExtractParametersSuccessfully(String controlExpression, List<String> expectedParameters) {
        List<String> controlValues = matcher.extractControlValues(controlExpression, null);
        Assertions.assertEquals(expectedParameters.size(), controlValues.size());

        for (int i = 0; i < controlValues.size(); i++) {
            Assertions.assertEquals(expectedParameters.get(i), controlValues.get(i));
        }
    }

    /**
     * Get next desired day of week.
     * @param dayField
     * @return
     */
    private Calendar getNext(int dayField) {
        Calendar calendar = Calendar.getInstance();

        while (calendar.get(Calendar.DAY_OF_WEEK) != dayField) {
            calendar.add(Calendar.DAY_OF_YEAR, 1);
        }

        return calendar;
    }
}
