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
package org.citrusframework.openapi.validator;

import org.citrusframework.openapi.validator.model.Request;
import org.citrusframework.openapi.validator.model.SimpleRequest;
import org.citrusframework.openapi.validator.report.ValidationReport;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import static org.citrusframework.openapi.validator.util.ValidatorTestUtil.assertPass;
import static java.util.stream.Collectors.toList;
import static org.junit.jupiter.api.Assertions.assertEquals;

public class OpenApiInteractionValidatorBase64ValidationTest {

    private static Locale originalLocale;

    @BeforeAll
    static void forceEnglishLocale() {
        originalLocale = Locale.getDefault();
        Locale.setDefault(Locale.ENGLISH);
    }

    @AfterAll
    static void restoreLocale() {
        Locale.setDefault(originalLocale);
    }

    private final OpenApiInteractionValidator swaggerValidator =
            OpenApiInteractionValidator.createForSpecificationUrl("/org/citrusframework/openapi/validator/oai/v2/api-string-byte-pattern.json").build();
    private final OpenApiInteractionValidator openApi3Validator =
            OpenApiInteractionValidator.createForSpecificationUrl("/org/citrusframework/openapi/validator/oai/v3/api-string-byte-pattern.yaml").build();

    private static SimpleRequest buildValidBase64Request() {
        return SimpleRequest.Builder
                .post("/test/QmFzZTY0/QXJyYXkx,QXJyYXky/QmFzZTY0/QXJyYXkx,QXJyYXky/a/aa,aaa/a/aa,aaa")
                .withContentType("application/json")
                .withQueryParam("queryByte", "QmFzZTY0")
                .withQueryParam("queryByteArray", "QXJyYXkx", "QXJyYXky")
                .withQueryParam("refQueryByte", "QmFzZTY0")
                .withQueryParam("refQueryByteArray", "QXJyYXkx", "QXJyYXky")
                .withQueryParam("queryPattern", "a")
                .withQueryParam("queryPatternArray", "aa", "aaa")
                .withQueryParam("refQueryPattern", "a")
                .withQueryParam("refQueryPatternArray", "aa", "aaa")
                .withHeader("headerByte", "QmFzZTY0")
                .withHeader("headerByteArray", "QXJyYXkx,QXJyYXky")
                .withHeader("refHeaderByte", "QmFzZTY0")
                .withHeader("refHeaderByteArray", "QXJyYXkx,QXJyYXky")
                .withHeader("headerPattern", "a")
                .withHeader("headerPatternArray", "aa,aaa")
                .withHeader("refHeaderPattern", "a")
                .withHeader("refHeaderPatternArray", "aa,aaa")
                .withBody("{\n" +
                        "  \"byte\": \"QmFzZTY0\",\n" +
                        "  \"byteArray\": [\n" +
                        "    \"QXJyYXkx\",\n" +
                        "    \"QXJyYXky\"\n" +
                        "  ],\n" +
                        "  \"pattern\": \"a\",\n" +
                        "  \"patternArray\": [\n" +
                        "    \"aa\",\n" +
                        "    \"aaa\"\n" +
                        "  ],\n" +
                        "  \"ref\": {\n" +
                        "    \"byte\": \"QmFzZTY0\",\n" +
                        "    \"byteArray\": [\n" +
                        "      \"QXJyYXkx\",\n" +
                        "      \"QXJyYXky\"\n" +
                        "    ],\n" +
                        "    \"pattern\": \"a\",\n" +
                        "    \"patternArray\": [\n" +
                        "      \"aa\",\n" +
                        "      \"aaa\"\n" +
                        "    ]\n" +
                        "  }\n" +
                        "}")
                .build();
    }

    private static SimpleRequest buildInvalidBase64Request() {
        return SimpleRequest.Builder
                .post("/test/bb/c,d/b/c,d/b/c,d/b/c,d")
                .withContentType("application/json")
                .withQueryParam("queryByte", "b")
                .withQueryParam("queryByteArray", "c", "d")
                .withQueryParam("refQueryByte", "b")
                .withQueryParam("refQueryByteArray", "c", "d")
                .withQueryParam("queryPattern", "b")
                .withQueryParam("queryPatternArray", "c", "d")
                .withQueryParam("refQueryPattern", "b")
                .withQueryParam("refQueryPatternArray", "c", "d")
                .withHeader("headerByte", "b@@a")
                .withHeader("headerByteArray", "c,d")
                .withHeader("refHeaderByte", "bz!z")
                .withHeader("refHeaderByteArray", "c,d")
                .withHeader("headerPattern", "b")
                .withHeader("headerPatternArray", "c,d")
                .withHeader("refHeaderPattern", "b")
                .withHeader("refHeaderPatternArray", "c,d")
                .withBody("{\n" +
                        "  \"byte\": \"b\",\n" +
                        "  \"byteArray\": [\n" +
                        "    \"c\",\n" +
                        "    \"d\"\n" +
                        "  ],\n" +
                        "  \"pattern\": \"b\",\n" +
                        "  \"patternArray\": [\n" +
                        "    \"c\",\n" +
                        "    \"d\"\n" +
                        "  ],\n" +
                        "  \"ref\": {\n" +
                        "    \"byte\": \"b\",\n" +
                        "    \"byteArray\": [\n" +
                        "      \"c\",\n" +
                        "      \"d\"\n" +
                        "    ],\n" +
                        "    \"pattern\": \"b\",\n" +
                        "    \"patternArray\": [\n" +
                        "      \"c\",\n" +
                        "      \"d\"\n" +
                        "    ]\n" +
                        "  }\n" +
                        "}")
                .build();
    }

    private static void assertInvalidBase64Result(final ValidationReport result) {
        final List<String> list = result.getMessages().stream()
                .map(message ->
                        message.getContext().get().getParameter()
                                .map(parameter -> parameter.getName() + ": " + message.getMessage())
                                .orElseGet(message::getMessage)
                )
                .sorted()
                .collect(toList());

        assertEquals(
                Stream.of(
                        "does not match the regex pattern a+",
                        "does not match the regex pattern a+",
                        "does not match the regex pattern a+",
                        "does not match the regex pattern a+",
                        "does not match the regex pattern a+",
                        "does not match the regex pattern a+",
                        "headerPattern: does not match the regex pattern a+",
                        "headerPatternArray: does not match the regex pattern a+",
                        "headerPatternArray: does not match the regex pattern a+",
                        "pathPattern: does not match the regex pattern a+",
                        "pathPatternArray: does not match the regex pattern a+",
                        "pathPatternArray: does not match the regex pattern a+",
                        "queryPattern: does not match the regex pattern a+",
                        "queryPatternArray: does not match the regex pattern a+",
                        "queryPatternArray: does not match the regex pattern a+",
                        "refHeaderPattern: does not match the regex pattern a+",
                        "refHeaderPatternArray: does not match the regex pattern a+",
                        "refHeaderPatternArray: does not match the regex pattern a+",
                        "refPathPattern: does not match the regex pattern a+",
                        "refPathPatternArray: does not match the regex pattern a+",
                        "refPathPatternArray: does not match the regex pattern a+",
                        "refQueryPattern: does not match the regex pattern a+",
                        "refQueryPatternArray: does not match the regex pattern a+",
                        "refQueryPatternArray: does not match the regex pattern a+",
                        "headerByte: does not match the byte pattern",
                        "headerByteArray: does not match the byte pattern",
                        "headerByteArray: does not match the byte pattern",
                        "refHeaderByte: does not match the byte pattern",
                        "refHeaderByteArray: does not match the byte pattern",
                        "refHeaderByteArray: does not match the byte pattern",
                        "pathByte: does not match the byte pattern",
                        "pathByteArray: does not match the byte pattern",
                        "pathByteArray: does not match the byte pattern",
                        "refPathByte: does not match the byte pattern",
                        "refPathByteArray: does not match the byte pattern",
                        "refPathByteArray: does not match the byte pattern",
                        "does not match the byte pattern",
                        "does not match the byte pattern",
                        "does not match the byte pattern",
                        "does not match the byte pattern",
                        "does not match the byte pattern",
                        "does not match the byte pattern",
                        "queryByte: does not match the byte pattern",
                        "queryByteArray: does not match the byte pattern",
                        "queryByteArray: does not match the byte pattern",
                        "refQueryByte: does not match the byte pattern",
                        "refQueryByteArray: does not match the byte pattern",
                        "refQueryByteArray: does not match the byte pattern"
                ).sorted().toList(),
                list
        );
    }

    @Test
    public void validBase64_Swagger() {
        // given:
        final Request request = buildValidBase64Request();

        // when:
        final ValidationReport result = swaggerValidator.validateRequest(request);

        // then:
        assertPass(result);
    }

    @Test
    public void validBase64_OpenApi3() {
        // given:
        final Request request = buildValidBase64Request();

        // when:
        final ValidationReport result = openApi3Validator.validateRequest(request);

        // then:
        assertPass(result);
    }

    @Test
    public void invalidBase64_Swagger() {
        // given:
        final Request request = buildInvalidBase64Request();

        // when:
        final ValidationReport result = swaggerValidator.validateRequest(request);

        // then:
        assertInvalidBase64Result(result);
    }

    @Test
    public void invalidBase64_OpenApi3() {
        // given:
        final Request request = buildInvalidBase64Request();

        // when:
        final ValidationReport result = openApi3Validator.validateRequest(request);

        // then:
        assertInvalidBase64Result(result);
    }
}
