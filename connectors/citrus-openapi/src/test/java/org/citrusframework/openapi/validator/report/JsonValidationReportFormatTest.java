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

public class JsonValidationReportFormatTest {

    private final JsonValidationReportFormat classUnderTest = JsonValidationReportFormat.getInstance();

    @Test
    public void format_withErrors_returnsFormattedMessages() {
        final ValidationReport report = Stream.of(
                new ImmutableMessage("key1", ERROR, "message 1")
                        .withAdditionalContext(
                                ValidationReport.MessageContext.create()
                                        .in(RESPONSE)
                                        .withRequestMethod(POST)
                                        .withRequestPath("/some/path")
                                        .withParameter(new Parameter().in("header").name("param"))
                                        .build()
                        ),
                new ImmutableMessage("key2", WARN, "message 2")
                        .withAdditionalContext(
                                ValidationReport.MessageContext.create()
                                        .in(REQUEST)
                                        .withRequestMethod(GET)
                                        .withRequestPath("/some/path")
                                        .build()
                        ),
                new ImmutableMessage("key3", INFO, "message 3"))
                .map(ValidationReport::singleton)
                .reduce(ValidationReport.empty(), ValidationReport::merge);

        final String expected =
                "{" + System.lineSeparator() +
                        "  \"messages\" : [ {" + System.lineSeparator() +
                        "    \"key\" : \"key1\"," + System.lineSeparator() +
                        "    \"level\" : \"ERROR\"," + System.lineSeparator() +
                        "    \"message\" : \"message 1\"," + System.lineSeparator() +
                        "    \"context\" : {" + System.lineSeparator() +
                        "      \"requestPath\" : \"/some/path\"," + System.lineSeparator() +
                        "      \"parameter\" : {" + System.lineSeparator() +
                        "        \"name\" : \"param\"," + System.lineSeparator() +
                        "        \"in\" : \"header\"" + System.lineSeparator() +
                        "      }," + System.lineSeparator() +
                        "      \"location\" : \"RESPONSE\"," + System.lineSeparator() +
                        "      \"requestMethod\" : \"POST\"" + System.lineSeparator() +
                        "    }" + System.lineSeparator() +
                        "  }, {" + System.lineSeparator() +
                        "    \"key\" : \"key2\"," + System.lineSeparator() +
                        "    \"level\" : \"WARN\"," + System.lineSeparator() +
                        "    \"message\" : \"message 2\"," + System.lineSeparator() +
                        "    \"context\" : {" + System.lineSeparator() +
                        "      \"requestPath\" : \"/some/path\"," + System.lineSeparator() +
                        "      \"location\" : \"REQUEST\"," + System.lineSeparator() +
                        "      \"requestMethod\" : \"GET\"" + System.lineSeparator() +
                        "    }" + System.lineSeparator() +
                        "  }, {" + System.lineSeparator() +
                        "    \"key\" : \"key3\"," + System.lineSeparator() +
                        "    \"level\" : \"INFO\"," + System.lineSeparator() +
                        "    \"message\" : \"message 3\"" + System.lineSeparator() +
                        "  } ]" + System.lineSeparator() +
                        "}";

        assertThat(classUnderTest.apply(report), is(expected));
    }

}
