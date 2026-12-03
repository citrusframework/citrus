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

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.BooleanNode;
import com.fasterxml.jackson.databind.node.DoubleNode;
import com.fasterxml.jackson.databind.node.LongNode;
import com.fasterxml.jackson.databind.node.NullNode;
import com.fasterxml.jackson.databind.node.TextNode;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.citrusframework.openapi.validator.util.HttpParsingUtils.extractMultipartBoundary;
import static org.citrusframework.openapi.validator.util.HttpParsingUtils.isMultipartContentTypeAcceptedByConsumer;
import static org.citrusframework.openapi.validator.util.HttpParsingUtils.parseUrlEncodedFormDataBodyAsJson;
import static org.citrusframework.openapi.validator.util.HttpParsingUtils.parseUrlEncodedFormDataBodyAsJsonNode;
import static org.citrusframework.openapi.validator.util.ValidatorTestUtil.loadRawRequest;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.instanceOf;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class HttpParsingUtilsTest {

    @Test
    public void isMultipartContentTypeAcceptedByConsumer_accepted_whenSame() {
        assertTrue(isMultipartContentTypeAcceptedByConsumer(
                "multipart/form-data; boundary=---------------------------735323031399963166993862150",
                "multipart/form-data; boundary=---------------------------735323031399963166993862150"
        ));
    }

    @Test
    public void isMultipartContentTypeAcceptedByConsumer_rejected_whenDifferent() {
        assertFalse(isMultipartContentTypeAcceptedByConsumer(
                "multipart/form-data; boundary=---------------------------735323031399963166993862150",
                "multipart/form-data; boundary=---------------------------foobar"
        ));

        assertFalse(isMultipartContentTypeAcceptedByConsumer(
                "multipart/form-data; boundary=---------------------------foobar",
                "multipart/form-data; boundary=---------------------------735323031399963166993862150"
        ));
    }

    @Test
    public void isMultipartContentTypeAcceptedByConsumer_rejected_whenSameButNotMultipart() {
        assertFalse(isMultipartContentTypeAcceptedByConsumer(
                "text/plain",
                "text/plain"
        ));
    }

    @Test
    public void isMultipartContentTypeAcceptedByConsumer_accepted_whenWithBoundary() {
        assertTrue(isMultipartContentTypeAcceptedByConsumer(
                "multipart/form-data; boundary=---------------------------foobar",
                "multipart/form-data"
        ));
    }

    @Test
    public void extractMultipartBoundary_extractsBoundary() {
        assertEquals(extractMultipartBoundary("multipart/form-data; boundary=foobar").get(), "foobar");
    }

    @Test
    public void extractMultipartBoundary_returnsEmpty_ifNoBoundary() {
        assertEquals(extractMultipartBoundary("multipart/form-data"), Optional.empty());
    }

    @Test
    public void parseToJsonNode_successfullyParsesData() {
        final JsonNode tree = parseUrlEncodedFormDataBodyAsJsonNode(loadRawRequest("formdata-request"));

        assertThat(tree.has("string"), is(true));
        assertThat(tree.get("string"), instanceOf(TextNode.class));

        assertThat(tree.has("double"), is(true));
        assertThat(tree.get("double"), instanceOf(DoubleNode.class));

        assertThat(tree.has("bool"), is(true));
        assertThat(tree.get("bool"), instanceOf(BooleanNode.class));

        assertThat(tree.has("stringArray"), is(true));
        assertThat(tree.get("stringArray"), instanceOf(ArrayNode.class));

        assertThat(tree.has("numArray"), is(true));
        final JsonNode numArray = tree.get("numArray");
        assertThat(numArray, instanceOf(ArrayNode.class));
        assertThat((Iterable<JsonNode>) () -> numArray.elements(), everyItem(instanceOf(LongNode.class)));

        assertThat(tree.has("solo"), is(true));
        assertThat(tree.get("solo"), instanceOf(NullNode.class));
    }

    @Test
    public void parseToJson_successfullyParsesData() throws Exception {
        final String json = parseUrlEncodedFormDataBodyAsJson(loadRawRequest("formdata-request"));

        // on first deserialization the num array will be of type LongNode, on second it will be IntNode - force Long to get equality between
        // the result and the expected value
        final JsonNode tree = new ObjectMapper()
                .configure(DeserializationFeature.USE_LONG_FOR_INTS, true)
                .readTree(json);
        final JsonNode expected = parseUrlEncodedFormDataBodyAsJsonNode(loadRawRequest("formdata-request"));

        assertThat(tree, equalTo(expected));
    }
}
