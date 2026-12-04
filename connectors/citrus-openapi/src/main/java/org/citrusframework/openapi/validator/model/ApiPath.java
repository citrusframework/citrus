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
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Representation of a path within an OpenAPI / Swagger specification.
 * <p>
 * Has methods for extracting path params from path parts and comparing against a request path.
 */
public interface ApiPath extends NormalisedPath {

    /**
     * Determine if the given request path matches this API path, taking into consideration path params.
     * <p>
     * Note that this method does not validate path params in the incoming request path part - it merely indicates
     * that it matches the template described in the API path expression.
     *
     * @param requestPath The request path to test
     *
     * @return true if the incoming request path matches against the template defined in this API path; false otherwise.
     */
    boolean matches(NormalisedPath requestPath);

    /**
     * Determine if the given request path part matches against the corresponding path part in this API path,
     * taking into consideration path params.
     * <p>
     * Note that this method does not validate path params in the incoming request path part - it merely indicates
     * that it matches the template described in the API path expression.
     *
     * @param index The path part index to compare
     * @param requestPathPart The request path part to match
     *
     * @return true if the incoming request path part matches against the template defined in this API path; false otherwise.
     *
     * @throws IndexOutOfBoundsException if the provided index is not a valid index
     */
    boolean partMatches(int index, @Nonnull String requestPathPart);

    /**
     * @return Whether the path part at the given index contains one or more path params (e.g. "/my/{param}/")
     *
     * @throws IndexOutOfBoundsException if the provided index is not a valid index
     */
    boolean hasParams(int index);

    /**
     * @return The parameter name(s) in the path part at the given index, or an empty list if the given
     * part does not have a parameter. Parameter names are returned in order.
     *
     * @throws IndexOutOfBoundsException if the provided index is not a valid index
     */
    List<String> paramNames(int index);

    /**
     * Extract the param values for each param in the indexed path part, extracted from the given request path part.
     *
     * @param index The index of the path part to extract templated params with
     * @param requestPathPart The request path part to extract param values from
     *
     * @return The (name, value) for each path param in the given part. If the param could not be found, will be empty.
     *
     * @throws IndexOutOfBoundsException if the provided index is not a valid index
     */
    Map<String, Optional<String>> paramValues(int index, String requestPathPart);

}
