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
package org.citrusframework.openapi.validator.model;

import com.fasterxml.jackson.databind.JsonNode;

import java.io.IOException;
import java.nio.charset.Charset;

public interface Body {
    /**
     * @return {@code true} if the bodies content contains at least one sign, otherwise {@code false}
     */
    boolean hasBody();

    /**
     * @return the bodies content as {@link JsonNode}
     * @throws IOException in case the transformation fails
     */
    JsonNode toJsonNode() throws IOException;

    /**
     * @param encoding the {@link Charset} the bodies content shall be converted to
     *
     * @return the bodies content as {@link String} converted with the specified encoding
     * @throws IOException in case the conversion fails
     */
    String toString(final Charset encoding) throws IOException;
}
