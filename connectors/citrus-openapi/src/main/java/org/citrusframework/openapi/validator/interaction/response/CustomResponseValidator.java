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
package org.citrusframework.openapi.validator.interaction.response;

import org.citrusframework.openapi.validator.model.ApiOperation;
import org.citrusframework.openapi.validator.model.Response;
import org.citrusframework.openapi.validator.report.ValidationReport;

import jakarta.annotation.Nonnull;

/**
 * User-defined validation for a response.
 */
@FunctionalInterface
public interface CustomResponseValidator {

    /**
     * Validates a response against a given api operation.
     *
     * @param response The response to validate
     * @param apiOperation The operation to validate the request against
     *
     * @return A validation report containing validation errors
     */
    ValidationReport validate(@Nonnull Response response, @Nonnull ApiOperation apiOperation);
}
