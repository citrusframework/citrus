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

import java.io.ByteArrayInputStream;
import java.io.IOException;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.is;

public class InputStreamBodyTest {
    private static InputStreamBody inputStreamBody(final byte[] bytes) {
        return new InputStreamBody(new ByteArrayInputStream(bytes));
    }

    private static InputStreamBody inputStreamBody(final String string) {
        return inputStreamBody(string.getBytes());
    }

    @Test
    public void hasBody_falseIfEmpty() {
        assertThat(inputStreamBody("").hasBody(), is(false));
        assertThat(inputStreamBody(new byte[0]).hasBody(), is(false));
    }

    @Test
    public void hasBody_trueIfNotEmpty() {
        assertThat(inputStreamBody("test").hasBody(), is(true));
        assertThat(inputStreamBody(" ").hasBody(), is(true));
        assertThat(inputStreamBody(new byte[]{1}).hasBody(), is(true));
    }

    @Test
    public void toJsonNode_convertsTheContentIntoAJsonNode() throws IOException {
        final JsonNode result = inputStreamBody("{\"key\":\"value\"}").toJsonNode();
        assertThat(result.toString(), equalTo("{\"key\":\"value\"}"));
    }

    @Test
    public void toJsonNode_doesWorkEvenAfterPeekingTheInputStream() throws IOException {
        final Body body = inputStreamBody("{\"key\":\"value\"}");
        assertThat(body.hasBody(), is(true));
        assertThat(body.toJsonNode().toString(), equalTo("{\"key\":\"value\"}"));
    }

    @Test
    public void toString_convertsTheContentIntoAString() throws IOException {
        assertThat(inputStreamBody("123").toString(UTF_8), equalTo("123"));
    }

    @Test
    public void toString_doesWorkEvenAfterPeekingTheInputStream() throws IOException {
        final Body body = inputStreamBody("123");
        assertThat(body.hasBody(), is(true));
        assertThat(body.toString(UTF_8), equalTo("123"));
    }
}
