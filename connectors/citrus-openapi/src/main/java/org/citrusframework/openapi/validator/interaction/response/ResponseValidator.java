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
package org.citrusframework.openapi.validator.interaction.response;

import org.citrusframework.openapi.validator.model.ApiOperation;
import org.citrusframework.openapi.validator.model.Body;
import org.citrusframework.openapi.validator.model.Response;
import org.citrusframework.openapi.validator.report.MessageResolver;
import org.citrusframework.openapi.validator.report.ValidationReport;
import org.citrusframework.openapi.validator.report.ValidationReport.MessageContext;
import org.citrusframework.openapi.validator.schema.SchemaValidator;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.headers.Header;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import org.slf4j.Logger;

import jakarta.annotation.Nonnull;
import jakarta.annotation.Nullable;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.citrusframework.openapi.validator.report.ValidationReport.MessageContext.Location.RESPONSE;
import static org.citrusframework.openapi.validator.report.ValidationReport.empty;
import static org.citrusframework.openapi.validator.util.ContentTypeUtils.containsGlobalAccept;
import static org.citrusframework.openapi.validator.util.ContentTypeUtils.findMostSpecificMatch;
import static org.citrusframework.openapi.validator.util.ContentTypeUtils.isFormDataContentType;
import static org.citrusframework.openapi.validator.util.ContentTypeUtils.isJsonContentType;
import static org.citrusframework.openapi.validator.util.ContentTypeUtils.matchesAny;
import static org.citrusframework.openapi.validator.util.HttpParsingUtils.parseUrlEncodedFormDataBodyAsJsonNode;
import static java.lang.Boolean.TRUE;
import static java.util.Collections.emptyList;
import static java.util.Objects.requireNonNull;
import static org.apache.commons.lang3.ObjectUtils.defaultIfNull;
import static org.slf4j.LoggerFactory.getLogger;

/**
 * Validate a response against an API operation
 */
public class ResponseValidator {

    private static final Logger log = getLogger(ResponseValidator.class);

    private final SchemaValidator schemaValidator;
    private final MessageResolver messages;
    private final OpenAPI api;
    private final List<CustomResponseValidator> customResponseValidators;

    /**
     * Construct a new response validator with the given schema validator.
     *
     * @param schemaValidator The schema validator to use when validating response bodies
     * @param messages The message resolver to use
     * @param api The OpenAPI spec to validate against
     * @param customResponseValidators The list of custom validators to run
     */
    public ResponseValidator(final SchemaValidator schemaValidator,
                             final MessageResolver messages,
                             final OpenAPI api,
                             final List<CustomResponseValidator> customResponseValidators) {
        this.schemaValidator = requireNonNull(schemaValidator, "A schema validator is required");
        this.messages = requireNonNull(messages, "A message resolver is required");
        this.api = requireNonNull(api, "An OAI definition is required");
        this.customResponseValidators = customResponseValidators;
    }

    /**
     * Validate the given response against the API operation.
     *
     * @param response The response to validate
     * @param apiOperation The API operation to validate the response against
     *
     * @return A validation report containing validation errors
     */
    @Nonnull
    public ValidationReport validateResponse(final Response response, final ApiOperation apiOperation) {
        requireNonNull(response, "A response is required");
        requireNonNull(apiOperation, "An API operation is required");

        final ApiResponse apiResponse = getApiResponse(response, apiOperation);

        final MessageContext.Builder contextBuilder = MessageContext.create()
                .in(RESPONSE)
                .withApiOperation(apiOperation);

        if (apiResponse == null) {
            return ValidationReport.singleton(
                    messages.get("validation.response.status.unknown",
                            response.getStatus(), apiOperation.getApiPath().original())
            ).withAdditionalContext(contextBuilder.build());
        }

        return validateResponseBody(response, apiResponse, apiOperation)
                .merge(validateContentType(response, apiOperation))
                .merge(validateHeaders(response, apiResponse, apiOperation))
                .merge(validateCustom(response, apiOperation))
                .withAdditionalContext(
                        contextBuilder
                                .withResponseStatus(response.getStatus())
                                .withApiResponseDefinition(apiResponse)
                                .build()
                );
    }

    @Nullable
    private ApiResponse getApiResponse(final Response response,
                                       final ApiOperation apiOperation) {
        final ApiResponses responses = apiOperation.getOperation().getResponses();
        final ApiResponse apiResponse = responses.get(Integer.toString(response.getStatus()));
        if (apiResponse != null) {
            return apiResponse;
        }
        final ApiResponse apiRangeResponse = responses.get(Integer.toString(response.getStatus() / 100) + "XX");
        if (apiRangeResponse != null) {
            return apiRangeResponse;
        }

        return responses.get("default"); // try the default response
    }

    @Nonnull
    private ValidationReport validateResponseBody(final Response response,
                                                  final ApiResponse apiResponse,
                                                  final ApiOperation apiOperation) {
        final Optional<Body> responseBody = response.getResponseBody();
        final boolean hasBody = responseBody.map(Body::hasBody).orElse(false);
        // Content field is null in OpenAPI v3 and initialized but empty in Swagger v2 when no response body is defined
        final boolean noBodyDefinedInSpecification = apiResponse.getContent() == null || apiResponse.getContent().isEmpty();

        if (noBodyDefinedInSpecification && hasBody) {
            // A response body exists, but no response body is defined in the spec
            return ValidationReport.singleton(messages.get("validation.response.body.unexpected"));
        }

        if (noBodyDefinedInSpecification) {
            // No response body is defined in the spec and none was provided -> Nothing to do
            return ValidationReport.empty();
        }

        if (!hasBody) {
            // No response body exists, but a response body was defined in the spec
            return ValidationReport.singleton(
                    messages.get("validation.response.body.missing",
                            apiOperation.getMethod(), apiOperation.getApiPath().original()));
        }

        final Optional<String> mostSpecificMatch = findMostSpecificMatch(response, apiResponse.getContent().keySet());

        if (!mostSpecificMatch.isPresent()) {
            // Validation of invalid content type is handled in content type validation
            return ValidationReport.empty();
        }

        final MediaType apiMediaType = apiResponse.getContent().get(mostSpecificMatch.get());
        if (apiMediaType.getSchema() == null) {
            return ValidationReport.empty();
        }

        if (isJsonContentType(response)) {
            return schemaValidator
                    .validate(() -> responseBody.get().toJsonNode(),
                            apiMediaType.getSchema(), "response.body");
        }

        if (isFormDataContentType(response)) {
            return schemaValidator
                    .validate(() -> parseUrlEncodedFormDataBodyAsJsonNode(responseBody.get().toString(StandardCharsets.UTF_8)),
                            apiMediaType.getSchema(), "response.body");
        }

        if (response.getContentType().isPresent()) {
            log.info("Validation of '{}' not supported. Response body not validated.", response.getContentType().get());
        }

        return empty();
    }

    @Nonnull
    private ValidationReport validateContentType(final Response response,
                                                 final ApiOperation apiOperation) {

        final Optional<String> responseContentTypeHeader = response.getContentType();
        if (!responseContentTypeHeader.isPresent()) {
            return ValidationReport.empty();
        }

        final org.citrusframework.openapi.validator.util.MediaType responseMediaType;
        try {
            responseMediaType = org.citrusframework.openapi.validator.util.MediaType.parse(responseContentTypeHeader.get());
        } catch (final IllegalArgumentException e) {
            return ValidationReport.singleton(messages.get(
                    "validation.response.contentType.invalid", responseContentTypeHeader.get())
            );
        }

        final Collection<String> apiMediaTypes = getApiMediaTypesForResponse(response, apiOperation);
        if (apiMediaTypes.isEmpty() || containsGlobalAccept(apiMediaTypes)) {
            return empty();
        }

        if (!matchesAny(responseMediaType, apiMediaTypes)) {
            return ValidationReport.singleton(
                    messages.get("validation.response.contentType.notAllowed", responseContentTypeHeader.get(), apiMediaTypes)
            );
        }

        return ValidationReport.empty();
    }

    @Nonnull
    private Collection<String> getApiMediaTypesForResponse(final Response response,
                                                           final ApiOperation apiOperation) {
        final ApiResponse apiResponse = getApiResponse(response, apiOperation);
        if (apiResponse == null) {
            return emptyList();
        }
        return defaultIfNull(apiResponse.getContent(), new Content()).keySet();
    }

    @Nonnull
    private ValidationReport validateHeaders(final Response response,
                                             final ApiResponse apiResponse,
                                             final ApiOperation apiOperation) {

        final Map<String, Header> apiHeaders = apiResponse.getHeaders();
        if (apiHeaders == null || apiHeaders.isEmpty()) {
            return ValidationReport.empty();
        }

        return apiHeaders.entrySet()
                .stream()
                .map(h -> validateHeader(apiOperation, h.getKey(), h.getValue(), response.getHeaderValues(h.getKey())))
                .reduce(ValidationReport.empty(), ValidationReport::merge);

    }

    @Nonnull
    private ValidationReport validateHeader(final ApiOperation apiOperation,
                                            final String headerName,
                                            final Header apiHeader,
                                            final Collection<String> propertyValues) {

        if (propertyValues.isEmpty() && TRUE.equals(apiHeader.getRequired())) {
            return ValidationReport.singleton(
                    messages.get("validation.response.header.missing", headerName, apiOperation.getApiPath().original())
            );
        }

        return propertyValues
                .stream()
                .map(v -> schemaValidator.validate(v, apiHeader.getSchema(), "response.header"))
                .reduce(ValidationReport.empty(), ValidationReport::merge);
    }

    @Nonnull
    private ValidationReport validateCustom(final Response response,
                                            final ApiOperation apiOperation) {
        return customResponseValidators
                .stream()
                .map(customResponseValidator -> customResponseValidator.validate(response, apiOperation))
                .reduce(ValidationReport.empty(), ValidationReport::merge);
    }
}
