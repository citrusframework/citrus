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
import org.citrusframework.openapi.validator.schema.SchemaValidator;
import io.swagger.v3.oas.models.OpenAPI;
import org.junit.jupiter.api.Test;

import static org.citrusframework.openapi.validator.util.ParameterGenerator.enumeratedIntParam;
import static org.citrusframework.openapi.validator.util.ParameterGenerator.intParam;
import static org.citrusframework.openapi.validator.util.ParameterGenerator.intParamFormat;
import static org.citrusframework.openapi.validator.util.ParameterGenerator.intParamMultipleOf;
import static org.citrusframework.openapi.validator.util.ValidatorTestUtil.assertFail;
import static org.citrusframework.openapi.validator.util.ValidatorTestUtil.assertPass;

public class IntegerParameterValidationTest {

    private final ParameterValidator classUnderTest = new ParameterValidator(
            new SchemaValidator(new OpenAPI(), new MessageResolver()), new MessageResolver());

    @Test
    public void validate_withNullValue_shouldPass_whenNotRequired() {
        assertPass(classUnderTest.validate((String) null, intParam(false)));
    }

    @Test
    public void validate_withEmptyValue_shouldFail_whenNotRequired() {
        assertFail(classUnderTest.validate("", intParam(false)),
                "validation.request.parameter.missing");
    }

    @Test
    public void validate_withNullValue_shouldFail_whenRequired() {
        assertFail(classUnderTest.validate((String) null, intParam(true)),
                "validation.request.parameter.missing");
    }

    @Test
    public void validate_withEmptyValue_shouldFail_whenRequired() {
        assertFail(classUnderTest.validate("", intParam(true)),
                "validation.request.parameter.missing");
    }

    @Test
    public void validate_withNonNumericValue_shouldFail() {
        assertFail(classUnderTest.validate("123a", intParam()),
                "validation.request.parameter.schema.type");
    }

    @Test
    public void validate_withNonIntegerValue_shouldFail() {
        assertFail(classUnderTest.validate("123.1", intParam()),
                "validation.request.parameter.schema.type");
    }

    @Test
    public void validate_withIntegerValue_shouldPass() {
        assertPass(classUnderTest.validate("123", intParam()));
    }

    @Test
    public void validate_withValueGreaterThanMax_shouldFail_ifMaxSpecified() {
        assertFail(classUnderTest.validate("2", intParam(null, 1.0)),
                "validation.request.parameter.schema.maximum");
    }

    @Test
    public void validate_withValueLessThanMin_shouldFail_ifMinSpecified() {
        assertFail(classUnderTest.validate("0", intParam(1.0, null)),
                "validation.request.parameter.schema.minimum");
    }

    @Test
    public void validate_withValueInRange_shouldPass() {
        assertPass(classUnderTest.validate("2", intParam(1.0, 3.0)));
    }

    @Test
    public void validate_withValueEqualToMax_shouldFail_ifExclusiveMaxSpecified() {
        assertFail(classUnderTest.validate("1", intParam(null, 1.0, null, true)),
                "validation.request.parameter.schema.maximum");
    }

    @Test
    public void validate_withValueEqualToMin_shouldFail_ifExclusiveMinSpecified() {
        assertFail(classUnderTest.validate("1", intParam(1.0, null, true, null)),
                "validation.request.parameter.schema.minimum");
    }

    @Test
    public void validate_withValueNotMultipleOf_shouldFail() {
        assertFail(classUnderTest.validate("17", intParamMultipleOf(5)),
                "validation.request.parameter.schema.multipleOf");
    }

    @Test
    public void validate_withValueMultipleOf_shouldPass() {
        assertPass(classUnderTest.validate("25", intParamMultipleOf(5)));
    }

    @Test
    public void validate_withFormatNull_shouldPass() {
        assertPass(classUnderTest.validate("25", intParamFormat(null)));
    }

    @Test
    public void validate_withFormatUnknown_shouldPass() {
        assertPass(classUnderTest.validate("25", intParamFormat("unknown")));
    }

    @Test
    public void validate_withNonIntegerValueFormatUnknown_shouldFail() {
        assertFail(classUnderTest.validate("123.1", intParamFormat("unknown")),
                "validation.request.parameter.schema.type");
    }

    @Test
    public void validate_withValidEnumeratedValue_shouldPass() {
        assertPass(classUnderTest.validate("3", enumeratedIntParam(1, 2, 3)));
    }

    @Test
    public void validate_withInvalidEnumeratedValue_shouldFail() {
        assertFail(classUnderTest.validate("4", enumeratedIntParam(1, 2, 3)),
                "validation.request.parameter.schema.enum");
    }
}
