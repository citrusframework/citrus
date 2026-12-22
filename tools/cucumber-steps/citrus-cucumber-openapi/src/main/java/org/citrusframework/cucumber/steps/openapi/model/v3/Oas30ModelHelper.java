/*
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
 */

package org.citrusframework.cucumber.steps.openapi.model.v3;

import java.net.URI;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

import io.apitomy.datamodels.models.Schema;
import io.apitomy.datamodels.models.Server;
import io.apitomy.datamodels.models.ServerVariable;
import io.apitomy.datamodels.models.openapi.OpenApiMediaType;
import io.apitomy.datamodels.models.openapi.OpenApiRequestBody;
import io.apitomy.datamodels.models.openapi.OpenApiResponse;
import io.apitomy.datamodels.models.openapi.OpenApiServer;
import io.apitomy.datamodels.models.openapi.v3x.OpenApi3xHeader;
import io.apitomy.datamodels.models.openapi.v3x.OpenApi3xMediaType;
import io.apitomy.datamodels.models.openapi.v3x.v30.OpenApi30Document;
import io.apitomy.datamodels.models.openapi.v3x.v30.OpenApi30Operation;
import io.apitomy.datamodels.models.openapi.v3x.v30.OpenApi30Response;
import org.citrusframework.cucumber.steps.openapi.model.OasModelHelper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class Oas30ModelHelper {

    /** Logger */
    private static final Logger LOG = LoggerFactory.getLogger(Oas30ModelHelper.class);

    private Oas30ModelHelper() {
        // utility class
    }

    public static String getHost(OpenApi30Document openApiDoc) {
        if (openApiDoc.getServers() == null || openApiDoc.getServers().isEmpty()) {
            return "localhost";
        }

        String serverUrl = resolveUrl(openApiDoc.getServers().get(0));
        if (serverUrl.startsWith("http")) {
            try {
                return URI.create(serverUrl).getHost();
            } catch (IllegalArgumentException e) {
                throw new IllegalStateException(String.format("Unable to determine base path from server URL: %s", serverUrl));
            }
        }

        return "localhost";
    }

    public static List<String> getSchemes(OpenApi30Document openApiDoc) {
        if (openApiDoc.getServers() == null || openApiDoc.getServers().isEmpty()) {
            return Collections.emptyList();
        }

        return openApiDoc.getServers().stream()
                .map(Oas30ModelHelper::resolveUrl)
                .map(serverUrl -> {
                    try {
                        return URI.create(serverUrl).getScheme();
                    } catch (IllegalArgumentException e) {
                        LOG.warn("Unable to determine base path from server URL: {}", serverUrl);
                        return null;
                    }
                })
        .filter(Objects::nonNull)
        .collect(Collectors.toList());
    }

    public static String getBasePath(OpenApi30Document openApiDoc) {
        if (openApiDoc.getServers() == null || openApiDoc.getServers().isEmpty()) {
            return "/";
        }

        Server server = openApiDoc.getServers().get(0);
        String basePath;

        String serverUrl = resolveUrl(server);
        if (serverUrl.startsWith("http")) {
            try {
                basePath = URI.create(serverUrl).getPath();
            } catch (IllegalArgumentException e) {
                throw new IllegalStateException(String.format("Unable to determine base path from server URL: %s", serverUrl));
            }
        } else {
            basePath = serverUrl;
        }

        return basePath.startsWith("/") ? basePath : "/" + basePath;
    }

    public static Map<String, Schema> getSchemaDefinitions(OpenApi30Document openApiDoc) {
        if (openApiDoc.getComponents() == null || openApiDoc.getComponents().getSchemas() == null) {
            return Collections.emptyMap();
        }

        return new LinkedHashMap<>(openApiDoc.getComponents().getSchemas());
    }

    public static Optional<Schema> getSchema(OpenApi30Response response) {
        Map<String, OpenApi3xMediaType> content = response.getContent();
        if (content == null) {
            return Optional.empty();
        }

        return content.entrySet()
                .stream()
                .filter(entry -> !isFormDataMediaType(entry.getKey()))
                .filter(entry -> entry.getValue().getSchema() != null)
                .map(entry -> (Schema) entry.getValue().getSchema())
                .findFirst();
    }

    public static Optional<Schema> getRequestBodySchema(OpenApi30Document openApiDoc, OpenApi30Operation operation) {
        if (operation.getRequestBody() == null) {
            return Optional.empty();
        }

        OpenApiRequestBody bodyToUse = operation.getRequestBody();
        String reference = OasModelHelper.getReference(bodyToUse);

        if (openApiDoc.getComponents() != null
                && openApiDoc.getComponents().getRequestBodies() != null
                && reference != null) {
            bodyToUse = openApiDoc.getComponents().getRequestBodies().get(OasModelHelper.getReferenceName(reference));
        }

        if (bodyToUse == null || bodyToUse.getContent() == null) {
            return Optional.empty();
        }

        return bodyToUse.getContent().entrySet()
                .stream()
                .filter(entry -> !isFormDataMediaType(entry.getKey()))
                .filter(entry -> entry.getValue().getSchema() != null)
                .findFirst()
                .map(Map.Entry::getValue)
                .map(OpenApiMediaType::getSchema);
    }

    public static Optional<String> getRequestContentType(OpenApi30Operation operation) {
        if (operation.getRequestBody() == null || operation.getRequestBody().getContent() == null) {
            return Optional.empty();
        }

        return operation.getRequestBody().getContent().entrySet()
                .stream()
                .filter(entry -> entry.getValue().getSchema() != null)
                .map(Map.Entry::getKey)
                .findFirst();
    }

    public static Optional<String> getResponseContentType(OpenApi30Document openApiDoc, OpenApi30Operation operation) {
        if (operation.getResponses() == null) {
            return Optional.empty();
        }

        // Response objects by status code. The default response is kept apart as it has no status code.
        Map<String, OpenApi30Response> responses = new LinkedHashMap<>();
        for (String statusCode : operation.getResponses().getItemNames()) {
            addResolved(openApiDoc, responses, statusCode, operation.getResponses().getItem(statusCode));
        }

        OpenApi30Response defaultResponse = null;
        if (operation.getResponses().getDefault() != null) {
            Map<String, OpenApi30Response> resolvedDefault = new LinkedHashMap<>();
            addResolved(openApiDoc, resolvedDefault, "default", operation.getResponses().getDefault());
            defaultResponse = resolvedDefault.get("default");
        }

        // Pick the response object related to the first 2xx return code found
        Optional<OpenApi30Response> response = responses.entrySet().stream()
                .filter(entry -> entry.getKey().startsWith("2"))
                .map(Map.Entry::getValue)
                .filter(res -> getSchema(res).isPresent())
                .findFirst();

        // No 2xx response given so pick the first one no matter what status code
        if (response.isEmpty()) {
            response = responses.values().stream()
                    .filter(res -> getSchema(res).isPresent())
                    .findFirst();
        }

        if (response.isEmpty() && defaultResponse != null && getSchema(defaultResponse).isPresent()) {
            response = Optional.of(defaultResponse);
        }

        return response.flatMap(res -> res.getContent().entrySet()
                .stream()
                .filter(entry -> entry.getValue().getSchema() != null)
                .map(Map.Entry::getKey)
                .findFirst());
    }

    private static void addResolved(OpenApi30Document openApiDoc, Map<String, OpenApi30Response> responses, String statusCode, OpenApiResponse response) {
        String reference = OasModelHelper.getReference(response);
        OpenApiResponse resolved = response;
        if (reference != null) {
            resolved = openApiDoc.getComponents() != null && openApiDoc.getComponents().getResponses() != null
                    ? openApiDoc.getComponents().getResponses().get(OasModelHelper.getReferenceName(reference)) : null;
        }

        if (resolved instanceof OpenApi30Response oas30Response) {
            responses.put(statusCode, oas30Response);
        }
    }

    public static Map<String, Schema> getRequiredHeaders(OpenApi30Response response) {
        if (response.getHeaders() == null) {
            return Collections.emptyMap();
        }

        Map<String, Schema> headers = new LinkedHashMap<>();
        response.getHeaders().forEach((name, header) -> {
            OpenApi3xHeader oas3xHeader = (OpenApi3xHeader) header;
            if (Boolean.TRUE.equals(oas3xHeader.isRequired()) && oas3xHeader.getSchema() != null) {
                headers.put(name, oas3xHeader.getSchema());
            }
        });
        return headers;
    }

    public static Map<String, Schema> getHeaders(OpenApi30Response response) {
        if (response.getHeaders() == null) {
            return Collections.emptyMap();
        }

        Map<String, Schema> headers = new LinkedHashMap<>();
        response.getHeaders().forEach((name, header) -> {
            Schema schema = ((OpenApi3xHeader) header).getSchema();
            if (schema != null) {
                headers.put(name, schema);
            }
        });
        return headers;
    }

    private static boolean isFormDataMediaType(String type) {
        return Arrays.asList("application/x-www-form-urlencoded", "multipart/form-data").contains(type);
    }

    /**
     * Resolve given server url and replace variable placeholders if any with default variable values. Open API 3.x
     * supports variables with placeholders in form {variable_name} (e.g. "http://{hostname}:{port}/api/v1").
     * @param server the server holding a URL with maybe variable placeholders.
     * @return the server URL with all placeholders resolved or "/" by default.
     */
    private static String resolveUrl(Server server) {
        String url = Optional.ofNullable(((OpenApiServer) server).getUrl()).orElse("/");
        if (server.getVariables() != null) {
            for (Map.Entry<String, ServerVariable> variable: server.getVariables().entrySet()) {
                String defaultValue = Optional.ofNullable(variable.getValue().getDefault()).orElse("");
                url = url.replaceAll(String.format("\\{%s\\}", variable.getKey()), defaultValue);
            }
        }

        return url;
    }
}
