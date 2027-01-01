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

package org.citrusframework.openapi.model.v3;

import io.apitomy.datamodels.models.Schema;
import io.apitomy.datamodels.models.Server;
import io.apitomy.datamodels.models.ServerVariable;
import io.apitomy.datamodels.models.openapi.OpenApiHeader;
import io.apitomy.datamodels.models.openapi.OpenApiMediaType;
import io.apitomy.datamodels.models.openapi.OpenApiRequestBody;
import io.apitomy.datamodels.models.openapi.OpenApiServer;
import io.apitomy.datamodels.models.openapi.v3x.OpenApi3xHeader;
import io.apitomy.datamodels.models.openapi.v3x.OpenApi3xMediaType;
import io.apitomy.datamodels.models.openapi.v3x.v30.OpenApi30Document;
import io.apitomy.datamodels.models.openapi.v3x.v30.OpenApi30Operation;
import io.apitomy.datamodels.models.openapi.v3x.v30.OpenApi30Parameter;
import io.apitomy.datamodels.models.openapi.v3x.v30.OpenApi30Response;
import io.apitomy.datamodels.models.openapi.v3x.v30.OpenApi30Schema;
import jakarta.annotation.Nullable;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.openapi.model.OasAdapter;
import org.citrusframework.openapi.model.OasModelHelper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import static java.lang.String.format;
import static java.util.Collections.emptyList;
import static java.util.Collections.emptyMap;
import static java.util.Collections.emptySet;
import static java.util.Objects.isNull;
import static org.citrusframework.openapi.model.OasModelHelper.DEFAULT_ACCEPTED_MEDIA_TYPES;
import static org.citrusframework.openapi.model.OasModelHelper.getReferenceName;
import static org.springframework.http.MediaType.APPLICATION_FORM_URLENCODED_VALUE;
import static org.springframework.http.MediaType.MULTIPART_FORM_DATA_VALUE;

public final class Oas30ModelHelper {

    private static final Logger logger = LoggerFactory.getLogger(Oas30ModelHelper.class);

    public static final String NO_URL_ERROR_MESSAGE = "Unable to determine base path from server URL: %s";

    private Oas30ModelHelper() {
        // utility class
    }

    public static String getHost(OpenApi30Document openApiDoc) {
        if (openApiDoc.getServers() == null || openApiDoc.getServers().isEmpty()) {
            return "localhost";
        }

        String serverUrl = resolveUrl(openApiDoc.getServers().get(0));
        if (serverUrl.startsWith("http")) {
            return URI.create(serverUrl).getHost();
        }

        return "localhost";
    }

    public static List<String> getSchemes(OpenApi30Document openApiDoc) {
        if (openApiDoc.getServers() == null || openApiDoc.getServers().isEmpty()) {
            return emptyList();
        }

        return openApiDoc.getServers().stream()
                .map(Oas30ModelHelper::resolveUrl)
                .map(serverUrl -> {
                    try {
                        return URI.create(serverUrl).toURL().getProtocol();
                    } catch (Exception e) {
                        logger.warn(format(NO_URL_ERROR_MESSAGE, serverUrl), e);
                        return null;
                    }
                })
                .filter(Objects::nonNull)
                .toList();
    }

    public static boolean isCompositeSchema(@Nullable OpenApi30Schema schema) {
        return schema != null && (isNotEmpty(schema.getAnyOf()) || isNotEmpty(schema.getOneOf()) || isNotEmpty(schema.getAllOf()));
    }

    private static boolean isNotEmpty(List<?> list) {
        return list != null && !list.isEmpty();
    }

    public static String getBasePath(OpenApi30Document openApiDoc) {
        if (openApiDoc.getServers() == null || openApiDoc.getServers().isEmpty()) {
            return "/";
        }

        Server server = openApiDoc.getServers().get(0);
        String basePath;

        String serverUrl = resolveUrl(server);
        if (serverUrl.startsWith("http")) {
            basePath = URI.create(serverUrl).getPath();
        } else {
            basePath = serverUrl;
        }

        return basePath.startsWith("/") ? basePath : "/" + basePath;
    }

    public static Map<String, Schema> getSchemaDefinitions(OpenApi30Document openApiDoc) {
        if (openApiDoc.getComponents() == null || openApiDoc.getComponents().getSchemas() == null) {
            return emptyMap();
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

    public static Optional<OasAdapter<Schema, String>> getSchema(OpenApi30Operation ignoredOas30Operation, OpenApi30Response response, List<String> acceptedMediaTypes) {
        acceptedMediaTypes = OasModelHelper.resolveAllTypes(acceptedMediaTypes);
        acceptedMediaTypes = acceptedMediaTypes.isEmpty() ? DEFAULT_ACCEPTED_MEDIA_TYPES : acceptedMediaTypes;

        Map<String, OpenApi3xMediaType> content = response.getContent();
        if (content == null) {
            return Optional.empty();
        }

        String selectedMediaType = null;
        Schema selectedSchema = null;
        for (String type : acceptedMediaTypes) {
            if (!isFormDataMediaType(type)) {
                OpenApi3xMediaType oas30MediaType = content.get(type);
                if (oas30MediaType != null) {
                    selectedMediaType = type;
                    selectedSchema = oas30MediaType.getSchema();
                    break;
                }
            }
        }

        return selectedSchema == null && selectedMediaType == null ? Optional.empty() : Optional.of(new OasAdapter<>(selectedSchema, selectedMediaType));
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
            bodyToUse = openApiDoc.getComponents().getRequestBodies().get(getReferenceName(reference));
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

    public static boolean isOperationRequestBodyRequired(OpenApi30Document openApiDoc, OpenApi30Operation operation) {
        return operation.getRequestBody() != null && Boolean.TRUE.equals(operation.getRequestBody().isRequired());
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

    public static Collection<String> getResponseTypes(OpenApi30Operation operation, OpenApi30Response response) {
        if (operation == null) {
            return emptySet();
        }

        return response.getContent() != null ? response.getContent().keySet() : emptyList();
    }

    public static Map<String, Schema> getRequiredHeaders(OpenApi30Document oasDocument, OpenApi30Response response) {
        if (response.getHeaders() == null) {
            return emptyMap();
        }

        Map<String, Schema> headers = new LinkedHashMap<>();
        response.getHeaders().forEach((name, header) -> {
            if (Boolean.TRUE.equals(((OpenApi3xHeader) header).isRequired())) {
                headers.put(name, resolveRequiredSchema(oasDocument, header));
            }
        });
        return headers;
    }

    public static Map<String, Schema> getHeaders(OpenApi30Document oasDocument, OpenApi30Response response) {
        if (response.getHeaders() == null) {
            return emptyMap();
        }

        Map<String, Schema> headers = new LinkedHashMap<>();
        response.getHeaders().forEach((name, header) -> headers.put(name, resolveRequiredSchema(oasDocument, header)));
        return headers;
    }

    private static Schema resolveRequiredSchema(OpenApi30Document oasDocument, OpenApiHeader header) {
        Schema oasSchema;

        OpenApi3xHeader oas3xHeader = (OpenApi3xHeader) header;
        if (isNull(oas3xHeader.getSchema())) {
            oasSchema = getSchemaDefinitions(oasDocument)
                    .get(getReferenceName(OasModelHelper.getReference(header)));
        } else {
            oasSchema = oas3xHeader.getSchema();
        }

        if (isNull(oasSchema)) {
            throw new CitrusRuntimeException("Failed to resolve schema in OpenAPI specification, tried reference as well!");
        }

        return oasSchema;
    }

    private static boolean isFormDataMediaType(String type) {
        return Arrays.asList(APPLICATION_FORM_URLENCODED_VALUE, MULTIPART_FORM_DATA_VALUE).contains(type);
    }

    /**
     * Resolve given server url and replace variable placeholders if any with default variable values. Open API 3.x
     * supports variables with placeholders in form {variable_name} (e.g. "http://{hostname}:{port}/api/v1").
     *
     * @param server the server holding a URL with maybe variable placeholders.
     * @return the server URL with all placeholders resolved or "/" by default.
     */
    private static String resolveUrl(Server server) {
        String url = Optional.ofNullable(((OpenApiServer) server).getUrl()).orElse("/");
        if (server.getVariables() != null) {
            for (Map.Entry<String, ServerVariable> variable : server.getVariables().entrySet()) {
                String defaultValue = Optional.ofNullable(variable.getValue().getDefault()).orElse("");
                url = url.replaceAll(String.format("\\{%s\\}", variable.getKey()), defaultValue);
            }
        }

        return url;
    }

    public static Optional<Schema> getParameterSchema(OpenApi30Parameter parameter) {
        return Optional.ofNullable(parameter.getSchema());
    }
}
