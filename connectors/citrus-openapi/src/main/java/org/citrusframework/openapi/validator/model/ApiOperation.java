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
package org.citrusframework.openapi.validator.model;

import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;

import jakarta.annotation.Nonnull;

import static java.util.Objects.requireNonNull;

/**
 * A container representing a single API operation.
 * <p>
 * This includes the path, method and operation components from the OAI spec object. Used as a
 * convenience to hold related information in one place.
 */
public class ApiOperation {
    private final ApiPath apiPath;
    private final NormalisedPath requestPath;
    private final PathItem.HttpMethod method;
    private final Operation operation;

    public ApiOperation(@Nonnull final ApiPath apiPath,
                        @Nonnull final NormalisedPath requestPath,
                        @Nonnull final PathItem.HttpMethod method,
                        @Nonnull final Operation operation) {

        this.apiPath = requireNonNull(apiPath, "A path string is required");
        this.requestPath = requireNonNull(requestPath, "An api path is required");
        this.method = requireNonNull(method, "A request method is required");
        this.operation = requireNonNull(operation, "A operation object is required");
    }

    /**
     * @return The path the operation is on
     */
    @Nonnull
    public ApiPath getApiPath() {
        return apiPath;
    }

    /**
     * @return The normalised path from original request
     */
    @Nonnull
    public NormalisedPath getRequestPath() {
        return requestPath;
    }

    /**
     * @return The method the operation is on
     */
    @Nonnull
    public PathItem.HttpMethod getMethod() {
        return method;
    }

    /**
     * @return The operation object from the OAI specification
     */
    @Nonnull
    public Operation getOperation() {
        return operation;
    }
}
