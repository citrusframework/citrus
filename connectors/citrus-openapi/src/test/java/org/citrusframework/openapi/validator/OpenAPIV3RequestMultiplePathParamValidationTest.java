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

public class OpenAPIV3RequestMultiplePathParamValidationTest {

    final OpenApiInteractionValidator classUnderTest =
            createForSpecificationUrl("/org/citrusframework/openapi/validator/oai/v3/api-with-multiple-path-params.yaml").build();

    static Stream<TestCase> params() {
        return Stream.of(
                new TestCase("hyphenSeparator_shouldPass_whenValid", "/hyphenseparator/aaa-bbb/foo", passes()),
                new TestCase("hyphenSeparator_shouldFail_whenInvalid", "/hyphenseparator/aaa-/foo",
                        fails("validation.request.parameter.missing")),
                new TestCase("doublehyphenSeparator_shouldPass_whenValid", "/doublehyphenseparator/aaa--bbb/foo", passes()),
                new TestCase("doublehyphenSeparator_shouldFail_whenInvalid", "/doublehyphenseparator/--bbb/foo",
                        fails("validation.request.parameter.missing")),
                new TestCase("periodSeparator_shouldPass_whenValid", "/periodseparator/aaa.bbb/foo", passes()),
                new TestCase("periodSeparator_shouldFail_whenInvalid", "/periodseparator/aaa./foo",
                        fails("validation.request.parameter.missing"))
                // https://github.com/swagger-api/swagger-parser/issues/1169
                // As at v2.0.20 the parser mis-handles separators other than '-' and '.'
                // new TestCase("underscoreSeparator_shouldPass_whenValid", "/underscoreseparator/aaa_bbb/foo", passes()),
                // new TestCase("colonSeparator_shouldPass_whenValid", "/colonseparator/aaa:bbb/foo", passes()),
        );
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("params")
    public void test(final TestCase testCase) {
        final Request request = SimpleRequest.Builder
                .get(testCase.requestPath())
                .build();
        testCase.assertion().accept(classUnderTest.validateRequest(request));
    }

    record TestCase(String testName, String requestPath, Consumer<ValidationReport> assertion) {
        @Override
        public String toString() {
            return testName;
        }
    }

    private static Consumer<ValidationReport> passes() {
        return ValidatorTestUtil::assertPass;
    }

    private static Consumer<ValidationReport> fails(final String expectedKey) {
        return r -> assertFail(r, expectedKey);
    }
}
