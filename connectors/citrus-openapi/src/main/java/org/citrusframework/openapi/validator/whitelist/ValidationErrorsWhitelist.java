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
package org.citrusframework.openapi.validator.whitelist;

import org.citrusframework.openapi.validator.model.ApiOperation;
import org.citrusframework.openapi.validator.model.Request;
import org.citrusframework.openapi.validator.model.Response;
import org.citrusframework.openapi.validator.report.ValidationReport;
import org.citrusframework.openapi.validator.whitelist.rule.WhitelistRule;
import java.util.ArrayList;

import jakarta.annotation.Nullable;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public final class ValidationErrorsWhitelist {

    private final List<NamedWhitelistRule> rules;

    /**
     * Creates an empty validation whitelist. Start with this method when creating a new whitelist from scratch.
     */
    public static ValidationErrorsWhitelist create() {
        return new ValidationErrorsWhitelist(Collections.emptyList());
    }

    /**
     * Creates a new whitelist with all rules of this and with a new rule.
     *
     * @param title A human-readable name of the new rule.
     * @param rule A new rule to be added.
     * @return A new instance with the added rule.
     */
    public ValidationErrorsWhitelist withRule(final String title, final WhitelistRule rule) {
        final List<NamedWhitelistRule> newRules = new ArrayList<>(rules);
        newRules.add(new NamedWhitelistRule(title, rule));
        return new ValidationErrorsWhitelist(newRules);
    }

    /**
     * Returns a whitelist rule that is applicable for the given parameters.
     * If a non-empty value is returned then the error message should be whitelisted.
     *
     * @param message report message that can be whitelisted
     * @param operation validated api operation
     * @param request validated request
     * @param response validated response
     * @return a rule that matches the arguments, or empty
     */
    public Optional<NamedWhitelistRule> whitelistedBy(final ValidationReport.Message message,
                                                      @Nullable final ApiOperation operation,
                                                      @Nullable final Request request,
                                                      @Nullable final Response response) {
        return rules.stream()
                .filter(rule -> rule.getRule().matches(message, operation, request, response))
                .findFirst();
    }

    private ValidationErrorsWhitelist(final List<NamedWhitelistRule> rules) {
        this.rules = List.copyOf(rules);
    }

    @Override
    public boolean equals(final Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }

        final ValidationErrorsWhitelist that = (ValidationErrorsWhitelist) o;

        return Objects.equals(this.rules, that.rules);
    }

    @Override
    public int hashCode() {
        return Objects.hash(rules);
    }

    @Override
    public String toString() {
        return rules.toString();
    }
}
