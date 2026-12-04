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
import org.citrusframework.openapi.validator.util.ValidatorTestUtil;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.function.Consumer;
import java.util.stream.Stream;

import static org.citrusframework.openapi.validator.OpenApiInteractionValidator.createForSpecificationUrl;
import static org.citrusframework.openapi.validator.util.ValidatorTestUtil.assertFail;

public class OpenAPIV3RequestContentTypeValidationTest {

    final OpenApiInteractionValidator classUnderTest =
            createForSpecificationUrl("/org/citrusframework/openapi/validator/oai/v3/api-with-complex-contenttypes.yaml").build();

    static Stream<TestCase> params() {
        return Stream.of(
                new TestCase("singleContentType_validRequest", "/request/nonwildcard/single", "application/json", passes()),
                new TestCase("singleContentType_invalidRequest", "/request/nonwildcard/single", "text/plain", fails()),
                new TestCase("singleContentType_invalidRequest_emptyContentType", "/request/nonwildcard/single", "", fails()),
                new TestCase("multipleContentType_validRequest", "/request/nonwildcard/multiple", "text/plain", passes()),
                new TestCase("multipleContentType_invalidRequest", "/request/nonwildcard/multiple", "image/png", fails()),
                new TestCase("globalWildcards_validRequest", "/request/wildcard/global", "image/jpeg", passes()),
                new TestCase("subtypeWildcards_validRequest", "/request/wildcard/subtype", "image/jpeg", passes()),
                new TestCase("subtypeWildcards_invalidRequest", "/request/wildcard/subtype", "text/xml", fails()),
                new TestCase("mixedWildcards_validRequest", "/request/wildcard/subtype", "image/jpeg", passes()),
                new TestCase("mixedWildcards_invalidRequest", "/request/wildcard/subtype", "text/xml", fails())
        );
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("params")
    public void test(final TestCase testCase) {
        final Request request = SimpleRequest.Builder
                .post(testCase.requestPath())
                .withContentType(testCase.requestContentType())
                .build();
        testCase.assertion().accept(classUnderTest.validateRequest(request));
    }

    record TestCase(String testName, String requestPath, String requestContentType, Consumer<ValidationReport> assertion) {
        @Override
        public String toString() {
            return testName;
        }
    }

    private static Consumer<ValidationReport> passes() {
        return ValidatorTestUtil::assertPass;
    }

    private static Consumer<ValidationReport> fails() {
        return r -> assertFail(r, "validation.request.contentType.notAllowed");
    }

}
