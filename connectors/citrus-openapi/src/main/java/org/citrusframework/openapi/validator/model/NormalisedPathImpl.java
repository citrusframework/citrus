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
import java.util.List;

import static java.util.Arrays.asList;
import static java.util.Collections.unmodifiableList;
import static java.util.Objects.requireNonNull;
import static org.apache.commons.lang3.StringUtils.appendIfMissing;
import static org.apache.commons.lang3.StringUtils.prependIfMissing;
import static org.apache.commons.lang3.StringUtils.trimToEmpty;

public class NormalisedPathImpl implements NormalisedPath {

    private final List<String> pathParts;
    private final String original;
    private final String normalised;

    public NormalisedPathImpl(@Nonnull final String path, @Nullable final String apiPrefix) {
        original = requireNonNull(path, "A path is required");
        normalised = normalise(apiPrefix, path);

        // We have normalized to start with a leading "/"; this will result in an empty path element
        pathParts = unmodifiableList(asList(normalised.substring(1).split("/")));
    }

    @Override
    public int numberOfParts() {
        return pathParts.size();
    }

    @Override
    @Nonnull
    public String part(final int index) {
        return pathParts.get(index);
    }

    @Override
    @Nonnull
    public String original() {
        return original;
    }

    @Override
    @Nonnull
    public String normalised() {
        return normalised;
    }

    private static String normalise(@Nullable final String prefix, @Nonnull final String requestPath) {
        final String trimmedPath = trimPrefix(normaliseToLeadingSlash(prefix), normaliseToLeadingSlash(requestPath));
        return normaliseToLeadingSlash(trimmedPath);
    }

    private static String trimPrefix(@Nullable final String apiPrefix, @Nonnull final String requestPath) {
        if (apiPrefix == null || !requestPath.startsWith(apiPrefix)) {
            return requestPath;
        }
        if (requestPath.length() != apiPrefix.length() && !requestPath.startsWith(appendIfMissing(apiPrefix, "/"))) {
            return requestPath;
        }
        return requestPath.substring(apiPrefix.length());
    }

    private static String normaliseToLeadingSlash(@Nullable final String pathPart) {
        return prependIfMissing(trimToEmpty(pathPart), "/");
    }

}
