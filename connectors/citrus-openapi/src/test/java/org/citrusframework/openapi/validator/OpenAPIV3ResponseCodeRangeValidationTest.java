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
import org.citrusframework.openapi.validator.model.SimpleResponse;
import org.junit.jupiter.api.Test;

import static org.citrusframework.openapi.validator.util.ValidatorTestUtil.assertPass;

/**
 * See https://swagger.io/specification/#responses-object
 */
public class OpenAPIV3ResponseCodeRangeValidationTest {

    private final OpenApiInteractionValidator classUnderTest =
            OpenApiInteractionValidator.createForSpecificationUrl("/org/citrusframework/openapi/validator/oai/v3/api-with-response-code-range.yaml").build();

    @Test
    public void response_200_matching2XX_shouldPass() {
        final Response response = SimpleResponse.Builder.ok().withBody("10").build();

        assertPass(classUnderTest.validateResponse("/", Request.Method.GET, response));
    }

    @Test
    public void response_204_matching204_shouldPass() {
        final Response response = SimpleResponse.Builder.noContent().withBody("{}").build();

        assertPass(classUnderTest.validateResponse("/", Request.Method.GET, response));
    }

    @Test
    public void response_401_matching4XX_shouldPass() {
        final Response response = SimpleResponse.Builder.unauthorized().withBody("\"response\"").build();

        assertPass(classUnderTest.validateResponse("/", Request.Method.GET, response));
    }

    @Test
    public void response_499_matching4XX_shouldPass() {
        final Response response = SimpleResponse.Builder.status(499).withBody("\"response\"").build();

        assertPass(classUnderTest.validateResponse("/", Request.Method.GET, response));
    }

    @Test
    public void response_503_matching5XX_shouldPass() {
        final Response response = SimpleResponse.Builder.status(503).withBody("true").build();

        assertPass(classUnderTest.validateResponse("/", Request.Method.GET, response));
    }
}
