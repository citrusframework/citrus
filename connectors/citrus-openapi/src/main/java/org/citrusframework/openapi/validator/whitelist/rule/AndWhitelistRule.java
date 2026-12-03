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

import java.util.List;

import static java.util.stream.Collectors.joining;

class AndWhitelistRule implements WhitelistRule {
    private final List<WhitelistRule> rules;

    public AndWhitelistRule(final List<WhitelistRule> rules) {
        this.rules = rules;
    }

    @Override
    public boolean matches(final ValidationReport.Message message, final ApiOperation operation, final Request request, final Response response) {
        return rules.stream().allMatch(r -> r.matches(message, operation, request, response));
    }

    @Override
    public String toString() {
        return rules.stream().map(Object::toString).collect(joining(" AND ", "(", ")"));
    }
}
