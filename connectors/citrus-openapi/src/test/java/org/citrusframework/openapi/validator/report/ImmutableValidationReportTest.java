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
package org.citrusframework.openapi.validator.report;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class ImmutableValidationReportTest {

    private ImmutableValidationReport classUnderTest;

    private ValidationReport.Message message;

    @BeforeEach
    public void setUp() {
        this.message = mock(ValidationReport.Message.class);
        this.classUnderTest = new ImmutableValidationReport(message);
    }

    @Test
    public void test_hasErrors() {
        assertHasErrors(ValidationReport.Level.ERROR, true);
        assertHasErrors(ValidationReport.Level.WARN, false);
        assertHasErrors(ValidationReport.Level.INFO, false);
        assertHasErrors(ValidationReport.Level.IGNORE, false);
    }

    @Test
    public void test_getMessages() {
        final List<ValidationReport.Message> messages = classUnderTest.getMessages();

        assertThat(messages, hasSize(1));
        assertThat(messages, contains(message));
    }

    @Test
    public void test_getMessages_cantBeModified() {
        assertThrows(UnsupportedOperationException.class, () -> classUnderTest.getMessages().add(mock(ValidationReport.Message.class)));
    }

    @Test
    public void test_acceptsNull() {
        assertThat(new ImmutableValidationReport((ValidationReport.Message) null), notNullValue());
    }

    @Test
    public void test_filtersNullValues_fromVarargsCtor() {
        assertThat(
                new ImmutableValidationReport(
                        mock(ValidationReport.Message.class),
                        mock(ValidationReport.Message.class),
                        null).getMessages(),
                hasSize(2)
        );
    }

    private void assertHasErrors(final ValidationReport.Level level, final boolean expectedResult) {
        when(message.getLevel()).thenReturn(level);
        assertEquals(expectedResult, classUnderTest.hasErrors());
    }
}
