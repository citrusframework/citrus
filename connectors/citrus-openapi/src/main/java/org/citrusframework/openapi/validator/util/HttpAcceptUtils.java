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
package org.citrusframework.openapi.validator.util;

import jakarta.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

import static org.apache.commons.lang3.StringUtils.isBlank;

/**
 * Utils for parsing a HTTP Accept header into a list of media types
 */
public final class HttpAcceptUtils {

    /**
     * Split the given header value into individual media types that can then be parsed as necessary.
     * <p>
     * This implementation supports the presence of commas within parameters e.g.
     * <code>application/hal+json;charset=UTF-8, foo/bar; q="A,B,C"</code>
     *
     * @param acceptHeaderValue The header to split.
     *
     * @return A list of media type strings from the accept header after splitting
     */
    public static List<String> splitAcceptHeader(@Nullable final String acceptHeaderValue) {
        if (isBlank(acceptHeaderValue)) {
            return List.of();
        }
        final List<String> result = new ArrayList<>();
        StringBuilder currentValue = new StringBuilder();
        boolean inQuotedValue = false;
        for (int i = 0; i < acceptHeaderValue.length(); i++) {
            final char c = acceptHeaderValue.charAt(i);
            if (c == ',' && !inQuotedValue) {
                result.add(currentValue.toString().trim());
                currentValue = new StringBuilder();
                continue;
            } else if (c == '"') {
                inQuotedValue = !inQuotedValue;
            }
            currentValue.append(c);
        }
        result.add(currentValue.toString().trim());
        return result;
    }

    private HttpAcceptUtils() {

    }

}
