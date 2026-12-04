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
import org.junit.jupiter.api.Test;

import static org.citrusframework.openapi.validator.util.ValidatorTestUtil.assertFail;
import static org.citrusframework.openapi.validator.util.ValidatorTestUtil.assertPass;

public class OpenAPIV3RequestCookieParamValidationTest {

    private final OpenApiInteractionValidator classUnderTest =
            OpenApiInteractionValidator.createForSpecificationUrl("/org/citrusframework/openapi/validator/oai/v3/api-with-cookie-param.yaml").build();

    @Test
    public void validate_withSingleValidCookieParams_shouldPass() {
        final Request request = SimpleRequest.Builder
                .get("/users")
                .withHeader("Cookie", "maxCount=10")
                .withAuthorization("Basic EncryptedUsernameAndPassword")
                .build();

        assertPass(classUnderTest.validateRequest(request));
    }

    @Test
    public void validate_withMultipleValidCookieParams_shouldPass() {
        final Request request = SimpleRequest.Builder
                .get("/users")
                .withHeader("Cookie", "maxCount=10; sorting=name,email; authorization=EncryptedUsernameAndPassword")
                .withAuthorization("Basic EncryptedUsernameAndPassword")
                .build();

        assertPass(classUnderTest.validateRequest(request));
    }

    @Test
    public void validate_withOneInvalidCookieParamsAmongMultiple_shouldFail() {
        final Request request = SimpleRequest.Builder
                .get("/users")
                .withHeader("Cookie", "maxCount=10; sorting=name; authorization=EncryptedUsernameAndPassword")
                .withAuthorization("Basic EncryptedUsernameAndPassword")
                .build();

        assertFail(classUnderTest.validateRequest(request), "validation.request.parameter.schema.enum");
    }

    @Test
    public void validate_withInvalidCookieParams_shouldFail() {
        final Request request = SimpleRequest.Builder
                .get("/users")
                .withHeader("Cookie", "maxCount=aaa")
                .withAuthorization("Basic EncryptedUsernameAndPassword")
                .build();

        assertFail(classUnderTest.validateRequest(request), "validation.request.parameter.schema.type");
    }

    @Test
    public void validate_missCookieParams_shouldFail() {
        final Request request = SimpleRequest.Builder
                .get("/users")
                .withAuthorization("Basic EncryptedUsernameAndPassword")
                .build();

        assertFail(classUnderTest.validateRequest(request), "validation.request.parameter.cookie.missing");
    }

    @Test
    public void validate_withArrayCookieParam_shouldPass_whenValid() {
        final Request request = SimpleRequest.Builder
                .get("/users")
                .withAuthorization("Basic EncryptedUsernameAndPassword")
                .withHeader("Cookie", "maxCount=10; filter=1; filter=2; filter=3")
                .build();

        assertPass(classUnderTest.validateRequest(request));
    }

    @Test
    public void validate_withArrayCookieParam_shouldFail_whenInvalidAccordingToDefinedStyle() {
        final Request request = SimpleRequest.Builder
                .get("/users")
                .withAuthorization("Basic EncryptedUsernameAndPassword")
                .withHeader("Cookie", "maxCount=10; filter=1,2,3")
                .build();

        assertFail(classUnderTest.validateRequest(request), "validation.request.parameter.schema.type");
    }

    @Test
    public void validate_withArrayCookieParam_shouldFail_whenInvalidFormat() {
        final Request request = SimpleRequest.Builder
                .get("/users")
                .withAuthorization("Basic EncryptedUsernameAndPassword")
                .withHeader("Cookie", "maxCount=10; filter=1; filter=bob; filter=3")
                .build();

        assertFail(classUnderTest.validateRequest(request), "validation.request.parameter.schema.type");
    }
}
