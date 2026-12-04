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
package org.citrusframework.openapi.validator.interaction.request;

import org.citrusframework.openapi.validator.model.Body;
import org.citrusframework.openapi.validator.model.Request;
import org.citrusframework.openapi.validator.report.MessageResolver;
import org.citrusframework.openapi.validator.report.ValidationReport;
import org.citrusframework.openapi.validator.schema.SchemaValidator;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.parameters.RequestBody;
import org.apache.commons.lang3.tuple.Pair;
import org.slf4j.Logger;

import jakarta.annotation.Nonnull;
import jakarta.annotation.Nullable;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

import static org.citrusframework.openapi.validator.report.ValidationReport.empty;
import static org.citrusframework.openapi.validator.util.ContentTypeUtils.findMostSpecificMatch;
import static org.citrusframework.openapi.validator.util.ContentTypeUtils.isFormDataContentType;
import static org.citrusframework.openapi.validator.util.ContentTypeUtils.isJsonContentType;
import static org.citrusframework.openapi.validator.util.HttpParsingUtils.parseUrlEncodedFormDataBodyAsJsonNode;
import static java.lang.Boolean.TRUE;
import static java.util.Objects.requireNonNull;
import static org.slf4j.LoggerFactory.getLogger;

/**
 * Validation for a request body.
 * <p>
 * The schema to validate is selected based on the content-type header of the incoming request.
 */
class RequestBodyValidator {

    private static final Logger log = getLogger(RequestBodyValidator.class);

    private final MessageResolver messages;

    private final SchemaValidator schemaValidator;

    RequestBodyValidator(@Nullable final MessageResolver messages, final SchemaValidator schemaValidator) {
        this.schemaValidator = requireNonNull(schemaValidator, "A schema validator is required");
        this.messages = messages == null ? new MessageResolver() : messages;
    }

    @Nonnull
    ValidationReport validateRequestBody(final Request request,
                                         @Nullable final RequestBody apiRequestBodyDefinition) {

        final Optional<Body> requestBody = request.getRequestBody();
        final boolean hasBody = requestBody.map(Body::hasBody).orElse(false);

        if (apiRequestBodyDefinition == null) {
            // A request body exists, but no request body is defined in the spec
            if (hasBody) {
                return ValidationReport.singleton(
                        messages.get("validation.request.body.unexpected")
                );
            }

            // No request body exists, and no request body is defined in the spec. Nothing to do.
            return empty();
        }

        ValidationReport.MessageContext context = ValidationReport.MessageContext.create()
                .withApiRequestBodyDefinition(apiRequestBodyDefinition)
                .build();

        if (!hasBody) {
            // No request body, but is required in the spec
            if (TRUE.equals(apiRequestBodyDefinition.getRequired())) {
                return ValidationReport.singleton(
                        messages.get("validation.request.body.missing")
                ).withAdditionalContext(context);
            }

            // No request body, and isn't required. Nothing to do.
            return empty();
        }

        final Optional<Pair<String, MediaType>> maybeApiMediaTypeForRequest =
                findApiMediaTypeForRequest(request, apiRequestBodyDefinition);

        // No matching media type found. Validation of mismatched content-type is handled elsewhere. Nothing to do.
        if (!maybeApiMediaTypeForRequest.isPresent()) {
            return empty();
        }

        context = ValidationReport.MessageContext.from(context)
                .withMatchedApiContentType(maybeApiMediaTypeForRequest.get().getLeft())
                .build();

        if (isJsonContentType(request)) {
            return schemaValidator
                    .validate(() -> requestBody.get().toJsonNode(),
                            maybeApiMediaTypeForRequest.get().getRight().getSchema(),
                            "request.body")
                    .withAdditionalContext(context);
        }

        if (isFormDataContentType(request)) {
            return schemaValidator
                    .validate(() -> parseUrlEncodedFormDataBodyAsJsonNode(requestBody.get().toString(StandardCharsets.UTF_8)),
                            maybeApiMediaTypeForRequest.get().getRight().getSchema(),
                            "request.body")
                    .withAdditionalContext(context);
        }

        // TODO: Validate multi-part form data

        log.info("Validation of '{}' not supported. Request body not validated.", maybeApiMediaTypeForRequest.get().getLeft());
        return empty();
    }

    private Optional<Pair<String, MediaType>> findApiMediaTypeForRequest(final Request request,
                                                                         @Nullable final RequestBody apiRequestBodyDefinition) {
        return Optional.ofNullable(apiRequestBodyDefinition)
                .map(RequestBody::getContent)
                .flatMap(content ->
                        findMostSpecificMatch(request, content.keySet())
                                .map(mostSpecificMatch -> Pair.of(mostSpecificMatch, content.get(mostSpecificMatch)))
                );
    }
}
