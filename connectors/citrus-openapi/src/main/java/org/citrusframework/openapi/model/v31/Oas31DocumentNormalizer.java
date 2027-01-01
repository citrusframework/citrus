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

package org.citrusframework.openapi.model.v31;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * Rewrites the JSON schemas of an OpenAPI 3.1 document into their OpenAPI 3.0 equivalent, so that the document
 * can be read with the OpenAPI 3.0 data model of apitomy-data-models, which Citrus uses to look up operations and
 * to generate test data. Citrus handles only the OpenAPI 2.0 and 3.0 data models, so the normalized document is read
 * as a 3.0 document, which would otherwise lose e.g. type arrays.
 * <p>
 * The rewritten document is only used for operation lookup and test data generation. Message validation uses the
 * original specification, so it applies the full OpenAPI 3.1 semantics.
 * <p>
 * Rewrites applied to each schema:
 * <ul>
 *     <li>{@code type: [T, 'null']} becomes {@code type: T, nullable: true}. If there is more than one non-null type,
 *     the first one is used.</li>
 *     <li>{@code const: V} becomes {@code enum: [V]}, unless there is an {@code enum} already.</li>
 *     <li>numeric {@code exclusiveMinimum: N} becomes {@code minimum: N, exclusiveMinimum: true},
 *     numeric {@code exclusiveMaximum: N} becomes {@code maximum: N, exclusiveMaximum: true}.</li>
 * </ul>
 */
public final class Oas31DocumentNormalizer {

    private static final String NULL_TYPE = "null";

    /**
     * Schema keywords whose value is a single schema.
     */
    private static final Set<String> SCHEMA_KEYWORDS = Set.of("items", "additionalProperties", "not", "if", "then",
        "else", "contains", "propertyNames", "unevaluatedItems", "unevaluatedProperties", "contentSchema");

    /**
     * Schema keywords whose value is an array of schemas.
     */
    private static final Set<String> SCHEMA_ARRAY_KEYWORDS = Set.of("allOf", "anyOf", "oneOf", "prefixItems");

    /**
     * Schema keywords whose value is a map of schemas.
     */
    private static final Set<String> SCHEMA_MAP_KEYWORDS = Set.of("properties", "patternProperties", "$defs",
        "dependentSchemas");

    private Oas31DocumentNormalizer() {
        // Static access only
    }

    /**
     * @return {@code true} if the given document is an OpenAPI 3.1 document.
     */
    public static boolean isOpenApi31(JsonNode document) {
        JsonNode openapi = document.get("openapi");
        return openapi != null && openapi.isTextual() && openapi.asText().startsWith("3.1");
    }

    /**
     * Rewrites the schemas of the given OpenAPI 3.1 document in place.
     */
    public static void normalize(JsonNode document) {
        visitDocumentNode(document);
    }

    /**
     * Visits a node outside a schema and normalizes all schemas found below it.
     */
    private static void visitDocumentNode(JsonNode node) {
        if (node instanceof ObjectNode objectNode) {
            for (Map.Entry<String, JsonNode> field : objectNode.properties()) {
                if (isExampleOrExtension(field.getKey())) {
                    continue;
                }

                if ("schema".equals(field.getKey())) {
                    normalizeSchema(field.getValue());
                } else if ("schemas".equals(field.getKey()) && field.getValue() instanceof ObjectNode schemas) {
                    schemas.forEach(Oas31DocumentNormalizer::normalizeSchema);
                } else {
                    visitDocumentNode(field.getValue());
                }
            }
        } else if (node instanceof ArrayNode arrayNode) {
            arrayNode.forEach(Oas31DocumentNormalizer::visitDocumentNode);
        }
    }

    /**
     * Example values and specification extensions contain arbitrary data, which must not be rewritten.
     */
    private static boolean isExampleOrExtension(String key) {
        return "example".equals(key) || "examples".equals(key) || key.startsWith("x-");
    }

    private static void normalizeSchema(JsonNode node) {
        if (!(node instanceof ObjectNode schema)) {
            return;
        }

        normalizeType(schema);
        normalizeConst(schema);
        normalizeExclusiveBound(schema, "exclusiveMinimum", "minimum");
        normalizeExclusiveBound(schema, "exclusiveMaximum", "maximum");

        for (Map.Entry<String, JsonNode> field : schema.properties()) {
            String keyword = field.getKey();
            JsonNode value = field.getValue();
            if (SCHEMA_KEYWORDS.contains(keyword)) {
                normalizeSchema(value);
            } else if (SCHEMA_ARRAY_KEYWORDS.contains(keyword) && value.isArray()) {
                value.forEach(Oas31DocumentNormalizer::normalizeSchema);
            } else if (SCHEMA_MAP_KEYWORDS.contains(keyword) && value.isObject()) {
                value.forEach(Oas31DocumentNormalizer::normalizeSchema);
            }
        }
    }

    private static void normalizeType(ObjectNode schema) {
        JsonNode type = schema.get("type");
        if (type == null || !type.isArray()) {
            return;
        }

        List<String> types = new ArrayList<>();
        type.forEach(t -> types.add(t.asText()));

        boolean nullable = types.remove(NULL_TYPE);
        if (types.isEmpty()) {
            schema.remove("type");
        } else {
            schema.put("type", types.get(0));
        }

        if (nullable) {
            schema.put("nullable", true);
        }
    }

    private static void normalizeConst(ObjectNode schema) {
        JsonNode constValue = schema.remove("const");
        if (constValue != null && !schema.has("enum")) {
            schema.putArray("enum").add(constValue);
        }
    }

    private static void normalizeExclusiveBound(ObjectNode schema, String exclusiveKeyword, String inclusiveKeyword) {
        JsonNode bound = schema.get(exclusiveKeyword);
        if (bound == null || !bound.isNumber()) {
            return;
        }

        JsonNode inclusiveBound = schema.get(inclusiveKeyword);
        boolean exclusiveIsStricter = inclusiveBound == null || !inclusiveBound.isNumber()
            || ("minimum".equals(inclusiveKeyword)
                ? bound.decimalValue().compareTo(inclusiveBound.decimalValue()) >= 0
                : bound.decimalValue().compareTo(inclusiveBound.decimalValue()) <= 0);

        if (exclusiveIsStricter) {
            schema.set(inclusiveKeyword, bound);
            schema.put(exclusiveKeyword, true);
        } else {
            schema.remove(exclusiveKeyword);
        }
    }
}
