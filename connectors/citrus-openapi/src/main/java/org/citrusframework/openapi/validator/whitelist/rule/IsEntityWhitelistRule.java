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
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.parameters.RequestBody;
import io.swagger.v3.oas.models.responses.ApiResponse;

import jakarta.annotation.Nullable;
import java.util.Objects;

class IsEntityWhitelistRule implements RequestOrResponseWhitelistRule {
    private final String entityName;

    @Override
    public boolean matches(final Message message, final ApiOperation operation, final Request request) {
        if (operation == null || operation.getOperation().getRequestBody() == null) {
            return false;
        }

        final RequestBody apiRequestBody = operation.getOperation().getRequestBody();

        // TODO: This should really respect the content-type of the response to filter schemas
        return apiRequestBody.getContent().values().stream()
                .map(MediaType::getSchema)
                .filter(Objects::nonNull)
                .map(Schema::get$ref)
                .filter(Objects::nonNull)
                .anyMatch($ref -> $ref.endsWith("/" + entityName));
    }

    @Override
    public boolean matches(final Message message, final ApiOperation operation, final Response response) {
        if (operation == null || operation.getOperation().getResponses() == null) {
            return false;
        }

        final ApiResponse apiResponse = getApiResponse(response, operation);
        if (apiResponse == null || apiResponse.getContent() == null) {
            return false;
        }

        // TODO: This should really respect the content-type of the response to filter schemas
        return apiResponse.getContent().values().stream()
                .map(MediaType::getSchema)
                .filter(Objects::nonNull)
                .map(Schema::get$ref)
                .filter(Objects::nonNull)
                .anyMatch($ref -> $ref.endsWith("/" + entityName));
    }

    @Override
    public String toString() {
        return "Is entity: " + entityName;
    }

    public IsEntityWhitelistRule(final String entityName) {
        this.entityName = Objects.requireNonNull(entityName);
    }

    public String getEntityName() {
        return entityName;
    }

    @Override
    public boolean equals(final Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }

        final IsEntityWhitelistRule that = (IsEntityWhitelistRule) o;

        return Objects.equals(getEntityName(), that.getEntityName());
    }

    @Override
    public int hashCode() {
        return Objects.hash(getEntityName());
    }

    // TODO: This logic is duplicated. Should move somewhere.
    @Nullable
    private ApiResponse getApiResponse(final Response response,
                                       final ApiOperation apiOperation) {
        final ApiResponse apiResponse =
                apiOperation.getOperation().getResponses().get(Integer.toString(response.getStatus()));
        if (apiResponse == null) {
            return apiOperation.getOperation().getResponses().getDefault();
        }
        return apiResponse;
    }
}
