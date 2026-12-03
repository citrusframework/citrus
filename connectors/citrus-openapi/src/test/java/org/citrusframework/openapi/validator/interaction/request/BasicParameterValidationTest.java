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
package org.citrusframework.openapi.validator.interaction.request;

import org.citrusframework.openapi.validator.report.MessageResolver;
import org.citrusframework.openapi.validator.report.ValidationReport;
import org.citrusframework.openapi.validator.schema.SchemaValidator;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.parameters.Parameter;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.function.Consumer;
import java.util.stream.Stream;

import static org.citrusframework.openapi.validator.util.ParameterGenerator.boolParam;
import static org.citrusframework.openapi.validator.util.ParameterGenerator.doubleParam;
import static org.citrusframework.openapi.validator.util.ParameterGenerator.emptyAllowedHeaderParam;
import static org.citrusframework.openapi.validator.util.ParameterGenerator.emptyAllowedNonConformHeaderParam;
import static org.citrusframework.openapi.validator.util.ParameterGenerator.emptyAllowedNonConformQueryParam;
import static org.citrusframework.openapi.validator.util.ParameterGenerator.emptyAllowedQueryParam;
import static org.citrusframework.openapi.validator.util.ParameterGenerator.floatParam;
import static org.citrusframework.openapi.validator.util.ParameterGenerator.intParam;
import static org.citrusframework.openapi.validator.util.ParameterGenerator.stringParam;
import static org.citrusframework.openapi.validator.util.ValidatorTestUtil.assertFail;
import static org.citrusframework.openapi.validator.util.ValidatorTestUtil.assertPass;

public class BasicParameterValidationTest {

    private final ParameterValidator parameterValidator = new ParameterValidator(
            new SchemaValidator(new OpenAPI(), new MessageResolver()), new MessageResolver());

    static Stream<TestCase> params() {
        return Stream.of(
                new TestCase("invalid integer should fail", "1.0", intParam(), assertFail("validation.request.parameter.schema.type")),
                new TestCase("empty integer should fail", "", intParam(), assertFail("validation.request.parameter.missing")),
                new TestCase("valid integer should pass", "333", intParam(), assertPass()),
                new TestCase("valid float param should pass", "1.0", floatParam(), assertPass()),
                new TestCase("empty float param should fail", "", floatParam(), assertFail("validation.request.parameter.missing")),
                new TestCase("valid double param should pass", "1.0", doubleParam(), assertPass()),
                new TestCase("empty required double param should fail", "", doubleParam(), assertFail("validation.request.parameter.missing")),
                new TestCase("invalid number param should fail", "1.0a", floatParam(), assertFail("validation.request.parameter.schema.type")),
                new TestCase("valid boolean param should pass", "true", boolParam(), assertPass()),
                new TestCase("empty required boolean param should fail", "", boolParam(), assertFail("validation.request.parameter.missing")),
                new TestCase("valid string param should pass", "aaa", stringParam(), assertPass()),
                new TestCase("null required string param should fail", null, stringParam(), assertFail("validation.request.parameter.missing")),
                new TestCase("empty required string param should fail when empty not allowed", "", stringParam(), assertFail("validation.request.parameter.missing")),
                new TestCase("empty required param should pass when empty allowed", "", emptyAllowedQueryParam(), assertPass()),
                new TestCase("empty required param should fail when empty allowed but not query param", "",
                        emptyAllowedHeaderParam(), assertFail("validation.request.parameter.missing")),
                new TestCase("null required param should fail", null, emptyAllowedQueryParam(), assertFail("validation.request.parameter.missing")),
                new TestCase("empty optional param should pass when empty allowed", "", emptyAllowedQueryParam(false), assertPass()),
                new TestCase("empty optional param should pass when not conform schema but empty allowed", "", emptyAllowedNonConformQueryParam(false), assertPass()),
                new TestCase("empty optional param should pass when conform schema and empty allowed but not query param", "", emptyAllowedHeaderParam(false), assertPass()),
                new TestCase("empty optional param should fail when not conform schema and empty allowed but not query param", "", emptyAllowedNonConformHeaderParam(false),
                        assertFail("validation.request.parameter.schema.pattern")),
                new TestCase("the null string param should pass when null not allowed", "null", stringParam(), assertPass())
        );
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("params")
    public void test(final TestCase testCase) {
        testCase.assertion().accept(parameterValidator.validate(testCase.value(), testCase.param()));
    }

    record TestCase(String description, String value, Parameter param, Consumer<ValidationReport> assertion) {
        @Override
        public String toString() {
            return description;
        }
    }

}
