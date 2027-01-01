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

package org.citrusframework.cucumber.steps.openapi.model.v2;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.fasterxml.jackson.databind.JsonNode;
import io.apitomy.datamodels.models.Schema;
import io.apitomy.datamodels.models.openapi.OpenApiHeader;
import io.apitomy.datamodels.models.openapi.OpenApiItems;
import io.apitomy.datamodels.models.openapi.OpenApiSchema;
import io.apitomy.datamodels.models.openapi.v2x.OpenApi2xHeader;
import io.apitomy.datamodels.models.openapi.v2x.OpenApi2xParameter;
import io.apitomy.datamodels.models.openapi.v2x.v20.OpenApi20Document;
import io.apitomy.datamodels.models.openapi.v2x.v20.OpenApi20Operation;
import io.apitomy.datamodels.models.openapi.v2x.v20.OpenApi20Parameter;
import io.apitomy.datamodels.models.openapi.v2x.v20.OpenApi20Response;
import io.apitomy.datamodels.models.openapi.v2x.v20.OpenApi20Schema;
import io.apitomy.datamodels.models.openapi.v2x.v20.OpenApi20SchemaImpl;

public final class Oas20ModelHelper {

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
        if (openApiDoc == null
                || openApiDoc.getDefinitions() == null) {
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

    public static Optional<Schema> getRequestBodySchema(OpenApi20Document openApiDoc, OpenApi20Operation operation) {
        if (operation.getParameters() == null) {
            return Optional.empty();
        }

        return operation.getParameters().stream()
                .filter(p -> "body".equals(p.getIn()) && p.getSchema() != null)
                .findFirst()
                .map(parameter -> parameter.getSchema());
    }

    public static Optional<String> getRequestContentType(OpenApi20Operation operation) {
        if (operation.getConsumes() != null && !operation.getConsumes().isEmpty()) {
            return Optional.of(operation.getConsumes().get(0));
        }

        return Optional.empty();
    }

    public static Optional<String> getResponseContentType(OpenApi20Document openApiDoc, OpenApi20Operation operation) {
        if (operation.getProduces() != null && !operation.getProduces().isEmpty()) {
            return Optional.of(operation.getProduces().get(0));
        }

        return Optional.empty();
    }

    public static Map<String, Schema> getHeaders(OpenApi20Response response) {
        if (response.getHeaders() == null) {
            return Collections.emptyMap();
        }

        Map<String, Schema> headers = new LinkedHashMap<>();
        response.getHeaders().forEach((name, header) -> headers.put(name, getHeaderSchema(name, header)));
        return headers;
    }

    /**
     * If the parameter already contains a schema, this schema is returned. Otherwise, a new schema is created
     * based on the properties of the parameter.
     */
    public static Optional<Schema> getParameterSchema(OpenApi20Parameter parameter) {
        OpenApiSchema schema = parameter.getSchema();
        if (schema != null) {
            return Optional.of(schema);
        }

        OpenApi2xParameter p = parameter;
        return Optional.of(createSchema(p.getName(), p.getType(), p.getFormat(), p.getItems(), p.getMultipleOf(), p.getDefault(), p.getEnum(), p.getPattern(), p.getDescription(), p.isUniqueItems(), p.getMaximum(), p.getMaxItems(), p.getMaxLength(), p.isExclusiveMaximum(), p.getMinimum(), p.getMinItems(), p.getMinLength(), p.isExclusiveMinimum()));
    }

    private static Schema getHeaderSchema(String name, OpenApiHeader header) {
        OpenApi2xHeader h = (OpenApi2xHeader) header;
        return createSchema(name, h.getType(), h.getFormat(), h.getItems(), h.getMultipleOf(), h.getDefault(), h.getEnum(), h.getPattern(), h.getDescription(), h.isUniqueItems(), h.getMaximum(), h.getMaxItems(), h.getMaxLength(), h.isExclusiveMaximum(), h.getMinimum(), h.getMinItems(), h.getMinLength(), h.isExclusiveMinimum());
    }

    private static OpenApi20Schema createSchema(String name, String type, String format, OpenApiItems items, Number multipleOf, JsonNode aDefault, List<JsonNode> anEnum, String pattern, String description, Boolean uniqueItems, Number maximum, Integer maxItems, Integer maxLength, Boolean exclusiveMaximum, Number minimum, Integer minItems, Integer minLength, Boolean exclusiveMinimum) {
        OpenApi20Schema schema = new OpenApi20SchemaImpl();

        schema.setTitle(name);
        schema.setType(type);
        schema.setFormat(format);
        if (items != null) {
            schema.setItems(createSchema(null, items.getType(), items.getFormat(), items.getItems(), items.getMultipleOf(), items.getDefault(), items.getEnum(), items.getPattern(), items.getDescription(), items.isUniqueItems(), items.getMaximum(), items.getMaxItems(), items.getMaxLength(), items.isExclusiveMaximum(), items.getMinimum(), items.getMinItems(), items.getMinLength(), items.isExclusiveMinimum()));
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
