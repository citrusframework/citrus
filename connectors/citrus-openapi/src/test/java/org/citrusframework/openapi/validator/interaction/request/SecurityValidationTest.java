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

import org.citrusframework.openapi.validator.OpenApiInteractionValidator;
import org.citrusframework.openapi.validator.model.Request;
import org.citrusframework.openapi.validator.model.SimpleRequest;
import org.junit.jupiter.api.Test;

import static org.citrusframework.openapi.validator.util.ValidatorTestUtil.assertFail;
import static org.citrusframework.openapi.validator.util.ValidatorTestUtil.assertPass;

/**
 * Tests for behavior of security validation
 * <p>
 * See https://swagger.io/docs/specification/authentication/
 */
public class SecurityValidationTest {

    private final OpenApiInteractionValidator validator =
            OpenApiInteractionValidator.createForSpecificationUrl("/org/citrusframework/openapi/validator/oai/v3/api-with-securityschemes.yaml").build();

    @Test
    public void basicAuth_shouldFail_whenMissing() {
        final Request request = SimpleRequest.Builder
                .get("/secured/basic")
                .withContentType("application/json")
                .build();

        assertFail(validator.validateRequest(request), "validation.request.security.missing");
    }

    @Test
    public void basicAuth_shouldFail_whenNotBasicAuth() {
        final Request request = SimpleRequest.Builder
                .get("/secured/basic")
                .withAuthorization("Bearer foo")
                .withContentType("application/json")
                .build();

        assertFail(validator.validateRequest(request), "validation.request.security.invalid");
    }

    @Test
    public void basicAuth_shouldPass_whenBasicAuthProvided() {
        final Request request = SimpleRequest.Builder
                .get("/secured/basic")
                .withAuthorization("Basic foo")
                .withContentType("application/json")
                .build();

        assertPass(validator.validateRequest(request));
    }

    @Test
    public void bearerAuth_shouldFail_whenMissing() {
        final Request request = SimpleRequest.Builder
                .get("/secured/bearer")
                .withContentType("application/json")
                .build();

        assertFail(validator.validateRequest(request), "validation.request.security.missing");
    }

    @Test
    public void bearerAuth_shouldFail_whenNotBasicAuth() {
        final Request request = SimpleRequest.Builder
                .get("/secured/bearer")
                .withContentType("application/json")
                .withAuthorization("Basic foo")
                .build();

        assertFail(validator.validateRequest(request), "validation.request.security.invalid");
    }

    @Test
    public void bearerAuth_shouldPass_whenBearerAuthProvided() {
        final Request request = SimpleRequest.Builder
                .get("/secured/bearer")
                .withAuthorization("Bearer foo")
                .withContentType("application/json")
                .build();

        assertPass(validator.validateRequest(request));
    }

    @Test
    public void apiKeyAuth_shouldFail_whenMissing_inHeader() {
        final Request request = SimpleRequest.Builder
                .get("/secured/apikey/header")
                .withContentType("application/json")
                .build();

        assertFail(validator.validateRequest(request), "validation.request.security.missing");
    }

    @Test
    public void apiKeyAuth_shouldPass_whenApiKeyProvided_inHeader() {
        final Request request = SimpleRequest.Builder
                .get("/secured/apikey/header")
                .withHeader("X-Api-Key", "some-key")
                .withContentType("application/json")
                .build();

        assertPass(validator.validateRequest(request));
    }

    @Test
    public void apiKeyAuth_shouldFail_whenEmptyKey_inHeader() {
        final Request request = SimpleRequest.Builder
                .get("/secured/apikey/header")
                .withHeader("X-Api-Key")
                .withContentType("application/json")
                .build();

        assertFail(validator.validateRequest(request), "validation.request.security.missing");
    }

    @Test
    public void apiKeyAuth_shouldFail_whenMissing_inQuery() {
        final Request request = SimpleRequest.Builder
                .get("/secured/apikey/query")
                .withContentType("application/json")
                .build();

        assertFail(validator.validateRequest(request), "validation.request.security.missing");
    }

    @Test
    public void apiKeyAuth_shouldPass_whenApiKeyProvided_inQuery() {
        final Request request = SimpleRequest.Builder
                .get("/secured/apikey/query")
                .withQueryParam("apiKey", "some-key")
                .withContentType("application/json")
                .build();

        assertPass(validator.validateRequest(request));
    }

    @Test
    public void apiKeyAuth_shouldFail_whenEmptyKey_inQuery() {
        final Request request = SimpleRequest.Builder
                .get("/secured/apikey/query")
                .withQueryParam("apiKey")
                .withContentType("application/json")
                .build();

        assertFail(validator.validateRequest(request), "validation.request.security.missing");
    }

    @Test
    public void apiKeyAuth_shouldPass_whenApiKeyProvided_inCookie() {
        final Request request = SimpleRequest.Builder
                .get("/secured/apikey/cookie")
                .withHeader("Cookie", "SOME_COOKIE=foo; apiKey=some-key")
                .withContentType("application/json")
                .build();

        assertPass(validator.validateRequest(request));
    }

    @Test
    public void apiKeyAuth_shouldFail_whenApiKeyNotProvided_inCookie() {
        final Request request = SimpleRequest.Builder
                .get("/secured/apikey/cookie")
                .withHeader("Cookie", "SOME_COOKIE=foo")
                .withContentType("application/json")
                .build();

        assertFail(validator.validateRequest(request), "validation.request.security.missing");
    }

    @Test
    public void apiKeyAuth_inCookie_shouldFail_whenNoCookie() {
        final Request request = SimpleRequest.Builder
                .get("/secured/apikey/cookie")
                .withHeader("Cookies", "apiKey=foo")
                .withContentType("application/json")
                .build();

        assertFail(validator.validateRequest(request), "validation.request.security.missing");
    }

    @Test
    public void apiKeyAuth_shouldFail_whenEmpty_inCookie() {
        final Request request = SimpleRequest.Builder
                .get("/secured/apikey/cookie")
                .withHeader("Cookie", "SOME_COOKIE=foo; apiKey=")
                .withContentType("application/json")
                .build();

        assertFail(validator.validateRequest(request), "validation.request.security.missing");
    }

    @Test
    public void andCombinedAuth_shouldPass_whenAllProvided() {
        final Request request = SimpleRequest.Builder
                .get("/secured/combined/and")
                .withQueryParam("apiKey", "some-key")
                .withAuthorization("Basic foo")
                .withContentType("application/json")
                .build();

        assertPass(validator.validateRequest(request));
    }

    @Test
    public void andCombinedAuth_shouldFail_whenOneMissing() {
        final Request requestMissingBasicAuth = SimpleRequest.Builder
                .get("/secured/combined/and")
                .withQueryParam("apiKey", "some-key")
                .withContentType("application/json")
                .build();

        final Request requestMissingApiKey = SimpleRequest.Builder
                .get("/secured/combined/and")
                .withAuthorization("Basic foo")
                .withContentType("application/json")
                .build();

        assertFail(validator.validateRequest(requestMissingBasicAuth), "validation.request.security.missing");
        assertFail(validator.validateRequest(requestMissingApiKey), "validation.request.security.missing");
    }

    @Test
    public void andCombinedAuth_shouldFail_whenOneInvalid() {
        final Request requestWithEmptyApiKey = SimpleRequest.Builder
                .get("/secured/combined/and")
                .withQueryParam("apiKey")
                .withAuthorization("Basic foo")
                .withContentType("application/json")
                .build();

        final Request requestWithInvalidBasicAuth = SimpleRequest.Builder
                .get("/secured/combined/and")
                .withQueryParam("apiKey", "foo")
                .withAuthorization("Basics foo")
                .withContentType("application/json")
                .build();

        assertFail(validator.validateRequest(requestWithEmptyApiKey), "validation.request.security.missing");
        assertFail(validator.validateRequest(requestWithInvalidBasicAuth), "validation.request.security.invalid");
    }

    @Test
    public void orCombinedAuth_shouldPass_whenAllProvided() {
        final Request request = SimpleRequest.Builder
                .get("/secured/combined/or")
                .withQueryParam("apiKey", "some-key")
                .withAuthorization("Basic foo")
                .withContentType("application/json")
                .build();

        assertPass(validator.validateRequest(request));
    }

    @Test
    public void orCombinedAuth_shouldFail_whenAllMissing() {
        final Request request = SimpleRequest.Builder
                .get("/secured/combined/or")
                .withContentType("application/json")
                .build();

        assertFail(validator.validateRequest(request), "validation.request.security.missing");
    }

    @Test
    public void orCombinedAuth_shouldFail_whenAllInvalid() {
        final Request request = SimpleRequest.Builder
                .get("/secured/combined/or")
                .withAuthorization("Basics foo")
                .withContentType("application/json")
                .build();

        assertFail(validator.validateRequest(request), "validation.request.security.invalid");
    }

    @Test
    public void orCombinedAuth_shouldPass_whenOnlyOneProvided() {
        final Request requestWithApiKey = SimpleRequest.Builder
                .get("/secured/combined/or")
                .withQueryParam("apiKey", "some-key")
                .withContentType("application/json")
                .build();

        final Request requestWithBasicAuth = SimpleRequest.Builder
                .get("/secured/combined/or")
                .withAuthorization("Basic foo")
                .withContentType("application/json")
                .build();

        assertPass(validator.validateRequest(requestWithApiKey));
        assertPass(validator.validateRequest(requestWithBasicAuth));
    }

    @Test
    public void orCombinedAuth_shouldPass_whenOneInvalid() {
        final Request request = SimpleRequest.Builder
                .get("/secured/combined/or")
                .withQueryParam("apiKey", "some-key")
                .withAuthorization("Basics foo")
                .withContentType("application/json")
                .build();

        assertPass(validator.validateRequest(request));
    }

    @Test
    public void shouldPass_whenUnsupportedSecurityScheme() {
        final Request request = SimpleRequest.Builder
                .get("/secured/unsupported")
                .withContentType("application/json")
                .build();

        assertPass(validator.validateRequest(request));
    }

    @Test
    public void ignoresMissingSecuritySchemes() {
        final OpenApiInteractionValidator validator = OpenApiInteractionValidator
                .createForSpecificationUrl("/org/citrusframework/openapi/validator/oai/v3/api-with-missing-securityschemes.yaml")
                .build();

        final Request request = SimpleRequest.Builder
                .post("/secured")
                .withContentType("application/json")
                .build();

        assertPass(validator.validateRequest(request));
    }
}
