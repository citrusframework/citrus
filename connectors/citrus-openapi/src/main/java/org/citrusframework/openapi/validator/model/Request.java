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

import org.citrusframework.openapi.validator.util.ContentTypeUtils;

import jakarta.annotation.Nonnull;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;

import static org.citrusframework.openapi.validator.model.Headers.CONTENT_TYPE;

/**
 * Implementation-agnostic representation of a HTTP request
 */
public interface Request {

    /**
     * Supported HTTP request methods
     */
    enum Method {
        GET,
        POST,
        PUT,
        PATCH,
        DELETE,
        HEAD,
        OPTIONS,
        TRACE
    }

    /**
     * @return the request path
     */
    @Nonnull
    String getPath();

    /**
     * @return the HTTP request method ("GET", "PUT" etc.)
     */
    @Nonnull
    Method getMethod();

    /**
     * @return the request body as {@link String}
     * @deprecated use {@link #getRequestBody()}. This method will be removed in a future release.
     */
    @Nonnull
    @Deprecated
    Optional<String> getBody();

    /**
     * @return the request body
     */
    @Nonnull
    default Optional<Body> getRequestBody() {
        return getBody()
                .map(content -> {
                    final String contentType = getContentType().orElse(null);
                    final Charset charset = ContentTypeUtils.getCharsetFromContentType(contentType)
                            .orElse(StandardCharsets.UTF_8);
                    return new StringBody(content, charset);
                });
    }

    /**
     * @return the collection of query parameter names present on this request
     */
    @Nonnull
    Collection<String> getQueryParameters();

    /**
     * Get the collection of query parameter values for the query param with the given name.
     *
     * @param name The name of the parameter to retrieve. If not differently specified this name is case insensitive.
     *
     * @return The query parameter values for that param; or empty list
     */
    @Nonnull
    Collection<String> getQueryParameterValues(String name);

    /**
     * Get the collection of headers on this request.
     * <p>
     * Result will include key and all values (in the case of multiple headers with the same key)
     *
     * @return The map of <code>key-&gt;values</code> for the headers associated with this request.
     */
    @Nonnull
    Map<String, Collection<String>> getHeaders();

    /**
     * Get the collection of header values for the header param with the given name.
     *
     * @param name The (case insensitive) name of the parameter to retrieve
     *
     * @return The header values for that param; or empty list
     */
    @Nonnull
    Collection<String> getHeaderValues(String name);

    /**
     * Get the first of header value for the header param with the given name (if any exist).
     *
     * @param name The (case insensitive) name of the parameter to retrieve
     *
     * @return The first header value for that param (if it exists)
     */
    @Nonnull
    default Optional<String> getHeaderValue(final String name) {
        return getHeaderValues(name).stream().findFirst();
    }

    /**
     * Get the content-type header of this request, if it has been set.
     *
     * @return The content-type header, or empty if it has not been set.
     */
    @Nonnull
    default Optional<String> getContentType() {
        return getHeaderValue(CONTENT_TYPE);
    }

}
