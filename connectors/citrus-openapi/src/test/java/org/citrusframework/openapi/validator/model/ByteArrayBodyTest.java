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
 * - compare the parsed JSON node independent of the platform line separator
 */
package org.citrusframework.openapi.validator.model;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import java.io.IOException;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.is;

public class ByteArrayBodyTest {
    @Test
    public void hasBody_falseIfEmpty() {
        assertThat(new ByteArrayBody(new byte[0]).hasBody(), is(false));
        assertThat(new ByteArrayBody("".getBytes()).hasBody(), is(false));
    }

    @Test
    public void hasBody_trueIfNotEmpty() {
        assertThat(new ByteArrayBody(new byte[]{1}).hasBody(), is(true));
        assertThat(new ByteArrayBody("1".getBytes()).hasBody(), is(true));
    }

    @Test
    public void toJsonNode_convertsTheContentIntoAJsonNode() throws IOException {
        final JsonNode result = new ByteArrayBody("{\"key\":\"value\"}".getBytes()).toJsonNode();
        assertThat(result.toString(), equalTo("{\"key\":\"value\"}"));
    }

    @Test
    public void toString_convertsTheContentIntoAString() {
        assertThat(new ByteArrayBody("123".getBytes()).toString(UTF_8), equalTo("123"));
    }
}
