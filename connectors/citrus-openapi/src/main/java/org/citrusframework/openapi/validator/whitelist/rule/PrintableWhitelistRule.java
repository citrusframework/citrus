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
package org.citrusframework.openapi.validator.whitelist.rule;

import org.citrusframework.openapi.validator.model.ApiOperation;
import org.citrusframework.openapi.validator.model.Request;
import org.citrusframework.openapi.validator.model.Response;
import org.citrusframework.openapi.validator.report.ValidationReport;

import java.util.Objects;

/**
 * A whitelist rule with a human-readable text representation (returned by {@code toString}).
 */
class PrintableWhitelistRule implements WhitelistRule {
    private final String representation;
    private final WhitelistRule function;

    @Override
    public boolean matches(final ValidationReport.Message message, final ApiOperation operation, final Request request, final Response response) {
        return function.matches(message, operation, request, response);
    }

    PrintableWhitelistRule(final String representation, final WhitelistRule function) {
        this.representation = Objects.requireNonNull(representation);
        this.function = Objects.requireNonNull(function);
    }

    @Override
    public String toString() {
        return representation;
    }

    @Override
    public boolean equals(final Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }

        final PrintableWhitelistRule that = (PrintableWhitelistRule) o;

        return Objects.equals(this.representation, that.representation);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(representation);
    }
}
