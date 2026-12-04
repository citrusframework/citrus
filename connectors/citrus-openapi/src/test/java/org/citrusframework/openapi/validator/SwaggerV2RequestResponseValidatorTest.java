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
import org.citrusframework.openapi.validator.model.Response;
import org.citrusframework.openapi.validator.model.SimpleRequest;
import org.citrusframework.openapi.validator.model.SimpleResponse;
import org.citrusframework.openapi.validator.report.LevelResolver;
import org.junit.jupiter.api.Test;

import static org.citrusframework.openapi.validator.report.ValidationReport.Level.IGNORE;
import static org.citrusframework.openapi.validator.util.ValidatorTestUtil.assertPass;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * General behavioral tests for the {@link OpenApiInteractionValidator}.
 *
 * @see SwaggerV2RequestValidationTest
 * @see SwaggerV2ResponseValidationTest
 */
public class SwaggerV2RequestResponseValidatorTest {

    private final OpenApiInteractionValidator classUnderTest =
            OpenApiInteractionValidator.createForSpecificationUrl("/org/citrusframework/openapi/validator/oai/v2/api-users.json").build();

    @Test
    public void validate_withNullRequest_throwsNPE() {
        final Request request = null;
        final Response response = SimpleResponse.Builder.ok().build();

        assertThrows(NullPointerException.class, () -> classUnderTest.validate(request, response));
    }

    @Test
    public void validate_withNullResponse_throwsNPE() {
        final Request request = SimpleRequest.Builder.get("/users").build();
        final Response response = null;

        assertThrows(NullPointerException.class, () -> classUnderTest.validate(request, response));
    }

    @Test
    public void validate_withFailures_shouldPass_whenLevelResolverIgnoresFailures() {
        final OpenApiInteractionValidator classUnderTest =
                OpenApiInteractionValidator
                        .createForSpecificationUrl("/org/citrusframework/openapi/validator/oai/v2/api-users.json")
                        .withLevelResolver(LevelResolver
                                .create()
                                .withLoader(null)
                                .withDefaultLevel(IGNORE)
                                .build()
                        ).build();

        final Request request = SimpleRequest.Builder.get("/users/1").build();
        final Response response = SimpleResponse.Builder.ok().build();

        assertPass(classUnderTest.validate(request, response));
    }

    @Test
    public void create_withNeitherPathNorJson_throwsException() {
        assertThrows(Exception.class, () -> OpenApiInteractionValidator.createFor("<>").build());
    }

    @Test
    public void create_withNullAuthHeaderKey_throwsNPE() throws Exception {
        assertThrows(NullPointerException.class, () -> OpenApiInteractionValidator
                .createForSpecificationUrl("/org/citrusframework/openapi/validator/oai/v2/api-users.json")
                .withAuthHeaderData(null, null)
                .build());
    }

    @Test
    public void create_withNullAuthHeaderValue() throws Exception {
        OpenApiInteractionValidator
                .createForSpecificationUrl("/org/citrusframework/openapi/validator/oai/v2/api-users.json")
                .withAuthHeaderData("api-key", null)
                .build();
    }

    @Test
    public void validate_withBasePathOverride() throws Exception {
        final OpenApiInteractionValidator classUnderTest =
                OpenApiInteractionValidator
                        .createForSpecificationUrl("/org/citrusframework/openapi/validator/oai/v2/api-users.json")
                        .withBasePathOverride("/test")
                        .build();

        final Request request = SimpleRequest.Builder
                .get("/test/users/1")
                .withHeader("Authorization", "Basic EncryptedUsernameAndPassword")
                .build();
        final Response response = SimpleResponse.Builder.ok().withBody("{\"id\":1,\"name\":\"Max\",\"email\":\"max@example.com\"}").build();

        assertPass(classUnderTest.validate(request, response));
    }
}
