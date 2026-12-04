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

import static org.citrusframework.openapi.validator.model.Request.Method.GET;
import static org.citrusframework.openapi.validator.util.ValidatorTestUtil.assertPass;
import static org.citrusframework.openapi.validator.util.ValidatorTestUtil.loadJsonResponse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.citrusframework.openapi.validator.interaction.response.ResponseValidator;
import org.citrusframework.openapi.validator.model.Response;
import org.citrusframework.openapi.validator.model.SimpleResponse;
import org.citrusframework.openapi.validator.schema.SchemaValidator;
import org.citrusframework.openapi.validator.schema.ValidationConfiguration;
import java.lang.reflect.Field;
import org.junit.jupiter.api.Test;

public class OpenAPIV3ValidationWithConfigurationTest {

    @Test
    public void validateWithoutConfiguration() throws NoSuchFieldException, IllegalAccessException {
        final OpenApiInteractionValidator classUnderTest =
            OpenApiInteractionValidator.createForSpecificationUrl("/org/citrusframework/openapi/validator/oai/v3/api-users.yaml").build();
        final Response response = SimpleResponse.Builder
            .ok()
            .withContentType("application/json")
            .withBody(loadJsonResponse("users-valid"))
            .build();

        assertPass(classUnderTest.validateResponse("/users", GET, response));
        final Field responseValidatorField = OpenApiInteractionValidator.class.getDeclaredField("responseValidator");
        final Field schemaValidatorField = ResponseValidator.class.getDeclaredField("schemaValidator");
        final Field validationConfigurationField = SchemaValidator.class.getDeclaredField("validationConfiguration");
        responseValidatorField.setAccessible(true);
        schemaValidatorField.setAccessible(true);
        validationConfigurationField.setAccessible(true);

        final ResponseValidator responseValidator = (ResponseValidator) responseValidatorField.get(classUnderTest);
        final SchemaValidator schemaValidator = (SchemaValidator) schemaValidatorField.get(responseValidator);

        final ValidationConfiguration validationConfiguration = (ValidationConfiguration) validationConfigurationField.get(schemaValidator);

        assertNotNull(validationConfiguration);
        assertEquals(validationConfiguration.getMaxCacheSize(), 100);
    }

    @Test
    public void validateWithConfiguration() throws NoSuchFieldException, IllegalAccessException {
        final ValidationConfiguration validationConfiguration = new ValidationConfiguration();
        validationConfiguration.setMaxCacheSize(2);
        final OpenApiInteractionValidator classUnderTest =
            OpenApiInteractionValidator.createForSpecificationUrl("/org/citrusframework/openapi/validator/oai/v3/api-users.yaml").withSchemaValidationConfiguration(validationConfiguration).build();
        final Response response = SimpleResponse.Builder
            .ok()
            .withContentType("application/json")
            .withBody(loadJsonResponse("users-valid"))
            .build();

        assertPass(classUnderTest.validateResponse("/users", GET, response));

        final Field responseValidatorField = OpenApiInteractionValidator.class.getDeclaredField("responseValidator");
        final Field schemaValidatorField = ResponseValidator.class.getDeclaredField("schemaValidator");
        final Field validationConfigurationField = SchemaValidator.class.getDeclaredField("validationConfiguration");
        responseValidatorField.setAccessible(true);
        schemaValidatorField.setAccessible(true);
        validationConfigurationField.setAccessible(true);

        final ResponseValidator responseValidator = (ResponseValidator) responseValidatorField.get(classUnderTest);
        final SchemaValidator schemaValidator = (SchemaValidator) schemaValidatorField.get(responseValidator);

        final ValidationConfiguration configurationValue = (ValidationConfiguration) validationConfigurationField.get(schemaValidator);

        assertNotNull(validationConfiguration);
        assertEquals(configurationValue.getMaxCacheSize(), 2);
    }

}
