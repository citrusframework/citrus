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
 * - replaced com.spotify:hamcrest-optional by util.OptionalMatchers
 */
package org.citrusframework.openapi.validator.report;

import org.citrusframework.openapi.validator.report.ValidationReport.MessageContext;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.citrusframework.openapi.validator.report.ValidationReport.MessageContext.Location.REQUEST;
import static org.citrusframework.openapi.validator.util.ParameterGenerator.stringParam;
import static org.citrusframework.openapi.validator.util.OptionalMatchers.emptyOptional;
import static org.citrusframework.openapi.validator.util.OptionalMatchers.optionalWithValue;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

public class MergedValidationReportTest {

    private static final ValidationReport.Message ERROR_MSG = new ImmutableMessage("foo", ValidationReport.Level.ERROR, "A message");
    private static final ValidationReport.Message NON_ERROR_MSG = new ImmutableMessage("foo", ValidationReport.Level.WARN, "A message");

    @Test
    public void hasErrors_returnsFalse_whenNoErrors() {

        final MergedValidationReport classUnderTest = new MergedValidationReport(
                ValidationReport.singleton(NON_ERROR_MSG),
                ValidationReport.singleton(NON_ERROR_MSG)
        );

        assertFalse(classUnderTest.hasErrors());
    }

    @Test
    public void hasErrors_returnsTrue_whenErrors() {
        final MergedValidationReport classUnderTest = new MergedValidationReport(
                ValidationReport.singleton(ERROR_MSG),
                ValidationReport.singleton(NON_ERROR_MSG)
        );

        assertTrue(classUnderTest.hasErrors());
    }

    @Test
    public void getMessages_returnsAllMessages() {
        final ValidationReport.Message message1_1 = mock(ValidationReport.Message.class);
        final ValidationReport.Message message1_2 = mock(ValidationReport.Message.class);
        final ValidationReport.Message message2_1 = mock(ValidationReport.Message.class);
        final ValidationReport.Message message2_2 = mock(ValidationReport.Message.class);
        final ValidationReport.Message message2_3 = mock(ValidationReport.Message.class);

        final ValidationReport validationReport1 = ValidationReport.from(message1_1, message1_2);
        final ValidationReport validationReport2 = ValidationReport.from(message2_1, message2_2, message2_3);

        final MergedValidationReport classUnderTest = new MergedValidationReport(validationReport1, validationReport2);

        final List<ValidationReport.Message> messages = classUnderTest.getMessages();
        assertThat(messages, hasSize(5));
        assertThat(messages, containsInAnyOrder(message1_1, message1_2, message2_1, message2_2, message2_3));
    }

    @Test
    public void getMessages_result_cantBeModified() {
        final MergedValidationReport classUnderTest = new MergedValidationReport(
                ValidationReport.singleton(ERROR_MSG),
                ValidationReport.singleton(NON_ERROR_MSG)
        );

        assertThrows(UnsupportedOperationException.class, () ->
                classUnderTest.getMessages().add(mock(ValidationReport.Message.class))
        );
    }

    @Test
    public void merge_mergesAllSubReports() {
        final MergedValidationReport mergedReport1 = new MergedValidationReport(
                ValidationReport.singleton(ERROR_MSG),
                ValidationReport.singleton(NON_ERROR_MSG)
        );

        final MergedValidationReport mergedReport2 = new MergedValidationReport(
                mergedReport1,
                ValidationReport.singleton(NON_ERROR_MSG)
        );

        assertNotSame(mergedReport1, mergedReport2);

        final List<ValidationReport.Message> messages = mergedReport2.getMessages();
        assertThat(messages, hasSize(3));
        assertThat(mergedReport2.hasErrors(), is(true));
    }

    @Test
    public void merge_withLotsOfReports_works() {
        final int numMessages = 7500;
        ValidationReport report = ValidationReport.empty();
        for (int i = 0; i < numMessages; i++) {
            report = report.merge(ValidationReport.singleton(ERROR_MSG));
        }
        assertThat(report.hasErrors(), is(true));
        assertThat(report.getMessages(), hasSize(numMessages));
    }

    @Test
    public void withAdditionalContext_attachesContext_toEachMessage_whenNoContext() {
        final MergedValidationReport report = new MergedValidationReport(
                ValidationReport.singleton(ERROR_MSG),
                ValidationReport.from(NON_ERROR_MSG, ERROR_MSG)
        );

        final MessageContext context = MessageContext.create().in(REQUEST).build();
        final ValidationReport contextualReport = report.withAdditionalContext(context);

        assertThat(contextualReport, not(is(report)));
        assertThat(contextualReport.getMessages().size(), is(report.getMessages().size()));
        report.getMessages().forEach(m -> {
            assertThat(m.getContext().isPresent(), is(false));
        });
        contextualReport.getMessages().forEach(m -> {
            assertThat(m.getContext().isPresent(), is(true));
            assertThat(m.getContext().get(), is(context));
        });
    }

    @Test
    public void withAdditionalContext_attachesAdditionalContext_toEachMessage_whenContext() {

        final MessageContext baseContext = MessageContext.create().in(REQUEST).build();
        final MergedValidationReport report = new MergedValidationReport(
                ValidationReport.singleton(ERROR_MSG.withAdditionalContext(baseContext)),
                ValidationReport.from(NON_ERROR_MSG.withAdditionalContext(baseContext), ERROR_MSG.withAdditionalContext(baseContext))
        );

        final MessageContext additionalContext = MessageContext.create().withParameter(stringParam()).build();
        final ValidationReport contextualReport = report.withAdditionalContext(additionalContext);

        assertThat(contextualReport, not(is(report)));
        assertThat(contextualReport.getMessages().size(), is(report.getMessages().size()));
        report.getMessages().forEach(m -> {
            assertThat(m.getContext().isPresent(), is(true));

            final MessageContext messageContext = m.getContext().get();
            assertThat(messageContext.getParameter(), emptyOptional());
            assertThat(messageContext.getLocation(), optionalWithValue());
            assertThat(messageContext.getApiOperation(), emptyOptional());
        });
        contextualReport.getMessages().forEach(m -> {
            assertThat(m.getContext().isPresent(), is(true));

            final MessageContext messageContext = m.getContext().get();
            assertThat(messageContext.getParameter(), optionalWithValue());
            assertThat(messageContext.getLocation(), optionalWithValue());
            assertThat(messageContext.getApiOperation(), emptyOptional());
        });
    }
}
