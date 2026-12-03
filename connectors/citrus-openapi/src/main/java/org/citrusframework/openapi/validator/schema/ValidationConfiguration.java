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
package org.citrusframework.openapi.validator.schema;

/**
 * Validation configuration for Open API validation.
 *
 * <p>This allows you to configure the following aspects of validation:</p>
 * <ul>
 * <li>The maximum size of the JSON schema cache (see {@link #setMaxCacheSize(int)})</li>
 * </ul>
 */
public class ValidationConfiguration {
    private static final int DEFAULT_MAX_CACHE_SIZE = 100;
    private int maxCacheSize = DEFAULT_MAX_CACHE_SIZE;

    /**
     * Specifies the maximum number of JsonSchema entries the cache in {@link SchemaValidator} may contain.
     * @return the maximum number of the cache.
     */
    public int getMaxCacheSize() {
        return maxCacheSize;
    }

    public ValidationConfiguration setMaxCacheSize(final int maxCacheSize) {
        this.maxCacheSize = maxCacheSize;
        return this;
    }

    /**
     * If the maxCacheSize is less than or equal to 0, then disable jsonSchemaCache in {@link SchemaValidator}.
     * @return boolean
     */
    public boolean isCacheEnabled() {
        return getMaxCacheSize() > 0;
    }
}