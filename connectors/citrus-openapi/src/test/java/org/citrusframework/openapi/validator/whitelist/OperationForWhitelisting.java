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
package org.citrusframework.openapi.validator.whitelist;

import org.citrusframework.openapi.validator.model.ApiOperation;
import org.citrusframework.openapi.validator.model.ApiPath;
import org.citrusframework.openapi.validator.model.Request;
import org.citrusframework.openapi.validator.model.Response;
import org.citrusframework.openapi.validator.model.SimpleRequest;
import org.citrusframework.openapi.validator.model.SimpleResponse;
import org.citrusframework.openapi.validator.report.ValidationReport;
import org.citrusframework.openapi.validator.whitelist.rule.WhitelistRule;

import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.parameters.RequestBody;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;

import java.util.List;
import java.util.Map;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class OperationForWhitelisting {

    public static OperationForWhitelisting request() {
        return new OperationForWhitelisting(new SimpleRequest.Builder(Request.Method.GET, "/rest/api").build(), null);
    }

    public static OperationForWhitelisting response() {
        return new OperationForWhitelisting(null, new SimpleResponse.Builder(200).build());
    }

    private ValidationReport.Message message = ValidationReport.Message.create("message.key", "A default message").build();
    private ApiPath path = path("/rest/api");
    private PathItem.HttpMethod method = PathItem.HttpMethod.GET;
    private Request request;
    private Response response;
    private final Operation operation = new Operation();

    private OperationForWhitelisting(final Request request, final Response response) {
        this.request = request;
        this.response = response;
    }

    private static ApiPath path(final String path) {
        final ApiPath result = mock(ApiPath.class);
        when(result.normalised()).thenReturn(path);
        return result;
    }

    public OperationForWhitelisting withDocumentedResponse(final int status, final String entityReference) {
        ApiResponses apiResponses = operation.getResponses();
        if (apiResponses == null) {
            apiResponses = new ApiResponses();
            operation.setResponses(apiResponses);
        }
        apiResponses.addApiResponse(String.valueOf(status), new ApiResponse()
                .content(new Content()
                        .addMediaType("*/*", new MediaType()
                                .schema(new Schema().$ref("#/components/schemas/" + entityReference))
                        )
                )
        );
        return this;
    }

    public OperationForWhitelisting withDocumentedRequestBodyParameter(final String entityReference) {
        operation.setRequestBody(new RequestBody()
                .content(new Content()
                        .addMediaType("application/json", new MediaType()
                                .schema(new Schema().$ref("#/components/schemas/" + entityReference))
                        )
                ));
        return this;
    }

    public boolean isMatchedBy(final WhitelistRule rule) {
        return rule.matches(message, new ApiOperation(path, path, method, operation), request, response);
    }

    @Override
    public String toString() {
        return method + " " + path.normalised() + ": " + message;
    }

    public OperationForWhitelisting withMessage(final ValidationReport.Message message) {
        this.message = message;
        return this;
    }

    public OperationForWhitelisting withPath(final String path) {
        this.path = path(path);
        return this;
    }

    public OperationForWhitelisting withStatus(final int status) {
        response = new SimpleResponse.Builder(status).build();
        return this;
    }

    public OperationForWhitelisting withMethod(final PathItem.HttpMethod method) {
        this.method = method;
        return this;
    }

    public OperationForWhitelisting withRequestHeaders(final Map<String, List<String>> headers) {
        final SimpleRequest.Builder request = new SimpleRequest.Builder(this.request.getMethod(), this.request.getPath());
        headers.forEach(request::withHeader);
        this.request = request.build();
        return this;
    }

    public OperationForWhitelisting withRequestHeader(final String header, final List<String> values) {
        final SimpleRequest.Builder request = new SimpleRequest.Builder(this.request.getMethod(), this.request.getPath());
        request.withHeader(header, values);
        this.request = request.build();
        return this;
    }

    public OperationForWhitelisting withResponseHeaders(final Map<String, List<String>> headers) {
        final SimpleResponse.Builder response = new SimpleResponse.Builder(this.response.getStatus());
        headers.forEach(response::withHeader);
        this.response = response.build();
        return this;
    }

    public OperationForWhitelisting withResponseHeader(final String header, final List<String> values) {
        final SimpleResponse.Builder response = new SimpleResponse.Builder(this.response.getStatus());
        response.withHeader(header, values);
        this.response = response.build();
        return this;
    }
}
