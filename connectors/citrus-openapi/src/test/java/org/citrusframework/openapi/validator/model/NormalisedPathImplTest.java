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

import org.junit.jupiter.api.Test;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;

public class NormalisedPathImplTest {

    @Test
    public void normalises_withNullPathPrefix() {
        final NormalisedPathImpl normalisedPath = new NormalisedPathImpl("foo/bar", null);
        assertThat(normalisedPath.normalised(), is("/foo/bar"));
    }

    @Test
    public void normalises_withEmptyPathPrefix() {
        final NormalisedPathImpl normalisedPath = new NormalisedPathImpl("foo/bar", "");
        assertThat(normalisedPath.normalised(), is("/foo/bar"));
    }

    @Test
    public void normalises_withSingleSlashPathPrefix() {
        final NormalisedPathImpl normalisedPath = new NormalisedPathImpl("foo/bar", "/");
        assertThat(normalisedPath.normalised(), is("/foo/bar"));
    }

    @Test
    public void normalises_withPathPrefix_withNoTrailingSlash() {
        final NormalisedPathImpl normalisedPath = new NormalisedPathImpl("foo/bar", "foo");
        assertThat(normalisedPath.normalised(), is("/bar"));
    }

    @Test
    public void normalises_withPathPrefix_withTrailingSlash() {
        final NormalisedPathImpl normalisedPath = new NormalisedPathImpl("foo/bar", "foo/");
        assertThat(normalisedPath.normalised(), is("/bar"));
    }

    @Test
    public void normalises_withPathPrefix_withLeadingSlash() {
        final NormalisedPathImpl normalisedPath = new NormalisedPathImpl("/foo/bar", "/foo");
        assertThat(normalisedPath.normalised(), is("/bar"));
    }

    @Test
    public void normalises_withPathPrefix_withLeadingAndTrailingSlash() {
        final NormalisedPathImpl normalisedPath = new NormalisedPathImpl("foo/bar", "/foo/");
        assertThat(normalisedPath.normalised(), is("/bar"));
    }

    @Test
    public void normalises_withPathPrefix_withWhitespace() {
        final NormalisedPathImpl normalisedPath = new NormalisedPathImpl("foo/bar", " /foo ");
        assertThat(normalisedPath.normalised(), is("/bar"));
    }

    @Test
    public void normalises_withNullPathPrefix_withWhitespace() {
        final NormalisedPathImpl normalisedPath = new NormalisedPathImpl("  foo/bar ", null);
        assertThat(normalisedPath.normalised(), is("/foo/bar"));
    }

    @Test
    public void normalises_withPathOnlyStartingWithPrefix() {
        final NormalisedPathImpl normalisedPath = new NormalisedPathImpl("/foo123", "/foo");
        assertThat(normalisedPath.normalised(), is("/foo123"));
    }

    @Test
    public void normalises_withTrailingSlash() {
        final NormalisedPathImpl normalisedPath = new NormalisedPathImpl("/foo/bar/", null);
        assertThat(normalisedPath.normalised(), is("/foo/bar/"));
    }
}
