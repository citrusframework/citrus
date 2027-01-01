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

package org.citrusframework.cucumber.steps.openapi.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Function;

import io.apitomy.datamodels.models.Referenceable;
import io.apitomy.datamodels.models.Schema;
import io.apitomy.datamodels.models.openapi.OpenApiDocument;
import io.apitomy.datamodels.models.openapi.OpenApiOperation;
import io.apitomy.datamodels.models.openapi.OpenApiParameter;
import io.apitomy.datamodels.models.openapi.OpenApiParametersParent;
import io.apitomy.datamodels.models.openapi.OpenApiPathItem;
import io.apitomy.datamodels.models.openapi.OpenApiPaths;
import io.apitomy.datamodels.models.openapi.OpenApiResponse;
import io.apitomy.datamodels.models.openapi.v2x.OpenApi2xSchema;
import io.apitomy.datamodels.models.openapi.v2x.v20.OpenApi20Document;
import io.apitomy.datamodels.models.openapi.v2x.v20.OpenApi20Operation;
import io.apitomy.datamodels.models.openapi.v2x.v20.OpenApi20Parameter;
import io.apitomy.datamodels.models.openapi.v2x.v20.OpenApi20Response;
import io.apitomy.datamodels.models.openapi.v3x.v30.OpenApi30Document;
import io.apitomy.datamodels.models.openapi.v3x.v30.OpenApi30Operation;
import io.apitomy.datamodels.models.openapi.v3x.v30.OpenApi30Parameter;
import io.apitomy.datamodels.models.openapi.v3x.v30.OpenApi30Response;
import io.apitomy.datamodels.models.openapi.v3x.v30.OpenApi30Schema;
import org.citrusframework.cucumber.steps.openapi.model.v2.Oas20ModelHelper;
import org.citrusframework.cucumber.steps.openapi.model.v3.Oas30ModelHelper;

public final class OasModelHelper {

    private OasModelHelper() {
        // utility class
    }

    /**
     * Determines the type of the given schema. The type is not part of the common schema interface,
     * as it is specific to the OpenAPI version.
     * @param schema to get the type from
     * @return the type or null if the schema has no type.
     */
    public static String getType(Schema schema) {
        if (schema instanceof OpenApi2xSchema oas2xSchema) {
            return oas2xSchema.getType();
        } else if (schema instanceof OpenApi30Schema oas30Schema) {
            return oas30Schema.getType();
        }

        return null;
    }

    /**
     * Gets the reference ($ref) of the given node.
     * @param node to get the reference from
     * @return the reference or null if the node is not referenceable or has no reference.
     */
    public static String getReference(Object node) {
        if (node instanceof Referenceable referenceable) {
            return referenceable.get$ref();
        }

        return null;
    }

    /**
     * Gets the single schema of the items of an array schema.
     * @param schema the array schema
     * @return the items schema or empty if the schema has no (single) items schema.
     */
    public static Optional<Schema> getItemSchema(Schema schema) {
        if (schema instanceof OpenApi2xSchema oas2xSchema) {
            var items = oas2xSchema.getItems();
            return items != null && items.isSchema() ? Optional.of(items.asSchema()) : Optional.empty();
        } else if (schema instanceof OpenApi30Schema oas30Schema) {
            return Optional.ofNullable(oas30Schema.getItems());
        }

        return Optional.empty();
    }

    /**
     * Gets the parameters of the given operation.
     * @param operation to get the parameters from
     * @return the parameters, never null.
     */
    public static List<OpenApiParameter> getParameters(OpenApiOperation operation) {
        if (operation instanceof OpenApiParametersParent parametersParent && parametersParent.getParameters() != null) {
            return parametersParent.getParameters();
        }

        return Collections.emptyList();
    }

    /**
     * Gets the schema of the given parameter. For OpenAPI 2.x parameters other than body parameters the schema is
     * derived from the parameter properties.
     * @param parameter the parameter
     * @return the parameter schema.
     */
    public static Optional<Schema> getParameterSchema(OpenApiParameter parameter) {
        if (parameter instanceof OpenApi20Parameter oas20Parameter) {
            return Oas20ModelHelper.getParameterSchema(oas20Parameter);
        } else if (parameter instanceof OpenApi30Parameter oas30Parameter) {
            return Optional.ofNullable(oas30Parameter.getSchema());
        }

        return Optional.empty();
    }

    /**
     * Determines if given schema is of type object.
     * @param schema to check
     * @return true if given schema is an object.
     */
    public static boolean isObjectType(Schema schema) {
        return "object".equals(getType(schema));
    }

    /**
     * Determines if given schema is of type array.
     * @param schema to check
     * @return true if given schema is an array.
     */
    public static boolean isArrayType(Schema schema) {
        return "array".equals(getType(schema));
    }

    /**
     * Determines if given schema has a reference to another schema object.
     * @param schema to check
     * @return true if given schema has a reference.
     */
    public static boolean isReferenceType(Schema schema) {
        return getReference(schema) != null;
    }

    public static String getHost(OpenApiDocument openApiDoc) {
        return delegate(openApiDoc, Oas20ModelHelper::getHost, Oas30ModelHelper::getHost);
    }

    public static List<String> getSchemes(OpenApiDocument openApiDoc) {
        return delegate(openApiDoc, Oas20ModelHelper::getSchemes, Oas30ModelHelper::getSchemes);
    }

    public static String getBasePath(OpenApiDocument openApiDoc) {
        return delegate(openApiDoc, Oas20ModelHelper::getBasePath, Oas30ModelHelper::getBasePath);
    }

    public static Map<String, Schema> getSchemaDefinitions(OpenApiDocument openApiDoc) {
        return delegate(openApiDoc, Oas20ModelHelper::getSchemaDefinitions, Oas30ModelHelper::getSchemaDefinitions);
    }

    /**
     * Collects the path items by their path.
     * @param paths given path items.
     * @return map of path items where the path is the key.
     */
    public static Map<String, OpenApiPathItem> getPathItems(OpenApiPaths paths) {
        if (paths == null) {
            return Collections.emptyMap();
        }

        Map<String, OpenApiPathItem> pathItems = new LinkedHashMap<>();
        for (String path : paths.getItemNames()) {
            pathItems.put(path, paths.getItem(path));
        }

        return pathItems;
    }

    /**
     * Construct map of all specified operations for given path item. Only non-null operations are added to the
     * map where the key is the http method name.
     * @param pathItem path holding operations.
     * @return map of operations on the given path where Http method name is the key.
     */
    public static Map<String, OpenApiOperation> getOperationMap(OpenApiPathItem pathItem) {
        Map<String, OpenApiOperation> operations = new LinkedHashMap<>();

        if (pathItem.getGet() != null) {
            operations.put("get", pathItem.getGet());
        }

        if (pathItem.getPut() != null) {
            operations.put("put", pathItem.getPut());
        }

        if (pathItem.getPost() != null) {
            operations.put("post", pathItem.getPost());
        }

        if (pathItem.getDelete() != null) {
            operations.put("delete", pathItem.getDelete());
        }

        if (pathItem.getOptions() != null) {
            operations.put("options", pathItem.getOptions());
        }

        if (pathItem.getHead() != null) {
            operations.put("head", pathItem.getHead());
        }

        if (pathItem.getPatch() != null) {
            operations.put("patch", pathItem.getPatch());
        }

        return operations;
    }

    /**
     * Get pure name from reference path. Usually reference definitions start with '#/definitions/' for OpenAPI 2.x and
     * '#/components/schemas/' for OpenAPI 3.x and this method removes the basic reference path part and just returns the
     * reference object name.
     * @param reference path expression.
     * @return the name of the reference object.
     */
    public static String getReferenceName(String reference) {
        if (reference != null) {
            return reference.replaceAll("^.*/", "");
        }

        return null;
    }

    public static Optional<Schema> getSchema(OpenApiResponse response) {
        return delegate(response, Oas20ModelHelper::getSchema, Oas30ModelHelper::getSchema);
    }

    public static Map<String, Schema> getRequiredHeaders(OpenApiResponse response) {
        return delegate(response, Oas20ModelHelper::getHeaders, Oas30ModelHelper::getRequiredHeaders);
    }

    public static Map<String, Schema> getHeaders(OpenApiResponse response) {
        return delegate(response, Oas20ModelHelper::getHeaders, Oas30ModelHelper::getHeaders);
    }

    public static Optional<String> getRequestContentType(OpenApiOperation operation) {
        return delegate(operation, Oas20ModelHelper::getRequestContentType, Oas30ModelHelper::getRequestContentType);
    }

    public static Optional<Schema> getRequestBodySchema(OpenApiDocument openApiDoc, OpenApiOperation operation) {
        return delegate(openApiDoc, operation, Oas20ModelHelper::getRequestBodySchema, Oas30ModelHelper::getRequestBodySchema);
    }

    public static Optional<String> getResponseContentType(OpenApiDocument openApiDoc, OpenApiOperation operation) {
        return delegate(openApiDoc, operation, Oas20ModelHelper::getResponseContentType, Oas30ModelHelper::getResponseContentType);
    }

    /**
     * Delegate method to version specific model helpers for Open API v2 or v3.
     * @param openApiDoc the open api document either v2 or v3
     * @param oas20Function function to apply in case of v2
     * @param oas30Function function to apply in case of v3
     * @param <T> generic return value
     * @return
     */
    private static <T> T delegate(OpenApiDocument openApiDoc, Function<OpenApi20Document, T> oas20Function, Function<OpenApi30Document, T> oas30Function) {
        if (isOas20(openApiDoc)) {
            return oas20Function.apply((OpenApi20Document) openApiDoc);
        } else if (isOas30(openApiDoc)) {
            return oas30Function.apply((OpenApi30Document) openApiDoc);
        }

        throw new IllegalArgumentException(String.format("Unsupported Open API document type: %s", openApiDoc.getClass()));
    }

    /**
     * Delegate method to version specific model helpers for Open API v2 or v3.
     * @param response
     * @param oas20Function function to apply in case of v2
     * @param oas30Function function to apply in case of v3
     * @param <T> generic return value
     * @return
     */
    private static <T> T delegate(OpenApiResponse response, Function<OpenApi20Response, T> oas20Function, Function<OpenApi30Response, T> oas30Function) {
        if (response instanceof OpenApi20Response) {
            return oas20Function.apply((OpenApi20Response) response);
        } else if (response instanceof OpenApi30Response) {
            return oas30Function.apply((OpenApi30Response) response);
        }

        throw new IllegalArgumentException(String.format("Unsupported operation response type: %s", response.getClass()));
    }

    /**
     * Delegate method to version specific model helpers for Open API v2 or v3.
     * @param operation
     * @param oas20Function function to apply in case of v2
     * @param oas30Function function to apply in case of v3
     * @param <T> generic return value
     * @return
     */
    private static <T> T delegate(OpenApiOperation operation, Function<OpenApi20Operation, T> oas20Function, Function<OpenApi30Operation, T> oas30Function) {
        if (operation instanceof OpenApi20Operation) {
            return oas20Function.apply((OpenApi20Operation) operation);
        } else if (operation instanceof OpenApi30Operation) {
            return oas30Function.apply((OpenApi30Operation) operation);
        }

        throw new IllegalArgumentException(String.format("Unsupported operation type: %s", operation.getClass()));
    }

    /**
     * Delegate method to version specific model helpers for Open API v2 or v3.
     * @param operation
     * @param oas20Function function to apply in case of v2
     * @param oas30Function function to apply in case of v3
     * @param <T> generic return value
     * @return
     */
    private static <T> T delegate(OpenApiDocument openApiDoc, OpenApiOperation operation, BiFunction<OpenApi20Document, OpenApi20Operation, T> oas20Function, BiFunction<OpenApi30Document, OpenApi30Operation, T> oas30Function) {
        if (isOas20(openApiDoc)) {
            return oas20Function.apply((OpenApi20Document) openApiDoc, (OpenApi20Operation) operation);
        } else if (isOas30(openApiDoc)) {
            return oas30Function.apply((OpenApi30Document) openApiDoc, (OpenApi30Operation) operation);
        }

        throw new IllegalArgumentException(String.format("Unsupported Open API document type: %s", openApiDoc.getClass()));
    }

    private static boolean isOas30(OpenApiDocument openApiDoc) {
        return OpenApiVersion.fromDocumentType(openApiDoc).equals(OpenApiVersion.V3);
    }

    private static boolean isOas20(OpenApiDocument openApiDoc) {
        return OpenApiVersion.fromDocumentType(openApiDoc).equals(OpenApiVersion.V2);
    }
}
