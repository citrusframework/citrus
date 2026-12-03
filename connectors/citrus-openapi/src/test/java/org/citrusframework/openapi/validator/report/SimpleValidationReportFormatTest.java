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

import org.citrusframework.openapi.validator.report.ValidationReport.MessageContext;
import io.swagger.v3.oas.models.parameters.Parameter;
import org.junit.jupiter.api.Test;

import java.util.stream.Stream;

import static org.citrusframework.openapi.validator.model.Request.Method.GET;
import static org.citrusframework.openapi.validator.model.Request.Method.POST;
import static org.citrusframework.openapi.validator.report.ValidationReport.Level.ERROR;
import static org.citrusframework.openapi.validator.report.ValidationReport.Level.INFO;
import static org.citrusframework.openapi.validator.report.ValidationReport.Level.WARN;
import static org.citrusframework.openapi.validator.report.ValidationReport.MessageContext.Location.REQUEST;
import static org.citrusframework.openapi.validator.report.ValidationReport.MessageContext.Location.RESPONSE;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;

public class SimpleValidationReportFormatTest {

    private final SimpleValidationReportFormat classUnderTest = SimpleValidationReportFormat.getInstance();

    @Test
    public void format_withNull_returnsNullReportMessage() {
        final ValidationReport report = null;
        assertThat(classUnderTest.apply(report), is("Validation report is null."));
    }

    @Test
    public void format_noErrors_returnsNoErrorMessage() {
        final ValidationReport report = ValidationReport.empty();
        assertThat(classUnderTest.apply(report), is("No validation errors."));
    }

    @Test
    public void format_withErrors_returnsFormattedMessages() {
        final ValidationReport report = Stream.of(
                new ImmutableMessage("key1", ERROR, "message 1")
                        .withAdditionalContext(
                                MessageContext.create()
                                        .in(RESPONSE)
                                        .withRequestMethod(POST)
                                        .withRequestPath("/some/path")
                                        .withParameter(new Parameter().in("header").name("param"))
                                        .build()
                        ),
                new ImmutableMessage("key2", WARN, "message 2")
                        .withAdditionalContext(
                                MessageContext.create()
                                        .in(REQUEST)
                                        .withRequestMethod(GET)
                                        .withRequestPath("/some/path")
                                        .build()
                        ),
                new ImmutableMessage("key3", INFO, "message 3"))
                .map(ValidationReport::singleton)
                .reduce(ValidationReport.empty(), ValidationReport::merge);

        final String expected =
                "Validation failed.\n" +
                        "[ERROR][RESPONSE][POST /some/path @header.param] message 1\n" +
                        "[WARN][REQUEST][GET /some/path] message 2\n" +
                        "[INFO] message 3";

        assertThat(classUnderTest.apply(report), is(expected));
    }

    @Test
    public void formatMessage_withAdditionalInfo_includesBulletPointInfo() {
        final ValidationReport.Message msg =
                new ImmutableMessage("key1", ERROR, "message 1",
                        "additional info 1", "additional info 2", null, "additional info \nwith a linebreak");

        final String expected =
                "Validation failed.\n" +
                        "[ERROR] message 1\n" +
                        "\t* additional info 1\n" +
                        "\t* additional info 2\n" +
                        "\t* additional info \n" +
                        "\t\twith a linebreak";

        assertThat(classUnderTest.apply(ValidationReport.singleton(msg)), is(expected));
    }
}