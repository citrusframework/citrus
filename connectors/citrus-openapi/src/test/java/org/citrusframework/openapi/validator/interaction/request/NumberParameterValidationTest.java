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

import static org.citrusframework.openapi.validator.util.ParameterGenerator.enumeratedFloatParam;
import static org.citrusframework.openapi.validator.util.ParameterGenerator.floatParam;
import static org.citrusframework.openapi.validator.util.ParameterGenerator.floatParamFormat;
import static org.citrusframework.openapi.validator.util.ParameterGenerator.floatParamMultipleOf;
import static org.citrusframework.openapi.validator.util.ParameterGenerator.stringParam;
import static org.citrusframework.openapi.validator.util.ValidatorTestUtil.assertFail;
import static org.citrusframework.openapi.validator.util.ValidatorTestUtil.assertPass;

import org.citrusframework.openapi.validator.report.MessageResolver;
import org.citrusframework.openapi.validator.schema.SchemaValidator;
import io.swagger.v3.oas.models.OpenAPI;
import org.junit.jupiter.api.Test;

public class NumberParameterValidationTest {

    private final ParameterValidator classUnderTest = new ParameterValidator(
            new SchemaValidator(new OpenAPI(), new MessageResolver()), new MessageResolver());

    @Test
    public void validate_withNullValue_shouldPass_whenNotRequired() {
        assertPass(classUnderTest.validate((String) null, floatParam(false)));
    }

    @Test
    public void validate_withEmptyValue_shouldFail_whenNotRequired() {
        assertFail(classUnderTest.validate("", floatParam(false)),
                "validation.request.parameter.missing");
    }

    @Test
    public void validate_withNullValue_shouldFail_whenRequired() {
        assertFail(classUnderTest.validate((String) null, floatParam(true)),
                "validation.request.parameter.missing");
    }

    @Test
    public void validate_withEmptyValue_shouldFail_whenRequired() {
        assertFail(classUnderTest.validate("", floatParam(true)),
                "validation.request.parameter.missing");
    }

    @Test
    public void validate_withNonNumericValue_shouldFail() {
        assertFail(classUnderTest.validate("not-a-Number", floatParam()),
                "validation.request.parameter.schema.type");
    }

    @Test
    public void validate_withPositiveNumericValue_shouldPass() {
        assertPass(classUnderTest.validate("123.456", floatParam()));
    }

    @Test
    public void validate_withNegativeNumericValue_shouldPass() {
        assertPass(classUnderTest.validate("-123.456", floatParam()));
    }

    @Test
    public void validate_withValueGreaterThanMax_shouldFail_ifMaxSpecified() {
        assertFail(classUnderTest.validate("1.1", floatParam(null, 1.0)),
                "validation.request.parameter.schema.maximum");
    }

    @Test
    public void validate_withValueEqualToMax_shouldFail_ifExclusiveMaxSpecified() {
        assertFail(classUnderTest.validate("1.0", floatParam(null, 1.0, null, true)),
                "validation.request.parameter.schema.maximum");
    }

    @Test
    public void validate_withValueEqualToMin_shouldFail_ifExclusiveMinSpecified() {
        assertFail(classUnderTest.validate("1.0", floatParam(1.0, null, true, null)),
                "validation.request.parameter.schema.minimum");
    }

    @Test
    public void validate_withValueLessThanMin_shouldFail_ifMinSpecified() {
        assertFail(classUnderTest.validate("0.9", floatParam(1.0, null)),
                "validation.request.parameter.schema.minimum");
    }

    @Test
    public void validate_withValueInRange_shouldPass() {
        assertPass(classUnderTest.validate("1.1", floatParam(1.0, 1.2)));
    }

    @Test
    public void validate_withValueNotMultipleOf_shouldFail() {
        assertFail(classUnderTest.validate("1.6", floatParamMultipleOf(0.5f)),
                "validation.request.parameter.schema.multipleOf");
    }

    @Test
    public void validate_withValueMultipleOf_shouldPass() {
        assertPass(classUnderTest.validate("1.5", floatParamMultipleOf(0.5f)));
    }

    @Test
    public void validate_withFormatNull_shouldPass() {
        assertPass(classUnderTest.validate("25", floatParamFormat(null)));
    }

    @Test
    public void validate_withFormatUnknown_shouldPass() {
        assertPass(classUnderTest.validate("25", floatParamFormat("unknown")));
    }

    @Test
    public void validate_withNonNumericValueFormatUnknown_shouldFail() {
        assertFail(classUnderTest.validate("not-a-Number", floatParamFormat("unknown")),
                "validation.request.parameter.schema.type");
    }

    @Test
    public void validate_whenValidatorDoesNotSupportParameterType_shouldPass() {
        assertPass(classUnderTest.validate("invalid parameter", stringParam(true)));
    }

    @Test
    public void validate_withValidEnumeratedValue_shouldPass() {
        assertPass(classUnderTest.validate("2.0", enumeratedFloatParam(1.0f, 2.0f, 3.0f)));
    }

    @Test
    public void validate_withInvalidEnumeratedValue_shouldFail() {
        assertFail(classUnderTest.validate("1.4", enumeratedFloatParam(1.1f, 1.2f, 1.3f)),
                "validation.request.parameter.schema.enum");
    }

}
