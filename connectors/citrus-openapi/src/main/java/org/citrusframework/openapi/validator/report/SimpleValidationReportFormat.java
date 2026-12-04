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
 * - replaced the jsr305 annotations javax.annotation.Nonnull and Nullable by jakarta.annotation
 */
package org.citrusframework.openapi.validator.report;

import jakarta.annotation.Nonnull;
import jakarta.annotation.Nullable;
import java.util.Objects;

import static java.util.Arrays.stream;
import static java.util.stream.Collectors.joining;

import org.citrusframework.openapi.validator.util.StringUtils;

/**
 * Format a {@link ValidationReport} instance into human-readable String representation for use in e.g. logs or exceptions.
 */
public class SimpleValidationReportFormat implements ValidationReportFormat {

    private static final SimpleValidationReportFormat INSTANCE = new SimpleValidationReportFormat();

    public static SimpleValidationReportFormat getInstance() {
        return INSTANCE;
    }

    @Override
    @Nonnull
    public String apply(@Nullable final ValidationReport report) {
        if (report == null) {
            return "Validation report is null.";
        }
        final StringBuilder b = new StringBuilder();
        if (!report.hasErrors()) {
            b.append("No validation errors.");
        } else {
            b.append("Validation failed.");
        }
        report.getMessages().forEach(m -> b.append('\n').append(formatMessage(m)));
        return b.toString();
    }

    private static String formatMessage(final ValidationReport.Message msg) {
        final StringBuilder b = new StringBuilder();
        b.append("[").append(msg.getLevel()).append("]")
                .append(formatContext(msg.getContext().orElse(null)))
                .append(' ').append(msg.getMessage().replace("\n", "\n\t"));
        msg.getAdditionalInfo().stream()
                .filter(Objects::nonNull)
                .forEach(info -> b.append("\n\t* ").append(info.replace("\n", "\n\t\t")));
        msg.getNestedMessages().stream()
                .forEach(message -> b.append(StringUtils.indentString("\n- " + formatMessage(message), "\t")));

        return b.toString();
    }

    private static String formatContext(@Nullable final ValidationReport.MessageContext ctx) {
        if (ctx == null) {
            return "";
        }
        final String ctxString = stream(
                new String[]{
                        ctx.getRequestMethod().map(Enum::name).orElse(null),
                        ctx.getRequestPath().orElse(null),
                        ctx.getParameter()
                                .map(p -> "@" + p.getIn() + "." + p.getName())
                                .orElse(ctx.getApiRequestBodyDefinition().map(b -> "@body").orElse(null))
                })
                .filter(Objects::nonNull)
                .collect(joining(" ", "[", "]"));

        return ctx.getLocation().map(l -> "[" + l.name() + "]").orElse("") + ctxString;
    }

    private SimpleValidationReportFormat() {

    }
}
