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
import org.citrusframework.openapi.validator.model.SimpleResponse;
import org.citrusframework.openapi.validator.report.LevelResolverFactory;
import org.citrusframework.openapi.validator.report.ValidationReport;
import io.swagger.v3.parser.core.models.ParseOptions;
import org.junit.jupiter.api.Test;

import jakarta.annotation.Nonnull;
import java.util.Map;
import java.util.Optional;

import static org.citrusframework.openapi.validator.model.Request.Method.GET;
import static org.citrusframework.openapi.validator.model.Request.Method.PATCH;
import static org.citrusframework.openapi.validator.util.ValidatorTestUtil.assertFail;
import static org.citrusframework.openapi.validator.util.ValidatorTestUtil.assertPass;
import static org.citrusframework.openapi.validator.util.ValidatorTestUtil.loadJsonResponse;
import static org.citrusframework.openapi.validator.util.ValidatorTestUtil.loadXmlResponse;

public class OpenAPIV3ResponseValidationTest {

    private final OpenApiInteractionValidator classUnderTest =
            OpenApiInteractionValidator.createForSpecificationUrl("/org/citrusframework/openapi/validator/oai/v3/api-users.yaml").build();

    @Test
    public void validate_withValidResponse_shouldSucceed() {
        final Response response = SimpleResponse.Builder
                .ok()
                .withContentType("application/json")
                .withBody(loadJsonResponse("users-valid"))
                .build();

        assertPass(classUnderTest.validateResponse("/users", GET, response));
    }

    @Test
    public void validate_withUnexpectedResponseBody_shouldFail() {
        final Response response = SimpleResponse.Builder
                .unauthorized()
                .withContentType("application/json")
                .withBody(loadJsonResponse("users-valid"))
                .build();

        assertFail(classUnderTest.validateResponse("/users", GET, response),
                "validation.response.body.unexpected");
    }

    @Test
    public void validate_withMissingResponseBody_shouldFail() {
        final Response response = SimpleResponse.Builder
                .ok()
                .build();

        assertFail(classUnderTest.validateResponse("/users", GET, response),
                "validation.response.body.missing");
    }

    @Test
    public void validate_withContentTypeButMissingResponseBody_shouldFail() {
        final Response response = SimpleResponse.Builder
                .ok()
                .withContentType("application/json")
                .build();

        assertFail(classUnderTest.validateResponse("/users", GET, response),
                "validation.response.body.missing");
    }

    @Test
    public void validate_withUnsupportedContentType_shouldFail() {
        final Response response = SimpleResponse.Builder
                .ok()
                .withContentType("text/xml")
                .withBody(loadXmlResponse("users-valid"))
                .build();

        assertFail(classUnderTest.validateResponse("/users", GET, response),
                "validation.response.contentType.notAllowed");
    }

    @Test
    public void validate_withSupportedContentType_shouldPass_whenMultipleDefined() {
        final Response response = SimpleResponse.Builder
                .ok()
                .withContentType("text/xml")
                .withBody(loadXmlResponse("user-valid"))
                .build();

        assertPass(classUnderTest.validateResponse("/users/1", GET, response));
    }

    @Test
    public void validate_withResponseBodyMissingRequiredField_shouldFail() {
        final Response response = SimpleResponse.Builder
                .ok()
                .withContentType("application/json")
                .withBody(loadJsonResponse("user-invalid-missingrequired"))
                .build();

        assertFail(classUnderTest.validateResponse("/users/1", GET, response),
                "validation.response.body.schema.required");
    }

    @Test
    public void validate_withResponseBodyWithAdditionalFields_shouldFail() {
        final Response response = SimpleResponse.Builder
                .ok()
                .withContentType("application/json")
                .withBody(loadJsonResponse("user-invalid-additionalproperties"))
                .build();

        assertFail(classUnderTest.validateResponse("/users/1", GET, response),
                "validation.response.body.schema.additionalProperties");
    }

    @Test
    public void validate_withResponseContainingMalformedJson_shouldFail() {
        final Response response = SimpleResponse.Builder
                .ok()
                .withContentType("application/json")
                .withBody(loadJsonResponse("user-invalid-malformedjson"))
                .build();

        assertFail(classUnderTest.validateResponse("/users/1", GET, response),
                "validation.response.body.schema.invalidJson");
    }

    @Test
    public void validate_withCharsetInContentType_shouldPass_whenValid() {
        final OpenApiInteractionValidator classUnderTest =
                OpenApiInteractionValidator.createForSpecificationUrl("/org/citrusframework/openapi/validator/oai/v3/api-with-complex-contenttypes.yaml").build();

        final Response response = SimpleResponse.Builder
                .ok()
                .withContentType("application/json; charset=utf-8")
                .withBody("1")
                .build();

        assertPass(classUnderTest.validateResponse("/response/charset/withoutwhitespace", GET, response));
    }

    @Test
    public void validate_withSubtypeWildcard_shouldPass_whenValid() {
        final OpenApiInteractionValidator classUnderTest =
                OpenApiInteractionValidator.createForSpecificationUrl("/org/citrusframework/openapi/validator/oai/v3/api-with-complex-contenttypes.yaml").build();

        final Response response = SimpleResponse.Builder
                .ok()
                .withContentType("image/gif")
                .withBody("123")
                .build();

        assertPass(classUnderTest.validateResponse("/response/wildcard/subtype", GET, response));
    }

    @Test
    public void validate_withSubtypeWildcard_shouldFail_whenInvalidContentType() {
        final OpenApiInteractionValidator classUnderTest =
                OpenApiInteractionValidator.createForSpecificationUrl("/org/citrusframework/openapi/validator/oai/v3/api-with-complex-contenttypes.yaml").build();

        final Response response = SimpleResponse.Builder
                .ok()
                .withContentType("application/json")
                .withBody("123")
                .build();

        assertFail(classUnderTest.validateResponse("/response/wildcard/subtype", GET, response),
                "validation.response.contentType.notAllowed");
    }

    @Test
    public void validate_withResponseContainingUnknownStatusCode_shouldFail_whenNoDefaultResponseDefined() {
        final Response response = SimpleResponse.Builder.status(666).build();

        assertFail(classUnderTest.validateResponse("/users/1", GET, response),
                "validation.response.status.unknown");
    }

    @Test
    public void validate_withResponseContainingUnknownStatusCode_shouldPass_whenDefaultResponseDefined() {
        final Response response = SimpleResponse.Builder.status(666).withBody(loadJsonResponse("error-valid")).build();

        assertPass(classUnderTest.validateResponse("/users", GET, response));
    }

    @Test
    public void validate_withValidResponseHeader_shouldPass() {
        final Response response = SimpleResponse.Builder
                .serverError()
                .withHeader("X-Failure-Code", "123456")
                .build();

        assertPass(classUnderTest.validateResponse("/healthcheck", GET, response));
    }

    @Test
    public void validate_withInvalidResponseHeader_shouldFail() {
        final Response response = SimpleResponse.Builder
                .serverError()
                .withHeader("X-Failure-Code", "1.0")
                .build();

        assertFail(classUnderTest.validateResponse("/healthcheck", GET, response),
                "validation.response.header.schema.type");
    }

    @Test
    public void validate_withOneOfComposition_shouldPass_whenValid() {
        final OpenApiInteractionValidator classUnderTest = OpenApiInteractionValidator
                .createForSpecificationUrl("/org/citrusframework/openapi/validator/oai/v3/api-complex-composition.yaml")
                .withLevelResolver(LevelResolverFactory.withAdditionalPropertiesIgnored())
                .build();

        final Response response = SimpleResponse.Builder
                .ok()
                .withContentType("application/json")
                .withBody("[{ \"stringField\": \"foo\" }, [{ \"intField\": 1 }, { \"boolField\": true }]]")
                .build();

        assertPass(classUnderTest.validateResponse("/oneOf", PATCH, response));
    }

    @Test
    public void validate_withOneOfComposition_shouldFail_whenInvalid() {
        final OpenApiInteractionValidator classUnderTest = OpenApiInteractionValidator
                .createForSpecificationUrl("/org/citrusframework/openapi/validator/oai/v3/api-complex-composition.yaml")
                .withLevelResolver(LevelResolverFactory.withAdditionalPropertiesIgnored())
                .build();

        final Response response = SimpleResponse.Builder
                .ok()
                .withContentType("application/json")
                .withBody("[{ \"stringField\": \"foo\" }, [{ \"intField\": 1 }, { \"notAField\": true }]]")
                .build();

        assertFail(classUnderTest.validateResponse("/oneOf", PATCH, response),
                "validation.response.body.schema.oneOf");
    }

    @Test
    public void validate_withFormData_shouldPass_whenValid() {
        final OpenApiInteractionValidator classUnderTest = OpenApiInteractionValidator
                .createForSpecificationUrl("/org/citrusframework/openapi/validator/oai/v3/api-formdata.yaml")
                .build();

        final Response response = SimpleResponse.Builder
                .ok()
                .withContentType("application/x-www-form-urlencoded")
                .withBody("name=John%20Smith&email=john%40example.com&age=27")
                .build();

        assertPass(classUnderTest.validateResponse("/formdata", GET, response));
    }

    @Test
    public void validate_withFormData_shouldFail_whenInvalidSchema() {
        final OpenApiInteractionValidator classUnderTest = OpenApiInteractionValidator
                .createForSpecificationUrl("/org/citrusframework/openapi/validator/oai/v3/api-formdata.yaml")
                .build();

        final Response response = SimpleResponse.Builder
                .ok()
                .withContentType("application/x-www-form-urlencoded")
                .withBody("name=John%20Smith&email=john%40example.com&age=-27")
                .build();

        assertFail(classUnderTest.validateResponse("/formdata", GET, response), "validation.response.body.schema.minimum");
    }

    @Test
    public void validate_withCustomValidation_shouldPass() {
        final OpenApiInteractionValidator classUnderTest = OpenApiInteractionValidator
                .createForSpecificationUrl("/org/citrusframework/openapi/validator/oai/v3/api-users.yaml")
                .withCustomResponseValidation(new TestValidator())
                .build();

        final Response response = SimpleResponse.Builder
                .ok()
                .withHeader("Extension", "true")
                .build();

        assertPass(classUnderTest.validateResponse("/extensions", GET, response));
    }

    @Test
    public void validate_withCustomValidation_shouldFail() {
        final OpenApiInteractionValidator classUnderTest = OpenApiInteractionValidator
                .createForSpecificationUrl("/org/citrusframework/openapi/validator/oai/v3/api-users.yaml")
                .withCustomResponseValidation(new TestValidator())
                .build();

        final Response response = SimpleResponse.Builder
                .ok()
                .withHeader("Extension", "false")
                .build();

        assertFail(classUnderTest.validateResponse("/extensions", GET, response));
    }

    @Test
    public void validate_anyOfWithPrimitiveMatch_mustPass() {

        final OpenApiInteractionValidator classUnderTest = OpenApiInteractionValidator
                .createForSpecificationUrl("/org/citrusframework/openapi/validator/oai/v3/api-anyof.yaml")
                .withResolveCombinators(true)
                .build();

        final Response response = SimpleResponse.Builder
                .ok()
                .withContentType("application/json")
                .withBody("{ \"anyOfObjectProperty\": { \"primitive\": 1 } }")
                .build();

        final ValidationReport report = classUnderTest.validateResponse("/anyOfRequest", GET, response);
        assertPass(report);
    }

    @Test
    public void validate_anyOfWithPrimitiveUndefined_mustFail() {

        final OpenApiInteractionValidator classUnderTest = OpenApiInteractionValidator
                .createForSpecificationUrl("/org/citrusframework/openapi/validator/oai/v3/api-anyof.yaml")
                .withResolveCombinators(true)
                .build();

        final Response response = SimpleResponse.Builder
                .ok()
                .withContentType("application/json")
                .withBody("{ \"anyOfObjectProperty\": { \"primative\": false } }")
                .build();

        assertFail(classUnderTest.validateResponse("/anyOfRequest", GET, response));
    }

    @Test
    public void validate_anyOfWithObjectMatch_mustPass() {

        final OpenApiInteractionValidator classUnderTest = OpenApiInteractionValidator
                .createForSpecificationUrl("/org/citrusframework/openapi/validator/oai/v3/api-anyof.yaml")
                .withResolveCombinators(true)
                .build();

        final Response response = SimpleResponse.Builder
                .ok()
                .withContentType("application/json")
                .withBody("{ \"anyOfObjectProperty\": { \"objectModel\": { \"name\": \"Jack Sparrow\", \"email\" : \"capjacksparrow@pearl.com\" } } }")
                .build();

        assertPass(classUnderTest.validateResponse("/anyOfRequest", GET, response));
    }

    @Test
    public void validate_anyOfWithObjectUndefined_mustFail() {

        final OpenApiInteractionValidator classUnderTest = OpenApiInteractionValidator
                .createForSpecificationUrl("/org/citrusframework/openapi/validator/oai/v3/api-anyof.yaml")
                .withResolveCombinators(true)
                .build();

        final Response response = SimpleResponse.Builder
                .ok()
                .withContentType("application/json")
                .withBody("{ \"anyOfObjectProperty\": { \"objectModel\": { \"person\": \"Jack Sparrow\", \"contact\" : \"capjacksparrow@pearl.com\" } } }")
                .build();

        assertFail(classUnderTest.validateResponse("/anyOfRequest", GET, response));
    }

    @Test
    public void validate_anyOfWithArrayMatch_mustPass() {

        final OpenApiInteractionValidator classUnderTest = OpenApiInteractionValidator
                .createForSpecificationUrl("/org/citrusframework/openapi/validator/oai/v3/api-anyof.yaml")
                .withResolveCombinators(true)
                .build();

        final Response response = SimpleResponse.Builder
                .ok()
                .withContentType("application/json")
                .withBody("{ \"anyOfArrayProperty\": [ { \"name\": \"Jack Sparrow\", \"email\" : \"capjacksparrow@pearl.com\" },"
                        + " \"BALL\", 1, { \"foo\" : \"fooval\", \"bar\" : 2 } ] }")
                .build();

        assertPass(classUnderTest.validateResponse("/anyOfRequest", GET, response));
    }

    @Test
    public void validate_anyOfWithArrayUndefined_mustFail() {

        final OpenApiInteractionValidator classUnderTest = OpenApiInteractionValidator
                .createForSpecificationUrl("/org/citrusframework/openapi/validator/oai/v3/api-anyof.yaml")
                .withResolveCombinators(true)
                .build();

        final Response response = SimpleResponse.Builder
                .ok()
                .withContentType("application/json")
                .withBody("{ \"anyOfArrayProperty\": [ { \"name\": \"Jack Sparrow\", \"email\" : \"capjacksparrow@pearl.com\" },"
                        + " \"BALL\", 1, { \"foo\" : \"fooval\", \"bar\" : 2 }, true ] }")
                .build();

        assertFail(classUnderTest.validateResponse("/anyOfRequest", GET, response));
    }

    @Test
    public void validate_oneOfWithPrimitiveMatch_mustPass() {

        final OpenApiInteractionValidator classUnderTest = OpenApiInteractionValidator
                .createForSpecificationUrl("/org/citrusframework/openapi/validator/oai/v3/api-oneof.yaml")
                .withResolveCombinators(true)
                .build();

        final Response response = SimpleResponse.Builder
                .ok()
                .withContentType("application/json")
                .withBody("{ \"oneOfObjectProperty\": { \"primitive\": 1 } }")
                .build();

        final ValidationReport report = classUnderTest.validateResponse("/oneOfRequest", GET, response);
        assertPass(report);
    }

    @Test
    public void validate_oneOfWithPrimitiveUndefined_mustFail() {

        final OpenApiInteractionValidator classUnderTest = OpenApiInteractionValidator
                .createForSpecificationUrl("/org/citrusframework/openapi/validator/oai/v3/api-oneof.yaml")
                .withResolveCombinators(true)
                .build();

        final Response response = SimpleResponse.Builder
                .ok()
                .withContentType("application/json")
                .withBody("{ \"oneOfObjectProperty\": { \"primative\": false } }")
                .build();

        assertFail(classUnderTest.validateResponse("/oneOfRequest", GET, response));
    }

    @Test
    public void validate_oneOfWithObjectMatch_mustPass() {

        final OpenApiInteractionValidator classUnderTest = OpenApiInteractionValidator
                .createForSpecificationUrl("/org/citrusframework/openapi/validator/oai/v3/api-oneof.yaml")
                .withResolveCombinators(true)
                .build();

        final Response response = SimpleResponse.Builder
                .ok()
                .withContentType("application/json")
                .withBody("{ \"oneOfObjectProperty\": { \"objectModel\": { \"name\": \"Jack Sparrow\", \"email\" : \"capjacksparrow@pearl.com\" } } }")
                .build();

        assertPass(classUnderTest.validateResponse("/oneOfRequest", GET, response));
    }

    @Test
    public void validate_oneOfWithObjectUndefined_mustFail() {

        final OpenApiInteractionValidator classUnderTest = OpenApiInteractionValidator
                .createForSpecificationUrl("/org/citrusframework/openapi/validator/oai/v3/api-oneof.yaml")
                .withResolveCombinators(true)
                .build();

        final Response response = SimpleResponse.Builder
                .ok()
                .withContentType("application/json")
                .withBody("{ \"oneOfObjectProperty\": { \"objectModel\": { \"person\": \"Jack Sparrow\", \"contact\" : \"capjacksparrow@pearl.com\" } } }")
                .build();

        assertFail(classUnderTest.validateResponse("/oneOfRequest", GET, response));
    }

    @Test
    public void validate_oneOfWithArrayMatch_mustPass() {

        final OpenApiInteractionValidator classUnderTest = OpenApiInteractionValidator
                .createForSpecificationUrl("/org/citrusframework/openapi/validator/oai/v3/api-oneof.yaml")
                .withResolveCombinators(true)
                .build();

        final Response response = SimpleResponse.Builder
                .ok()
                .withContentType("application/json")
                .withBody("{ \"oneOfArrayProperty\": [ { \"name\": \"Jack Sparrow\", \"email\" : \"capjacksparrow@pearl.com\" },"
                        + " \"BALL\", 1, { \"foo\" : \"fooval\", \"bar\" : 2 } ] }")
                .build();

        assertPass(classUnderTest.validateResponse("/oneOfRequest", GET, response));
    }

    @Test
    public void validate_oneOfWithArrayUndefined_mustFail() {

        final OpenApiInteractionValidator classUnderTest = OpenApiInteractionValidator
                .createForSpecificationUrl("/org/citrusframework/openapi/validator/oai/v3/api-oneof.yaml")
                .withResolveCombinators(true)
                .build();

        final Response response = SimpleResponse.Builder
                .ok()
                .withContentType("application/json")
                .withBody("{ \"oneOfArrayProperty\": [ { \"name\": \"Jack Sparrow\", \"email\" : \"capjacksparrow@pearl.com\" },"
                        + " \"BALL\", 1, { \"foo\" : \"fooval\", \"bar\" : 2 }, true ] }")
                .build();

        assertFail(classUnderTest.validateResponse("/oneOfRequest", GET, response));
    }

    @Test
    public void validate_deeplyNestedOneOf_mustPass() {

        final ParseOptions parseOptions = new ParseOptions();
        parseOptions.setResolveCombinators(true);
        parseOptions.setResolve(true);
        parseOptions.setResolveFully(true);

        final OpenApiInteractionValidator classUnderTest = OpenApiInteractionValidator
                .createForSpecificationUrl("/org/citrusframework/openapi/validator/oai/v3/api-oneof-complex.yaml")
                .withParseOptions(parseOptions)
                .build();

        final Response response = SimpleResponse.Builder
                .ok()
                .withContentType("application/json")
                .withBody("{ \"mods\" : { \"details\" : { \"container\" : [ { \"lineItems\" : [ { \"summary\" : [ { \"special\" : { \"form\" : { \"entryForm\" :"
                        + " { \"group\" : [ { \"key\" : \"number\", \"value\" : 1, \"valueType\" : \"NUMBER_UNSIGNED\" } ] }, \"selectionForm\" : { \"group\" : "
                        + "[ { \"key\" : \"sel\", \"value\" : \"1\", \"valueType\" : \"STRING\" } ] } } } } ], \"id\" : \"10\" } ], \"disabled\" : false } ] } }}")
                .build();

        final ValidationReport report = classUnderTest.validateResponse("/complex", Request.Method.POST, response);
        assertPass(report);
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
