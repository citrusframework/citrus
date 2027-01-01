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

package org.citrusframework.cucumber.steps.openapi;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.fasterxml.jackson.databind.JsonNode;
import io.apitomy.datamodels.models.Schema;
import org.citrusframework.CitrusSettings;
import org.citrusframework.context.TestContext;
import org.citrusframework.cucumber.steps.openapi.model.OasModelHelper;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

/**
 * Generates proper payloads and validation expressions based on Open API specification rules. Creates outbound payloads
 * with generated random test data according to specification and creates inbound payloads with proper validation expressions to
 * enforce the specification rules.
 */
public class OpenApiTestDataGenerator {

    /**
     * Creates payload from schema for outbound message.
     * @param schema
     * @param definitions
     * @return
     */
    public static String createOutboundPayload(Schema schema, Map<String, Schema> definitions) {
        if (OasModelHelper.isReferenceType(schema)) {
            Schema resolved = definitions.get(OasModelHelper.getReferenceName(OasModelHelper.getReference(schema)));
            return createOutboundPayload(resolved, definitions);
        }

        StringBuilder payload = new StringBuilder();
        if (OasModelHelper.isObjectType(schema)) {
            payload.append("{");

            if (schema.getProperties() != null) {
                for (Map.Entry<String, Schema> entry : schema.getProperties().entrySet()) {
                    if (OpenApiSteps.generateOptionalFields || isRequired(schema, entry.getKey())) {
                        payload.append("\"")
                                .append(entry.getKey())
                                .append("\": ")
                                .append(createRandomValueExpression(entry.getValue(), definitions, true))
                                .append(",");
                    }
                }
            }

            if (payload.toString().endsWith(",")) {
                payload.replace(payload.length() - 1, payload.length(), "");
            }

            payload.append("}");
        } else if (OasModelHelper.isArrayType(schema)) {
            payload.append("[");
            OasModelHelper.getItemSchema(schema)
                    .ifPresent(items -> payload.append(createRandomValueExpression(items, definitions, true)));
            payload.append("]");
        } else {
            payload.append(createRandomValueExpression(schema, definitions, true));
        }

        return payload.toString();
    }

    /**
     * Use test variable with given name if present or create value from schema with random values
     * @param schema
     * @param definitions
     * @param quotes
     * @return
     */
    public static String createRandomValueExpression(String name, Schema schema, Map<String, Schema> definitions, boolean quotes, TestContext context) {
        if (context.getVariables().containsKey(name)) {
            return CitrusSettings.VARIABLE_PREFIX + name + CitrusSettings.VARIABLE_SUFFIX;
        }

        return createRandomValueExpression(schema, definitions, quotes);
    }

    /**
     * Create payload from schema with random values.
     * @param schema
     * @param definitions
     * @param quotes
     * @return
     */
    public static String createRandomValueExpression(Schema schema, Map<String, Schema> definitions, boolean quotes) {
        if (OasModelHelper.isReferenceType(schema)) {
            Schema resolved = definitions.get(OasModelHelper.getReferenceName(OasModelHelper.getReference(schema)));
            return createRandomValueExpression(resolved, definitions, quotes);
        }

        String type = typeOf(schema);
        StringBuilder payload = new StringBuilder();
        if (OasModelHelper.isObjectType(schema) || OasModelHelper.isArrayType(schema)) {
            payload.append(createOutboundPayload(schema, definitions));
        } else if ("string".equals(type)) {
            if (quotes) {
                payload.append("\"");
            }

            if (schema.getFormat() != null && schema.getFormat().equals("date")) {
                payload.append("citrus:currentDate()");
            } else if (schema.getFormat() != null && schema.getFormat().equals("date-time")) {
                payload.append("citrus:currentDate('yyyy-MM-dd'T'hh:mm:ss')");
            } else if (StringUtils.hasText(schema.getPattern())) {
                payload.append("citrus:randomValue(").append(schema.getPattern()).append(")");
            } else if (!CollectionUtils.isEmpty(schema.getEnum())) {
                payload.append("citrus:randomEnumValue(").append(enumValues(schema).stream().map(value -> "'" + value + "'").collect(Collectors.joining(","))).append(")");
            } else if (schema.getFormat() != null && schema.getFormat().equals("uuid")) {
                payload.append("citrus:randomUUID()");
            } else {
                payload.append("citrus:randomString(").append(schema.getMaxLength() != null && schema.getMaxLength() > 0 ? schema.getMaxLength() : (schema.getMinLength() != null && schema.getMinLength() > 0 ? schema.getMinLength() : 10)).append(")");
            }

            if (quotes) {
                payload.append("\"");
            }
        } else if ("integer".equals(type) || "number".equals(type)) {
            payload.append("citrus:randomNumber(8)");
        } else if ("boolean".equals(type)) {
            payload.append("citrus:randomEnumValue('true', 'false')");
        } else if (quotes) {
            payload.append("\"\"");
        }

        return payload.toString();
    }

    /**
     * Creates control payload from schema for validation.
     * @param schema
     * @param definitions
     * @return
     */
    public static String createInboundPayload(Schema schema, Map<String, Schema> definitions) {
        if (OasModelHelper.isReferenceType(schema)) {
            Schema resolved = definitions.get(OasModelHelper.getReferenceName(OasModelHelper.getReference(schema)));
            return createInboundPayload(resolved, definitions);
        }

        StringBuilder payload = new StringBuilder();
        if (OasModelHelper.isObjectType(schema)) {
            payload.append("{");

            if (schema.getProperties() != null) {
                for (Map.Entry<String, Schema> entry : schema.getProperties().entrySet()) {
                    if (OpenApiSteps.validateOptionalFields || isRequired(schema, entry.getKey())) {
                        payload.append("\"")
                                .append(entry.getKey())
                                .append("\": ")
                                .append(createValidationExpression(entry.getValue(), definitions, true))
                                .append(",");
                    }
                }
            }

            if (payload.toString().endsWith(",")) {
                payload.replace(payload.length() - 1, payload.length(), "");
            }

            payload.append("}");
        } else if (OasModelHelper.isArrayType(schema)) {
            payload.append("[");
            OasModelHelper.getItemSchema(schema)
                    .ifPresent(items -> payload.append(createValidationExpression(items, definitions, true)));
            payload.append("]");
        } else {
            payload.append(createValidationExpression(schema, definitions, false));
        }

        return payload.toString();
    }

    /**
     * Checks if given field name is in list of required fields for this schema.
     * @param schema
     * @param field
     * @return
     */
    private static boolean isRequired(Schema schema, String field) {
        if (schema.getRequired() == null) {
            return true;
        }

        return schema.getRequired().contains(field);
    }

    /**
     * Use test variable with given name if present or create validation expression using functions according to schema type and format.
     * @param name
     * @param schema
     * @param definitions
     * @param quotes
     * @param context
     * @return
     */
    public static String createValidationExpression(String name, Schema schema, Map<String, Schema> definitions, boolean quotes, TestContext context) {
        if (context.getVariables().containsKey(name)) {
            return CitrusSettings.VARIABLE_PREFIX + name + CitrusSettings.VARIABLE_SUFFIX;
        }

        return createValidationExpression(schema, definitions, quotes);
    }

    /**
     * Create validation expression using functions according to schema type and format.
     * @param schema
     * @param definitions
     * @param quotes
     * @return
     */
    public static String createValidationExpression(Schema schema, Map<String, Schema> definitions, boolean quotes) {
        if (OasModelHelper.isReferenceType(schema)) {
            Schema resolved = definitions.get(OasModelHelper.getReferenceName(OasModelHelper.getReference(schema)));
            return createValidationExpression(resolved, definitions, quotes);
        }

        StringBuilder payload = new StringBuilder();
        if (OasModelHelper.isObjectType(schema)) {
            payload.append("{");

            if (schema.getProperties() != null) {
                for (Map.Entry<String, Schema> entry : schema.getProperties().entrySet()) {
                    if (OpenApiSteps.validateOptionalFields || isRequired(schema, entry.getKey())) {
                        payload.append("\"")
                                .append(entry.getKey())
                                .append("\": ")
                                .append(createValidationExpression(entry.getValue(), definitions, quotes))
                                .append(",");
                    }
                }
            }

            if (payload.toString().endsWith(",")) {
                payload.replace(payload.length() - 1, payload.length(), "");
            }

            payload.append("}");
        } else {
            if (quotes) {
                payload.append("\"");
            }

            payload.append(createValidationExpression(schema));

            if (quotes) {
                payload.append("\"");
            }
        }

        return payload.toString();
    }

    /**
     * Create validation expression using functions according to schema type and format.
     * @param schema
     * @return
     */
    private static String createValidationExpression(Schema schema) {
        switch (typeOf(schema)) {
            case "string":
                if (schema.getFormat() != null && schema.getFormat().equals("date")) {
                    return "@matchesDatePattern('yyyy-MM-dd')@";
                } else if (schema.getFormat() != null && schema.getFormat().equals("date-time")) {
                    return "@matchesDatePattern('yyyy-MM-dd'T'hh:mm:ss')@";
                } else if (StringUtils.hasText(schema.getPattern())) {
                    return String.format("@matches(%s)@", schema.getPattern());
                } else if (!CollectionUtils.isEmpty(schema.getEnum())) {
                    return String.format("@matches(%s)@", String.join("|", enumValues(schema)));
                } else {
                    return "@notEmpty()@";
                }
            case "number":
            case "integer":
                return "@isNumber()@";
            case "boolean":
                return "@matches(true|false)@";
            default:
                return "@ignore@";
        }
    }

    /**
     * Use test variable with given name (if present) or create random value expression using functions according to
     * schema type and format.
     * @param name
     * @param schema
     * @param context
     * @return
     */
    public static String createRandomValueExpression(String name, Schema schema, TestContext context) {
        if (context.getVariables().containsKey(name)) {
            return CitrusSettings.VARIABLE_PREFIX + name + CitrusSettings.VARIABLE_SUFFIX;
        }

        return createRandomValueExpression(schema);
    }

    /**
     * Create random value expression using functions according to schema type and format.
     * @param schema
     * @return
     */
    public static String createRandomValueExpression(Schema schema) {
        switch (typeOf(schema)) {
            case "string":
                if (schema.getFormat() != null && schema.getFormat().equals("date")) {
                    return "\"citrus:currentDate('yyyy-MM-dd')\"";
                } else if (schema.getFormat() != null && schema.getFormat().equals("date-time")) {
                    return "\"citrus:currentDate('yyyy-MM-dd'T'hh:mm:ss')\"";
                } else if (StringUtils.hasText(schema.getPattern())) {
                    return "\"citrus:randomValue(" + schema.getPattern() + ")\"";
                } else if (!CollectionUtils.isEmpty(schema.getEnum())) {
                    return "\"citrus:randomEnumValue(" + (String.join(",", enumValues(schema))) + ")\"";
                } else if (schema.getFormat() != null && schema.getFormat().equals("uuid")){
                    return "citrus:randomUUID()";
                } else {
                    return "citrus:randomString(10)";
                }
            case "number":
            case "integer":
                return "citrus:randomNumber(8)";
            case "boolean":
                return "citrus:randomEnumValue('true', 'false')";
            default:
                return "";
        }
    }

    private static String typeOf(Schema schema) {
        String type = OasModelHelper.getType(schema);
        return type != null ? type : "";
    }

    private static List<String> enumValues(Schema schema) {
        return schema.getEnum().stream().map(JsonNode::asText).collect(Collectors.toList());
    }
}
