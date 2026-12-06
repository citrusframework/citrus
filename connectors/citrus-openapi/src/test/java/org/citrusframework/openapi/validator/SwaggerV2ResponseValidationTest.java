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
 * - replaced the jsr305 annotations javax.annotation.Nonnull and Nullable by jakarta.annotation
 */
package org.citrusframework.openapi.validator;

import org.citrusframework.openapi.validator.interaction.response.CustomResponseValidator;
import org.citrusframework.openapi.validator.model.ApiOperation;
import org.citrusframework.openapi.validator.model.Request;
import org.citrusframework.openapi.validator.model.Response;
import org.citrusframework.openapi.validator.model.SimpleRequest;
import org.citrusframework.openapi.validator.model.SimpleResponse;
import org.citrusframework.openapi.validator.report.ValidationReport;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

import jakarta.annotation.Nonnull;
import java.util.Map;
import java.util.Optional;

import static org.citrusframework.openapi.validator.util.ValidatorTestUtil.assertFail;
import static org.citrusframework.openapi.validator.util.ValidatorTestUtil.assertPass;
import static org.citrusframework.openapi.validator.util.ValidatorTestUtil.loadJsonResponse;

/**
 * Tests for Response validation behavior
 */
public class SwaggerV2ResponseValidationTest {

    private final OpenApiInteractionValidator classUnderTest =
            OpenApiInteractionValidator.createForSpecificationUrl("/org/citrusframework/openapi/validator/oai/v2/api-users.json").build();

    private final Request getUserRequest = SimpleRequest.Builder
            .get("/users/1")
            .withHeader("Authorization", "Basic EncryptedUsernameAndPassword")
            .build();
    private final Request getUsersRequest = SimpleRequest.Builder
            .get("/users")
            .withHeader("Authorization", "Basic EncryptedUsernameAndPassword")
            .build();
    private final Request healthcheckRequest = SimpleRequest.Builder.get("/healthcheck").withQueryParam("type", "shallow").build();

    @Test
    public void validate_withResponseBodyMissingRequiredField_shouldFail() {
        final Response response = SimpleResponse.Builder
                .ok()
                .withContentType("application/json")
                .withBody(loadJsonResponse("user-invalid-missingrequired"))
                .build();

        assertFail(classUnderTest.validate(getUserRequest, response),
                "validation.response.body.schema.required");
        assertFail(classUnderTest.validateResponse("/users/1", Request.Method.GET, response),
                "validation.response.body.schema.required");
    }

    @Test
    public void validate_withResponseBodyWithAdditionalFields_shouldFail() {
        final Response response = SimpleResponse.Builder
                .ok()
                .withContentType("application/json")
                .withBody(loadJsonResponse("user-invalid-additionalproperties"))
                .build();

        assertFail(classUnderTest.validate(getUserRequest, response),
                "validation.response.body.schema.additionalProperties");
        assertFail(classUnderTest.validateResponse("/users/1", Request.Method.GET, response),
                "validation.response.body.schema.additionalProperties");
    }

    @Test
    public void validate_withResponseBodyBadDataFormat_shouldFail() {
        final Response response = SimpleResponse.Builder
                .ok()
                .withContentType("application/json")
                .withBody(loadJsonResponse("user-invalid-baddataformat"))
                .build();

        assertFail(classUnderTest.validate(getUserRequest, response),
                "validation.response.body.schema.type");
        assertFail(classUnderTest.validateResponse("/users/1", Request.Method.GET, response),
                "validation.response.body.schema.type");
    }

    @Test
    public void validate_withResponseUnexpectedBody_shouldFail() {
        final Response response = SimpleResponse.Builder
                .unauthorized()
                .withHeader("Content-Type", "application/json;charset=UTF-8")
                .withBody(loadJsonResponse("users-valid"))
                .build();

        final SimpleRequest getUsersRequest = SimpleRequest.Builder
                .get("/users")
                .withHeader("Authorization", "Basic EncryptedUsernameAndPassword")
                .build();

        assertFail(classUnderTest.validate(getUsersRequest, response),
                "validation.response.body.unexpected");
        assertFail(classUnderTest.validateResponse("/users", Request.Method.GET, response),
                "validation.response.body.unexpected");
    }

    @Test
    public void validate_withResponseMissingRequiredBody_shouldFail() {
        final Response response = SimpleResponse.Builder
                .ok()
                .build();

        assertFail(classUnderTest.validate(getUserRequest, response),
                "validation.response.body.missing");
        assertFail(classUnderTest.validateResponse("/users/1", Request.Method.GET, response),
                "validation.response.body.missing");
    }

    @Test
    public void validate_withResponseContentTypeButMissingRequiredBody_shouldFail() {
        final Response response = SimpleResponse.Builder
                .ok()
                .withContentType("application/json")
                .build();

        assertFail(classUnderTest.validate(getUserRequest, response),
                "validation.response.body.missing");
        assertFail(classUnderTest.validateResponse("/users/1", Request.Method.GET, response),
                "validation.response.body.missing");
    }

    @Test
    public void validate_withRequiredResponseBodyEmpty_shouldFail() {
        final Response response = SimpleResponse.Builder
                .ok()
                .withContentType("application/json")
                .withBody("")
                .build();

        assertFail(classUnderTest.validate(getUserRequest, response),
                "validation.response.body.missing");
        assertFail(classUnderTest.validateResponse("/users/1", Request.Method.GET, response),
                "validation.response.body.missing");
    }

    @Test
    public void validate_withResponseContainingMalformedJson_shouldFail() {
        final Response response = SimpleResponse.Builder
                .ok()
                .withContentType("application/json")
                .withBody(loadJsonResponse("user-invalid-malformedjson"))
                .build();

        assertFail(classUnderTest.validate(getUserRequest, response),
                "validation.response.body.schema.invalidJson");
        assertFail(classUnderTest.validateResponse("/users/1", Request.Method.GET, response),
                "validation.response.body.schema.invalidJson");
    }

    @Test
    public void validate_withResponseNotMatchingSchemaForStatusCode_shouldFail() {
        final Response response = SimpleResponse.Builder
                .notFound()
                .withContentType("application/json")
                .withBody(loadJsonResponse("user-valid"))
                .build();

        assertFail(classUnderTest.validate(getUserRequest, response),
                "validation.response.body.schema.required");
        assertFail(classUnderTest.validateResponse("/users/1", Request.Method.GET, response),
                "validation.response.body.schema.required");
    }

    @Test
    public void validate_withResponseContainingUnknownStatusCode_shouldFail_whenNoDefaultResponseDefined() {
        final Response response = SimpleResponse.Builder.status(666).build();

        assertFail(classUnderTest.validate(getUserRequest, response),
                "validation.response.status.unknown");
        assertFail(classUnderTest.validateResponse("/users/1", Request.Method.GET, response),
                "validation.response.status.unknown");
    }

    @Test
    public void validate_withResponseContainingUnknownStatusCode_shouldPass_whenDefaultResponseDefined() {
        final Response response = SimpleResponse.Builder.status(666).withBody(loadJsonResponse("error-valid")).build();

        assertPass(classUnderTest.validate(getUsersRequest, response));
        assertPass(classUnderTest.validateResponse("/users", Request.Method.GET, response));
    }

    @Test
    public void validate_withResponseContentTypeMatchingProduces_shouldPass() {
        final Response response = SimpleResponse.Builder
                .ok()
                .withBody(loadJsonResponse("users-valid"))
                .withHeader("Content-Type", "application/json;charset=UTF-8")
                .build();

        assertPass(classUnderTest.validate(getUsersRequest, response));
        assertPass(classUnderTest.validateResponse("/users", Request.Method.GET, response));
    }

    @Test
    public void validate_withResponseContentTypeAndEmptyProduces_shouldPass() {
        final Request getUsers2Request = SimpleRequest.Builder
                .get("/users2")
                .withHeader("Authorization", "Basic EncryptedUsernameAndPassword")
                .build();

        final Response response = SimpleResponse.Builder
                .ok()
                .withBody(loadJsonResponse("users-valid"))
                .withHeader("Content-Type", "application/json;charset=UTF-8")
                .build();

        assertPass(classUnderTest.validate(getUsers2Request, response));
        assertPass(classUnderTest.validateResponse("/users2", Request.Method.GET, response));
    }

    @Test
    public void validate_withResponseContentTypeNotMatchingProduces_shouldFail() {
        final Response response = SimpleResponse.Builder
                .ok()
                .withBody(loadJsonResponse("users-valid"))
                .withHeader("Content-Type", "text/html")
                .build();

        assertFail(classUnderTest.validate(getUsersRequest, response),
                "validation.response.contentType.notAllowed");
        assertFail(classUnderTest.validateResponse("/users", Request.Method.GET, response),
                "validation.response.contentType.notAllowed");
    }

    @Test
    public void validate_withInvalidResponseContentType_shouldFail() {
        final Response response = SimpleResponse.Builder
                .ok()
                .withBody(loadJsonResponse("users-valid"))
                .withHeader("Content-Type", "foop")
                .build();

        assertFail(classUnderTest.validate(getUsersRequest, response),
                "validation.response.contentType.invalid");
        assertFail(classUnderTest.validateResponse("/users", Request.Method.GET, response),
                "validation.response.contentType.invalid");
    }

    @Test
    public void validate_withValidResponseHeader_shouldPass() {
        final Response response = SimpleResponse.Builder
                .serverError()
                .withHeader("X-Failure-Code", "123456")
                .build();

        assertPass(classUnderTest.validate(healthcheckRequest, response));
        assertPass(classUnderTest.validateResponse("/healthcheck", Request.Method.GET, response));
    }

    @Test
    public void validate_withInvalidResponseHeader_shouldFail() {
        final Response response = SimpleResponse.Builder
                .serverError()
                .withHeader("X-Failure-Code", "1.0")
                .build();

        assertFail(classUnderTest.validate(healthcheckRequest, response),
                "validation.response.header.schema.type");
        assertFail(classUnderTest.validateResponse("/healthcheck", Request.Method.GET, response),
                "validation.response.header.schema.type");
    }

    @Test
    @Disabled("Swagger 2.0 parser currently does not read the 'required' flag on headers")
    public void validate_withResponseMissingRequiredHeader_shouldFail() {
        final Response response = SimpleResponse.Builder
                .serverError()
                .build();

        assertFail(classUnderTest.validate(healthcheckRequest, response),
                "validation.response.header.missing");
        assertFail(classUnderTest.validateResponse("/healthcheck", Request.Method.GET, response),
                "validation.response.header.missing");
    }

    @Test
    public void validate_withXmlBody_shouldNotApplySchemaValidation() {
        final OpenApiInteractionValidator classUnderTest = OpenApiInteractionValidator
                .createForSpecificationUrl("/org/citrusframework/openapi/validator/oai/v2/api-non-json-body.json")
                .build();

        final Response response = SimpleResponse.Builder
                .ok()
                .withHeader("Content-Type", "text/xml")
                .withBody("<Result><id>100</id><name>Adam Andrews</name><score>86</score></Result>")
                .build();

        assertPass(classUnderTest.validateResponse("/results", Request.Method.GET, response));
    }

    @Test
    public void validate_withCustomValidation_shouldPass() {
        final OpenApiInteractionValidator classUnderTest = OpenApiInteractionValidator
                .createForSpecificationUrl("/org/citrusframework/openapi/validator/oai/v2/api-users.json")
                .withCustomResponseValidation(new TestValidator())
                .build();

        final Response response = SimpleResponse.Builder
                .ok()
                .withHeader("Extension", "true")
                .build();

        assertPass(classUnderTest.validateResponse("/extensions", Request.Method.GET, response));
    }

    @Test
    public void validate_withCustomValidation_shouldFail() {
        final OpenApiInteractionValidator classUnderTest = OpenApiInteractionValidator
                .createForSpecificationUrl("/org/citrusframework/openapi/validator/oai/v2/api-users.json")
                .withCustomResponseValidation(new TestValidator())
                .build();

        final Response response = SimpleResponse.Builder
                .ok()
                .withHeader("Extension", "false")
                .build();

        assertFail(classUnderTest.validateResponse("/extensions", Request.Method.GET, response));
    }

    private class TestValidator implements CustomResponseValidator {
        @Override
        public ValidationReport validate(@Nonnull final Response response, @Nonnull final ApiOperation apiOperation) {
            final Optional<Object> extensionValue = apiOperation.getOperation().getExtensions().entrySet()
                    .stream()
                    .filter(entry -> entry.getKey().equalsIgnoreCase("x-test-extension"))
                    .map(Map.Entry::getValue)
                    .findFirst();
            if (extensionValue.filter(value -> response.getHeaderValues("Extension").contains(value)).isPresent()) {
                return ValidationReport.empty();
            } else {
                return ValidationReport.singleton(ValidationReport.Message.create("test.extension", "Header extension didn't match expected value").build());
            }
        }
    }
}
