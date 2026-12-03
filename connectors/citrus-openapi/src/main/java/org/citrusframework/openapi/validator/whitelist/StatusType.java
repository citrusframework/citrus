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
package org.citrusframework.openapi.validator.whitelist;

public enum StatusType {
    /**
     * All success (2xx) status codes
     */
    SUCCESS("2\\d\\d"),
    /**
     * All redirect (3xx) status codes
     */
    REDIRECTION("3\\d\\d"),
    /**
     * All client error (4xx) status codes
     */
    CLIENT_ERROR("4\\d\\d"),
    /**
     * All server error (5xx) status codes
     */
    SERVER_ERROR("5\\d\\d");

    private final String pattern;

    StatusType(final String pattern) {
        this.pattern = pattern;
    }

    public boolean matches(final int status) {
        return String.valueOf(status).matches(pattern);
    }

    @Override
    public String toString() {
        return pattern.replace("\\d", "x");
    }
}
