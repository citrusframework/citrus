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

package org.citrusframework.openapi.model.v2;

import io.apitomy.datamodels.models.Schema;
import io.apitomy.datamodels.models.openapi.OpenApiHeader;
import io.apitomy.datamodels.models.openapi.OpenApiItems;
import io.apitomy.datamodels.models.openapi.OpenApiParameter;
import io.apitomy.datamodels.models.openapi.OpenApiSchema;
import io.apitomy.datamodels.models.openapi.v2x.OpenApi2xHeader;
import io.apitomy.datamodels.models.openapi.v2x.OpenApi2xParameter;
import io.apitomy.datamodels.models.openapi.v2x.v20.OpenApi20Document;
import io.apitomy.datamodels.models.openapi.v2x.v20.OpenApi20Operation;
import io.apitomy.datamodels.models.openapi.v2x.v20.OpenApi20Parameter;
import io.apitomy.datamodels.models.openapi.v2x.v20.OpenApi20Response;
import io.apitomy.datamodels.models.openapi.v2x.v20.OpenApi20Schema;
import io.apitomy.datamodels.models.openapi.v2x.v20.OpenApi20SchemaImpl;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.annotation.Nullable;
import org.citrusframework.openapi.model.OasAdapter;
import org.citrusframework.openapi.model.OasModelHelper;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.springframework.http.MediaType.APPLICATION_FORM_URLENCODED_VALUE;
import static org.springframework.http.MediaType.MULTIPART_FORM_DATA_VALUE;

public final class Oas20ModelHelper {

    private static final Set<String> FORM_TYPES = Set.of(APPLICATION_FORM_URLENCODED_VALUE, MULTIPART_FORM_DATA_VALUE);

    private Oas20ModelHelper() {
        // utility class
    }

    public static String getHost(OpenApi20Document openApiDoc) {
        return openApiDoc.getHost();
    }

    public static List<String> getSchemes(OpenApi20Document openApiDoc) {
        return openApiDoc.getSchemes();
    }

    public static String getBasePath(OpenApi20Document openApiDoc) {
        return Optional.ofNullable(openApiDoc.getBasePath())
                .map(basePath -> basePath.startsWith("/") ? basePath : "/" + basePath).orElse("/");
    }

    public static Map<String, Schema> getSchemaDefinitions(OpenApi20Document openApiDoc) {
        if (openApiDoc == null || openApiDoc.getDefinitions() == null) {
            return Collections.emptyMap();
        }

        Map<String, Schema> definitions = new LinkedHashMap<>();
        for (String name : openApiDoc.getDefinitions().getItemNames()) {
            definitions.put(name, openApiDoc.getDefinitions().getItem(name));
        }
        return definitions;
    }

    public static Optional<Schema> getSchema(OpenApi20Response response) {
        return Optional.ofNullable(response.getSchema());
    }

    public static Optional<OasAdapter<Schema, String>> getSchema(OpenApi20Operation oas20Operation, OpenApi20Response response, List<String> acceptedMediaTypes) {
        acceptedMediaTypes = OasModelHelper.resolveAllTypes(acceptedMediaTypes);
        acceptedMediaTypes = acceptedMediaTypes.isEmpty() ? OasModelHelper.DEFAULT_ACCEPTED_MEDIA_TYPES : acceptedMediaTypes;

        Schema selectedSchema = response.getSchema();
        String selectedMediaType = null;
        List<String> produces = oas20Operation.getProduces();
        if (produces != null && !produces.isEmpty()) {
            selectedMediaType = acceptedMediaTypes.stream()
                    .filter(type -> !isFormDataMediaType(type))
                    .filter(produces::contains).findFirst()
                    .orElse(null);
        }

        return selectedSchema == null && selectedMediaType == null ? Optional.empty() : Optional.of(new OasAdapter<>(selectedSchema, selectedMediaType));
    }

    public static boolean isCompositeSchema(@Nullable OpenApi20Schema schema) {
        // Note that oneOf and anyOf is not supported by Oas20.
        return schema != null && schema.getAllOf() != null && !schema.getAllOf().isEmpty();
    }

    public static Optional<Schema> getRequestBodySchema(@Nullable OpenApi20Document ignoredOpenApiDoc, OpenApi20Operation operation) {
        return getOperationRequestBodyParameter(operation).map(OpenApiParameter::getSchema);
    }

    public static boolean isOperationRequestBodyRequired(@Nullable OpenApi20Document ignoredOpenApiDoc, OpenApi20Operation operation) {
        return getOperationRequestBodyParameter(operation).isPresent();
    }

    private static Optional<OpenApiParameter> getOperationRequestBodyParameter(OpenApi20Operation operation) {
        if (operation.getParameters() == null) {
            return Optional.empty();
        }

        return operation.getParameters().stream()
                .filter(p -> "body".equals(p.getIn()) && p.getSchema() != null && Boolean.TRUE.equals(p.isRequired()))
                .findFirst();
    }

    public static Optional<String> getRequestContentType(OpenApi20Operation operation) {
        if (operation.getConsumes() != null && !operation.getConsumes().isEmpty()) {
            return Optional.of(operation.getConsumes().get(0));
        }

        return Optional.empty();
    }

    public static Collection<String> getResponseTypes(OpenApi20Operation operation, @Nullable OpenApi20Response ignoredResponse) {
        if (operation == null) {
            return Collections.emptyList();
        }
        return operation.getProduces();
    }

    public static Map<String, Schema> getHeaders(OpenApi20Response response) {
        if (response.getHeaders() == null) {
            return Collections.emptyMap();
        }

        Map<String, Schema> headers = new LinkedHashMap<>();
        response.getHeaders().forEach((name, header) -> headers.put(name, getHeaderSchema(name, header)));
        return headers;
    }

    private static boolean isFormDataMediaType(String type) {
        return FORM_TYPES.contains(type);
    }

    /**
     * Creates a new {@link Schema} based on the properties of the given header.
     */
    private static Schema getHeaderSchema(String name, OpenApiHeader header) {
        OpenApi2xHeader h = (OpenApi2xHeader) header;
        return createOas20Schema(name, h.getType(), h.getFormat(), h.getItems(), h.getMultipleOf(), h.getDefault(), h.getEnum(), h.getPattern(), h.getDescription(), h.isUniqueItems(), h.getMaximum(), h.getMaxItems(), h.getMaxLength(), h.isExclusiveMaximum(), h.getMinimum(), h.getMinItems(), h.getMinLength(), h.isExclusiveMinimum());
    }

    /**
     * If the parameter already contains a schema, this schema is returned.
     * Otherwise, a new {@link Schema} is created based on the properties of the parameter and returned.
     *
     * @param parameter the {@link OpenApi20Parameter} from which to extract or create the schema
     * @return an {@link Optional} containing the extracted or newly created {@link Schema}
     */
    public static Optional<Schema> getParameterSchema(OpenApi20Parameter parameter) {
        OpenApiSchema schema = parameter.getSchema();
        if (schema != null) {
            return Optional.of(schema);
        }

        OpenApi2xParameter p = parameter;
        return Optional.of(createOas20Schema(p.getName(), p.getType(), p.getFormat(), p.getItems(), p.getMultipleOf(), p.getDefault(), p.getEnum(), p.getPattern(), p.getDescription(), p.isUniqueItems(), p.getMaximum(), p.getMaxItems(), p.getMaxLength(), p.isExclusiveMaximum(), p.getMinimum(), p.getMinItems(), p.getMinLength(), p.isExclusiveMinimum()));
    }

    private static OpenApi20Schema createOas20Schema(String name, String type, String format, OpenApiItems items, Number multipleOf, JsonNode aDefault, List<JsonNode> anEnum, String pattern, String description, Boolean uniqueItems, Number maximum, Integer maxItems, Integer maxLength, Boolean exclusiveMaximum, Number minimum, Integer minItems, Integer minLength, Boolean exclusiveMinimum) {
        OpenApi20Schema schema = new OpenApi20SchemaImpl();

        schema.setTitle(name);
        schema.setType(type);
        schema.setFormat(format);
        if (items != null) {
            schema.setItems(createOas20Schema(null, items.getType(), items.getFormat(), items.getItems(), items.getMultipleOf(), items.getDefault(), items.getEnum(), items.getPattern(), items.getDescription(), items.isUniqueItems(), items.getMaximum(), items.getMaxItems(), items.getMaxLength(), items.isExclusiveMaximum(), items.getMinimum(), items.getMinItems(), items.getMinLength(), items.isExclusiveMinimum()));
        }
        schema.setMultipleOf(multipleOf);

        schema.setDefault(aDefault);
        schema.setEnum(anEnum);

        schema.setPattern(pattern);
        schema.setDescription(description);
        schema.setUniqueItems(uniqueItems);

        schema.setMaximum(maximum);
        schema.setMaxItems(maxItems);
        schema.setMaxLength(maxLength);
        schema.setExclusiveMaximum(exclusiveMaximum);

        schema.setMinimum(minimum);
        schema.setMinItems(minItems);
        schema.setMinLength(minLength);
        schema.setExclusiveMinimum(exclusiveMinimum);

        return schema;
    }
}
