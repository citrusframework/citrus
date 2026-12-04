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

import java.util.ArrayList;

import jakarta.annotation.Nonnull;
import java.util.List;

import static java.util.Collections.unmodifiableList;
import static java.util.stream.Collectors.toList;

/**
 * A {@link ValidationReport} serving as container for multiple {@link ValidationReport}s.
 * <p>
 * This {@link MergedValidationReport} is immutable.
 */
public class MergedValidationReport implements ValidationReport {

    private final List<ValidationReport> reports;

    MergedValidationReport(final ValidationReport validationReport1, final ValidationReport validationReport2) {
        final List<ValidationReport> reportsBuilder = new ArrayList<>();
        collect(reportsBuilder, validationReport1);
        collect(reportsBuilder, validationReport2);
        reports = List.copyOf(reportsBuilder);
    }

    MergedValidationReport(final List<ValidationReport> validationReports) {
        reports = List.copyOf(validationReports);
    }

    @Nonnull
    @Override
    public List<ValidationReport.Message> getMessages() {
        return unmodifiableList(reports.stream().flatMap(r -> r.getMessages().stream()).collect(toList()));
    }

    @Override
    public boolean hasErrors() {
        return reports.stream().anyMatch(ValidationReport::hasErrors);
    }

    @Override
    public ValidationReport withAdditionalContext(final MessageContext context) {
        return new MergedValidationReport(reports.stream().map(r -> r.withAdditionalContext(context)).collect(toList()));
    }

    private List<ValidationReport> getReports() {
        return reports;
    }

    private static void collect(final List<ValidationReport> reportBuilder, final ValidationReport report) {
        if (report instanceof EmptyValidationReport) {
            return;
        }

        if (report instanceof MergedValidationReport) {
            reportBuilder.addAll(((MergedValidationReport) report).getReports());
            return;
        }

        reportBuilder.add(report);
    }
}
