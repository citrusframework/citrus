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
import org.junit.jupiter.api.Test;

import static org.citrusframework.openapi.validator.util.ValidatorTestUtil.assertFail;
import static org.citrusframework.openapi.validator.util.ValidatorTestUtil.assertPass;

public class OpenApiV31MultiTypeSchemaValidationTest {

    private final OpenApiInteractionValidator validator =
        OpenApiInteractionValidator.createForSpecificationUrl("/org/citrusframework/openapi/validator/oai/v3/api-multitype.yaml").build();

    @Test
    public void validate_withIntegerId_shouldPass() {
        final Request request = SimpleRequest.Builder
            .post("/users")
            .withContentType("application/json")
            .withBody("{\"id\": 123, \"name\": \"Test User\"}")
            .build();

        final ValidationReport report = validator.validateRequest(request);
        assertPass(report);
    }

    @Test
    public void validate_withStringId_shouldPass() {
        final Request request = SimpleRequest.Builder
            .post("/users")
            .withContentType("application/json")
            .withBody("{\"id\": \"a-string-id\", \"name\": \"Test User\"}")
            .build();

        final ValidationReport report = validator.validateRequest(request);
        assertPass(report);
    }

    @Test
    public void validate_withBooleanId_shouldFail() {
        final Request request = SimpleRequest.Builder
            .post("/users")
            .withContentType("application/json")
            .withBody("{\"id\": true, \"name\": \"Test User\"}")
            .build();

        final ValidationReport report = validator.validateRequest(request);
        assertFail(report);
    }
}
