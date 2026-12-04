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
package org.citrusframework.openapi.validator.whitelist.rule;

import org.citrusframework.openapi.validator.model.ApiOperation;
import org.citrusframework.openapi.validator.model.Request;
import org.citrusframework.openapi.validator.model.Response;
import org.citrusframework.openapi.validator.report.ValidationReport.Message;

import jakarta.annotation.Nullable;
import java.util.List;

/**
 * A rule for matching validation messages. Matched errors are whitelisted (ignored) and don't fail validation.
 */
public interface WhitelistRule {

    boolean matches(final Message message, @Nullable final ApiOperation operation, @Nullable final Request request, @Nullable final Response response);

    /**
     * Creates a new rule that matches only if this and that matches.
     */
    default WhitelistRule and(final WhitelistRule rule) {
        return new AndWhitelistRule(List.of(this, rule));
    }

    /**
     * Creates a new rule that matches if this or that matches.
     */
    default WhitelistRule or(final WhitelistRule rule) {
        return new OrWhitelistRule(List.of(this, rule));
    }

    /**
     * Negates the result of this rule.
     */
    default WhitelistRule not() {
        return new PrintableWhitelistRule(
            "Not " + this,
            (message, operation, request, response) -> !this.matches(message, operation, request, response)
        );
    }
}
