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

import jakarta.annotation.Nonnull;
import jakarta.annotation.Nullable;

import static java.util.Objects.requireNonNull;

/**
 * After trying to find the best matching {@link ApiOperation} this model contains the information
 * if the path is defined, the operation is allowed and if so the {@link ApiOperation} itself, too.
 */
public class ApiOperationMatch {

    /**
     * The searched path is not defined in the API definition.
     */
    public static ApiOperationMatch MISSING_PATH = new ApiOperationMatch(false, false, null);

    /**
     * The searched path is defined in the API definition, but the HTTP method is not allowed.
     */
    public static ApiOperationMatch NOT_ALLOWED_OPERATION = new ApiOperationMatch(true, false, null);

    private final boolean pathFound;
    private final boolean operationAllowed;
    private final ApiOperation apiOperation;

    /**
     * If and only if a {@link ApiOperation} was found this {@link ApiOperationMatch} contains it.
     *
     * @param apiOperation the found, matching {@link ApiOperation}
     */
    public ApiOperationMatch(@Nonnull final ApiOperation apiOperation) {
        this(true, true, apiOperation);
    }

    private ApiOperationMatch(final boolean pathFound, final boolean operationAllowed, @Nullable final ApiOperation apiOperation) {
        this.pathFound = pathFound;
        this.operationAllowed = operationAllowed;
        if (pathFound && operationAllowed) {
            requireNonNull(apiOperation, "A path string is required");
        }
        this.apiOperation = apiOperation;
    }

    /**
     * @return if a matching path was found
     */
    public boolean isPathFound() {
        return pathFound;
    }

    /**
     * @return if the operation is allowed on the matched path
     */
    public boolean isOperationAllowed() {
        return operationAllowed;
    }

    /**
     * @return the {@link ApiOperation} on the matched path and operation
     */
    public ApiOperation getApiOperation() {
        if (!pathFound || !operationAllowed) {
            throw new IllegalStateException("No API operation found.");
        }
        return apiOperation;
    }
}
