/*
 * Copyright 2016 Atlassian Pty Ltd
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
 *
 * Derived from com.atlassian.oai:openapi-request-validator-core 3.0.0
 * (https://github.com/atlassian/openapi-request-validator).
 * Modified by the Citrus project:
 * - moved from package com.atlassian.oai.validator to org.citrusframework.openapi.validator
 */
package org.citrusframework.openapi.validator.schema;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.TemporalAccessor;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

public class CustomDateTimeFormatterTest {

    private final DateTimeFormatter dateTimeFormatter = CustomDateTimeFormatter.getRFC3339Formatter();

    @Test
    public void parse_withNanoSecondFraction_shouldPass() {
        try {
            dateTimeFormatter.parse("2017-05-31T20:00:01.123456789+10:00");
        }  catch (final DateTimeParseException ex) {
            fail("Nano second fraction should pass");
        }
    }
    
    @Test
    public void parse_withoutSecondFraction_shouldPass() {
        try {
            dateTimeFormatter.parse("2017-05-31T20:00:01+10:00");
        } catch (final DateTimeParseException ex) {
            fail("No second fraction should pass");
        }        
    }
    
    @Test
    public void parse_withZeroOffset_shouldPass() {
        try {
            dateTimeFormatter.parse("2017-05-31T20:00:01.123Z");
        } catch (final DateTimeParseException ex) {
            fail("Zero date-time offset should pass");
        }        
    }
    
    @Test
    public void parse_withoutSecondFractionZeroOffset_shouldPass() {
        try {
            dateTimeFormatter.parse("2017-05-31T23:45:01Z");
        } catch (final DateTimeParseException ex) {
            fail("No second fraction should pass");
        }        
    }
    
    @Test
    public void parse_withNegativeOffset_shouldPass() {
        try {
            dateTimeFormatter.parse("2017-05-31T20:00:01.123456789-05:30");
        } catch (final DateTimeParseException ex) {
            fail("Negative date time offset should pass");
        }
    }
    
    @Test
    public void parse_shouldReturnSameInstantAsInput() {
        final String datetime="2017-05-31T20:00:01.123456789Z";
        final Instant instant = Instant.parse(datetime);
        try {
            final TemporalAccessor temporalAccessor = dateTimeFormatter.parse(datetime);
            assertTrue(Instant.from(temporalAccessor).compareTo(instant) == 0);
        } catch (final DateTimeParseException ex) {
            fail("Correct format should be parsedd successfully");
        }
        
    }
    
    @Test
    public void parse_withoutSecond_shouldFail() {
        assertThrows(DateTimeParseException.class, () -> dateTimeFormatter.parse("2017-05-31T23:45Z"));
    }

    @Test
    public void parse_withoutOffset_shouldFail() {
        assertThrows(DateTimeParseException.class, () -> dateTimeFormatter.parse("2017-05-31T23:45:20.12345"));
    }

    @Test
    public void parse_wrongDateTime_shouldFail() {
        assertThrows(DateTimeParseException.class, () -> dateTimeFormatter.parse("2017:05:31T23:45:20.12345Z"));
    }

    @Test
    public void parse_withTimeZone_shouldFail() {
        assertThrows(DateTimeParseException.class, () -> dateTimeFormatter.parse("2017-05-31T23:45:20.123Z[Europe/Paris]"));
    }
}
