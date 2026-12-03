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
package org.citrusframework.openapi.validator.util;

import static org.apache.commons.lang3.StringUtils.isBlank;

public class StringUtils {

    /**
     * Require that the given value is non-empty.
     *
     * @param value The value to check
     * @param msg The message to emit if validation fails
     *
     * @return the input value
     *
     * @throws IllegalArgumentException If the input value is null or empty
     */
    public static String requireNonEmpty(final String value, final String msg) {
        if (isBlank(value)) {
            throw new IllegalArgumentException(msg);
        }
        return value;
    }

    private StringUtils() { }

    /**
     * Adds "\r\n" to the beginning and to the end of the string if not there
     * @param string - string to wrap
     * @param doNotAddIfAlreadyThere - when true, it won't append/prepend string with the new lines if they are already there
     */
    public static String addOpeningAndTrailingNewlines(final String string, final boolean doNotAddIfAlreadyThere) {
        final StringBuilder withNewlines = new StringBuilder(string);

        if (!(string.startsWith("\r\n") && doNotAddIfAlreadyThere)) {
            withNewlines.insert(0, "\r\n");
        }

        if (!(string.endsWith("\r\n") && doNotAddIfAlreadyThere)) {
            withNewlines.append("\r\n");
        }
        return withNewlines.toString();
    }

    /**
     * Inserts indentStr before every line
     *
     * @param stringToIndent
     * @param indentStr
     * @return
     */
    public static String indentString(final String stringToIndent, final String indentStr) {
        return indentStr + stringToIndent.replace("\n", "\n" + indentStr);
    }

}
