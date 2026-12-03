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

import org.citrusframework.openapi.validator.model.Request;
import org.citrusframework.openapi.validator.model.SimpleRequest;
import org.citrusframework.openapi.validator.report.ValidationReport;
import org.citrusframework.openapi.validator.schema.SchemaValidator;
import org.citrusframework.openapi.validator.schema.SchemaValidator.JsonNodeSupplier;
import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.parameters.RequestBody;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.citrusframework.openapi.validator.util.ValidatorTestUtil.assertFail;
import static org.citrusframework.openapi.validator.util.ValidatorTestUtil.assertFailWithoutContext;
import static org.citrusframework.openapi.validator.util.ValidatorTestUtil.assertPass;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class RequestBodyValidatorTest {

    @Mock(strictness = Mock.Strictness.LENIENT)
    private SchemaValidator schemaValidator;

    @InjectMocks
    private RequestBodyValidator requestBodyValidator;

    @Captor
    private ArgumentCaptor<JsonNodeSupplier> jsonNodeSupplierCaptor;

    private static InputStream toStream(final String string) {
        return new ByteArrayInputStream(string.getBytes(StandardCharsets.UTF_8));
    }

    @BeforeEach
    public void setup() {
        when(schemaValidator.validate(any(JsonNodeSupplier.class), any(), any()))
                .thenReturn(ValidationReport.empty());
    }

    @Test
    public void validate_fails_whenUnexpectedRequestBodyFound() {
        final Request request = SimpleRequest.Builder
                .post("/somewhere")
                .withContentType("application/json")
                .withBody("{\"foo\": \"bar\"}")
                .build();

        assertFailWithoutContext(requestBodyValidator.validateRequestBody(request, null),
                "validation.request.body.unexpected");

    }

    @Test
    public void validate_fails_whenUnexpectedRequestBodyStreamFound() {
        final Request request = SimpleRequest.Builder
                .post("/somewhere")
                .withContentType("application/json")
                .withBody(toStream("{\"foo\": \"bar\"}"))
                .build();

        assertFailWithoutContext(requestBodyValidator.validateRequestBody(request, null),
                "validation.request.body.unexpected");

    }

    @Test
    public void validate_passes_whenNoRequestBodyFound_butNoneDefinedInSpec() {
        final Request request = SimpleRequest.Builder
                .post("/somewhere")
                .withContentType("application/json")
                .build();

        assertPass(requestBodyValidator.validateRequestBody(request, null));

    }

    @Test
    public void validate_passes_whenEmptyRequestBodyFound_butNoneDefinedInSpec() {
        final Request request = SimpleRequest.Builder
                .post("/somewhere")
                .withContentType("application/json")
                .withBody("")
                .build();

        assertPass(requestBodyValidator.validateRequestBody(request, null));

    }

    @Test
    public void validate_fails_whenNoRequestBodyFound_butIsRequiredInSpec_json() {
        final Request request = SimpleRequest.Builder
                .post("/somewhere")
                .withContentType("application/json")
                .build();

        final RequestBody apiRequestBody = new RequestBody().required(true);

        assertFail(requestBodyValidator.validateRequestBody(request, apiRequestBody),
                "validation.request.body.missing");
    }

    @Test
    public void validate_fails_whenRequestBodyStreamCantBeRead_butIsRequiredInSpec_json() throws IOException {
        final InputStream inputStream = mock(InputStream.class);
        when(inputStream.read()).thenThrow(new IOException("Error."));

        final Request request = SimpleRequest.Builder
                .post("/somewhere")
                .withContentType("application/json")
                .withBody(inputStream)
                .build();

        final RequestBody apiRequestBody = new RequestBody().required(true);

        assertFail(requestBodyValidator.validateRequestBody(request, apiRequestBody),
                "validation.request.body.missing");
    }

    @Test
    public void validate_passes_whenEmptyRequestBodyByteArrayFound_butNoneDefinedInSpec() {
        final Request request = SimpleRequest.Builder
                .post("/somewhere")
                .withContentType("application/json")
                .withBody(new byte[0])
                .build();

        assertPass(requestBodyValidator.validateRequestBody(request, null));

    }

    @Test
    public void validate_fails_whenNoRequestBodyFound_butIsRequiredInSpec_nonJson() {
        final Request request = SimpleRequest.Builder
                .post("/somewhere")
                .withContentType("text/xml")
                .build();

        final RequestBody apiRequestBody = new RequestBody().required(true);

        assertFail(requestBodyValidator.validateRequestBody(request, apiRequestBody),
                "validation.request.body.missing");
    }

    @Test
    public void validate_passes_whenNoRequestBodyFound_andIsNotRequiredInSpec() {
        final Request request = SimpleRequest.Builder
                .post("/somewhere")
                .withContentType("application/json")
                .build();

        final RequestBody apiRequestBody = new RequestBody().required(false);

        assertPass(requestBodyValidator.validateRequestBody(request, apiRequestBody));
    }

    @Test
    public void validate_passes_whenEmptyRequestBodyFound_andIsNotRequiredInSpec() {
        final Request request = SimpleRequest.Builder
                .post("/somewhere")
                .withContentType("application/json")
                .withBody(new byte[0])
                .build();

        final RequestBody apiRequestBody = new RequestBody().required(false);

        assertPass(requestBodyValidator.validateRequestBody(request, apiRequestBody));
    }

    @Test
    public void validate_passes_whenContentTypeDoesNotMatchDefinedMediaTypes() {
        final Request request = SimpleRequest.Builder
                .post("/somewhere")
                .withContentType("application/json")
                .withBody("{\"foo\": \"bar\"}")
                .build();

        final RequestBody apiRequestBody = new RequestBody()
                .content(new Content()
                        .addMediaType("text/*", new MediaType())
                        .addMediaType("application/something", new MediaType())
                );

        assertPass(requestBodyValidator.validateRequestBody(request, apiRequestBody));
    }

    @Test
    public void validate_doesNotValidateSchema_whenNonJsonContentType() {
        final Request request = SimpleRequest.Builder
                .post("/somewhere")
                .withContentType("text/plain")
                .withBody("Some text")
                .build();

        final RequestBody apiRequestBody = new RequestBody()
                .content(new Content()
                        .addMediaType("text/*", new MediaType())
                        .addMediaType("application/something", new MediaType())
                );

        assertPass(requestBodyValidator.validateRequestBody(request, apiRequestBody));
        verify(schemaValidator, never()).validate(any(JsonNodeSupplier.class), any(), any());
    }

    @Test
    public void validate_validatesSchema_whenJsonContentTypeAsString() throws IOException {
        final Request request = SimpleRequest.Builder
                .post("/somewhere")
                .withContentType("application/json")
                .withBody("{\"foo\": \"bar\"}")
                .build();

        final RequestBody apiRequestBody = new RequestBody()
                .content(new Content()
                        .addMediaType("text/*", new MediaType())
                        .addMediaType("application/json", new MediaType())
                );

        assertPass(requestBodyValidator.validateRequestBody(request, apiRequestBody));
        verify(schemaValidator).validate(jsonNodeSupplierCaptor.capture(), any(), eq("request.body"));

        final JsonNode jsonNode = jsonNodeSupplierCaptor.getValue().get();
        assertThat(jsonNode.toString(), equalTo("{\"foo\":\"bar\"}"));
    }

    @Test
    public void validate_validatesSchema_whenJsonContentTypeAsBodyStream() throws IOException {
        final Request request = SimpleRequest.Builder
                .post("/somewhere")
                .withContentType("application/json")
                .withBody(toStream("{\"foo\": \"bar\"}"))
                .build();

        final RequestBody apiRequestBody = new RequestBody()
                .content(new Content()
                        .addMediaType("text/*", new MediaType())
                        .addMediaType("application/json", new MediaType())
                );

        assertPass(requestBodyValidator.validateRequestBody(request, apiRequestBody));
        verify(schemaValidator).validate(jsonNodeSupplierCaptor.capture(), any(), eq("request.body"));

        final JsonNode jsonNode = jsonNodeSupplierCaptor.getValue().get();
        assertThat(jsonNode.toString(), equalTo("{\"foo\":\"bar\"}"));
    }

    @Test
    public void validate_validatesSchema_whenFormUrlEncodedContentTypeAsString() throws IOException {
        final Request request = SimpleRequest.Builder
                .post("/anywhere")
                .withContentType("application/x-www-form-urlencoded")
                .withBody("foo=bar")
                .build();

        final RequestBody apiRequestBody = new RequestBody()
                .content(new Content()
                        .addMediaType("application/x-www-form-urlencoded", new MediaType())
                );

        assertPass(requestBodyValidator.validateRequestBody(request, apiRequestBody));
        verify(schemaValidator).validate(jsonNodeSupplierCaptor.capture(), any(), eq("request.body"));

        final JsonNode jsonNode = jsonNodeSupplierCaptor.getValue().get();
        assertThat(jsonNode.toString(), equalTo("{\"foo\":\"bar\"}"));
    }

    @Test
    public void validate_validatesSchema_whenFormUrlEncodedContentTypeAsBodyStream() throws IOException {
        final Request request = SimpleRequest.Builder
                .post("/anywhere")
                .withContentType("application/x-www-form-urlencoded")
                .withBody(toStream("foo=bar"))
                .build();

        final RequestBody apiRequestBody = new RequestBody()
                .content(new Content()
                        .addMediaType("application/x-www-form-urlencoded", new MediaType())
                );

        assertPass(requestBodyValidator.validateRequestBody(request, apiRequestBody));
        verify(schemaValidator).validate(jsonNodeSupplierCaptor.capture(), any(), eq("request.body"));

        final JsonNode jsonNode = jsonNodeSupplierCaptor.getValue().get();
        assertThat(jsonNode.toString(), equalTo("{\"foo\":\"bar\"}"));
    }
}
