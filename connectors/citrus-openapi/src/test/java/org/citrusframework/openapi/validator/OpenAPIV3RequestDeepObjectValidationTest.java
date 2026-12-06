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

import static org.citrusframework.openapi.validator.util.ValidatorTestUtil.assertFail;
import static org.citrusframework.openapi.validator.util.ValidatorTestUtil.assertPass;

import org.citrusframework.openapi.validator.model.Request;
import org.citrusframework.openapi.validator.model.SimpleRequest;
import org.citrusframework.openapi.validator.report.LevelResolver;

import org.junit.jupiter.api.Test;

public class OpenAPIV3RequestDeepObjectValidationTest {

    // Use an empty resolver - so we can ensure that any issue is raised 
    // correctly as an error and we don't miss anything.
    private LevelResolver allErrorsResolver = LevelResolver.create()
        .build();

    @Test
    public void validate_withDeepObjectParameters_shouldPass() {

        final OpenApiInteractionValidator classUnderTest =
            OpenApiInteractionValidator
                .createFor("/org/citrusframework/openapi/validator/oai/v3/api-with-deepobject-param.yaml")
                .withLevelResolver(allErrorsResolver)
                .build();

        final Request request = SimpleRequest.Builder
            .get("/users")
            .withQueryParam("filter[name_eq]", "Alex")
            .build();

        assertPass(classUnderTest.validateRequest(request));
    }

    @Test
    public void validate_withMissingRequiredValueDeepObjectParameter_shouldFail() {

        final OpenApiInteractionValidator classUnderTest =
            OpenApiInteractionValidator
                .createFor("/org/citrusframework/openapi/validator/oai/v3/api-with-deepobject-param.yaml")
                .withLevelResolver(allErrorsResolver)
                .build();

        final Request request = SimpleRequest.Builder
            .get("/users")
            .withQueryParam("filter[email_eq]", "alex.stevens@gmail.com")
            .build();

        assertFail(classUnderTest.validateRequest(request), "validation.request.parameter.schema.required");
    }

    @Test
    public void validate_withDeepObjectParameterNotRequired_shouldPass() {

        final OpenApiInteractionValidator classUnderTest =
            OpenApiInteractionValidator
                .createFor("/org/citrusframework/openapi/validator/oai/v3/api-with-deepobject-param.yaml")
                .withLevelResolver(allErrorsResolver)
                .build();

        final Request request = SimpleRequest.Builder
            .get("/users")
            .build();

        assertPass(classUnderTest.validateRequest(request));
    }
    
    @Test
    public void validate_withAdditionalDeepObjectParameter_shouldFail() {

        final OpenApiInteractionValidator classUnderTest =
            OpenApiInteractionValidator
                .createFor("/org/citrusframework/openapi/validator/oai/v3/api-with-deepobject-param.yaml")
                .withLevelResolver(allErrorsResolver)
                .build();

        final Request request = SimpleRequest.Builder
            .get("/users")
            .withQueryParam("filter[name_eq]", "Alex")
            .withQueryParam("filter[notavalid]", "value")
            .build();

        assertFail(classUnderTest.validateRequest(request), "validation.request.parameter.schema.additionalProperties");
    }

    @Test
    public void validate_withUnexpectedEnumDeepObjectParameter_shouldFail() {

        final OpenApiInteractionValidator classUnderTest =
            OpenApiInteractionValidator
                .createFor("/org/citrusframework/openapi/validator/oai/v3/api-with-deepobject-param.yaml")
                .withLevelResolver(allErrorsResolver)
                .build();

        final Request request = SimpleRequest.Builder
            .get("/users")
            .withQueryParam("filter[name_eq]", "Alex")
            .withQueryParam("filter[status_eq]", "notvalid")
            .build();

        assertFail(classUnderTest.validateRequest(request), "validation.request.parameter.schema.enum");
    }

}