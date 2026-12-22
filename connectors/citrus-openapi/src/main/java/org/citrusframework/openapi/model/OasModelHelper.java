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

package org.citrusframework.openapi.model;

import io.apitomy.datamodels.Library;
import io.apitomy.datamodels.models.Referenceable;
import io.apitomy.datamodels.models.Schema;
import io.apitomy.datamodels.models.openapi.OpenApiDocument;
import io.apitomy.datamodels.models.openapi.OpenApiOperation;
import io.apitomy.datamodels.models.openapi.OpenApiParameter;
import io.apitomy.datamodels.models.openapi.OpenApiParametersParent;
import io.apitomy.datamodels.models.openapi.OpenApiPathItem;
import io.apitomy.datamodels.models.openapi.OpenApiPaths;
import io.apitomy.datamodels.models.openapi.OpenApiResponse;
import io.apitomy.datamodels.models.openapi.OpenApiResponses;
import io.apitomy.datamodels.models.openapi.v2x.OpenApi2xSchema;
import io.apitomy.datamodels.models.openapi.v2x.v20.OpenApi20Document;
import io.apitomy.datamodels.models.openapi.v2x.v20.OpenApi20Operation;
import io.apitomy.datamodels.models.openapi.v2x.v20.OpenApi20Parameter;
import io.apitomy.datamodels.models.openapi.v2x.v20.OpenApi20Response;
import io.apitomy.datamodels.models.openapi.v2x.v20.OpenApi20Schema;
import io.apitomy.datamodels.models.openapi.v3x.v30.OpenApi30Document;
import io.apitomy.datamodels.models.openapi.v3x.v30.OpenApi30Operation;
import io.apitomy.datamodels.models.openapi.v3x.v30.OpenApi30Parameter;
import io.apitomy.datamodels.models.openapi.v3x.v30.OpenApi30Response;
import io.apitomy.datamodels.models.openapi.v3x.v30.OpenApi30Schema;
import jakarta.annotation.Nullable;
import org.citrusframework.openapi.model.v2.Oas20ModelHelper;
import org.citrusframework.openapi.model.v3.Oas30ModelHelper;
import org.citrusframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;

import static java.lang.String.format;
import static java.util.Collections.emptyList;
import static org.citrusframework.openapi.OpenApiConstants.TYPE_ARRAY;
import static org.citrusframework.openapi.OpenApiConstants.TYPE_OBJECT;
import static org.citrusframework.util.StringUtils.hasText;
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;
import static org.springframework.http.MediaType.TEXT_PLAIN_VALUE;

public final class OasModelHelper {

    public static final String DEFAULT = "default_";

    /**
     * List of preferred media types in the order of priority,
     * used when no specific 'Accept' header is provided to determine the default response type.
     */
    public static final List<String> DEFAULT_ACCEPTED_MEDIA_TYPES = List.of(APPLICATION_JSON_VALUE, TEXT_PLAIN_VALUE);

    private static final String HTTP_DEFAULT_RESPONSE = "default";

    private OasModelHelper() {
        // utility class
    }

    /**
     * Determines the type of the given schema. The type is not part of the common schema interface,
     * as it is specific to the OpenAPI version.
     *
     * @param schema to get the type from
     * @return the type or null if the schema has no type.
     */
    @Nullable
    public static String getType(@Nullable Schema schema) {
        if (schema instanceof OpenApi2xSchema oas2xSchema) {
            return oas2xSchema.getType();
        } else if (schema instanceof OpenApi30Schema oas30Schema) {
            return oas30Schema.getType();
        }

        return null;
    }

    /**
     * Gets the reference ($ref) of the given node.
     *
     * @param node to get the reference from
     * @return the reference or null if the node is not referenceable or has no reference.
     */
    @Nullable
    public static String getReference(@Nullable Object node) {
        if (node instanceof Referenceable referenceable) {
            return referenceable.get$ref();
        }

        return null;
    }

    public static boolean isExclusiveMaximum(@Nullable Schema schema) {
        if (schema instanceof OpenApi2xSchema oas2xSchema) {
            return Boolean.TRUE.equals(oas2xSchema.isExclusiveMaximum());
        } else if (schema instanceof OpenApi30Schema oas30Schema) {
            return Boolean.TRUE.equals(oas30Schema.isExclusiveMaximum());
        }

        return false;
    }

    public static boolean isExclusiveMinimum(@Nullable Schema schema) {
        if (schema instanceof OpenApi2xSchema oas2xSchema) {
            return Boolean.TRUE.equals(oas2xSchema.isExclusiveMinimum());
        } else if (schema instanceof OpenApi30Schema oas30Schema) {
            return Boolean.TRUE.equals(oas30Schema.isExclusiveMinimum());
        }

        return false;
    }

    /**
     * Gets the schemas of the items of an array schema. In OpenAPI 2.0 the items may be defined as single schema or as list of schemas.
     *
     * @param schema the array schema
     * @return the item schemas, empty if the schema has no items.
     */
    public static List<Schema> getItemSchemas(@Nullable Schema schema) {
        if (schema instanceof OpenApi2xSchema oas2xSchema) {
            var items = oas2xSchema.getItems();
            if (items == null) {
                return emptyList();
            } else if (items.isSchema()) {
                return List.of(items.asSchema());
            } else if (items.isSchemaList()) {
                return items.asSchemaList();
            }
        } else if (schema instanceof OpenApi30Schema oas30Schema && oas30Schema.getItems() != null) {
            return List.of(oas30Schema.getItems());
        }

        return emptyList();
    }

    /**
     * Gets the single schema of the items of an array schema.
     *
     * @param schema the array schema
     * @return the items schema or empty if the schema has no items or the items are defined by multiple schemas.
     */
    public static Optional<Schema> getItemSchema(@Nullable Schema schema) {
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
     *
     * @param operation the operation to get the parameters from
     * @return the parameters of the operation, never null.
     */
    public static List<OpenApiParameter> getParameters(@Nullable OpenApiOperation operation) {
        if (operation instanceof OpenApiParametersParent parametersParent && parametersParent.getParameters() != null) {
            return parametersParent.getParameters();
        }

        return emptyList();
    }

    /**
     * Determines if given schema is of type object.
     *
     * @param schema to check
     * @return true if given schema is an object.
     */
    public static boolean isObjectType(@Nullable Schema schema) {
        return schema != null && TYPE_OBJECT.equals(getType(schema));
    }

    /**
     * Determines if given schema is of type array.
     *
     * @param schema to check
     * @return true if given schema is an array.
     */
    public static boolean isArrayType(@Nullable Schema schema) {
        return schema != null && TYPE_ARRAY.equals(getType(schema));
    }

    /**
     * Determines if given schema is of type object array .
     *
     * @param schema to check
     * @return true if given schema is an object array.
     */
    public static boolean isObjectArrayType(@Nullable Schema schema) {
        if (!isArrayType(schema)) {
            return false;
        }

        List<Schema> items = getItemSchemas(schema);
        return !items.isEmpty() && items.stream().allMatch(OasModelHelper::isObjectType);
    }

    /**
     * Determines if given schema has a reference to another schema object.
     *
     * @param schema to check
     * @return true if given schema has a reference.
     */
    public static boolean isReferenceType(@Nullable Schema schema) {
        return schema != null && getReference(schema) != null;
    }

    public static boolean isCompositeSchema(@Nullable Schema schema) {
        return delegate(schema, Oas20ModelHelper::isCompositeSchema, Oas30ModelHelper::isCompositeSchema);
    }

    public static String getHost(OpenApiDocument openApiDoc) {
        return delegate(openApiDoc, Oas20ModelHelper::getHost, Oas30ModelHelper::getHost);
    }

    public static List<String> getSchemes(OpenApiDocument openApiDoc) {
        return delegate(openApiDoc, Oas20ModelHelper::getSchemes, Oas30ModelHelper::getSchemes);
    }

    public static Schema resolveSchema(OpenApiDocument oasDocument, Schema schema) {
        if (isReferenceType(schema)) {
            return getSchemaDefinitions(oasDocument).get(getReferenceName(getReference(schema)));
        }

        return schema;
    }

    public static String getBasePath(OpenApiDocument openApiDoc) {
        return delegate(openApiDoc, Oas20ModelHelper::getBasePath, Oas30ModelHelper::getBasePath);
    }

    public static Map<String, Schema> getSchemaDefinitions(OpenApiDocument openApiDoc) {
        return delegate(openApiDoc, Oas20ModelHelper::getSchemaDefinitions, Oas30ModelHelper::getSchemaDefinitions);
    }

    /**
     * Collects the path items by their path.
     *
     * @param paths given path items.
     * @return map of path items where the path is the key.
     */
    public static Map<String, OpenApiPathItem> getPathItems(OpenApiPaths paths) {
        if (paths == null) {
            return Map.of();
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
     *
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
     *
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

    public static Optional<OasAdapter<Schema, String>> getSchema(OpenApiOperation oasOperation, OpenApiResponse response, List<String> acceptedMediaTypes) {
        if (oasOperation instanceof OpenApi20Operation oas20Operation && response instanceof OpenApi20Response oas20Response) {
            return Oas20ModelHelper.getSchema(oas20Operation, oas20Response, acceptedMediaTypes);
        } else if (oasOperation instanceof OpenApi30Operation oas30Operation && response instanceof OpenApi30Response oas30Response) {
            return Oas30ModelHelper.getSchema(oas30Operation, oas30Response, acceptedMediaTypes);
        }
        throw new IllegalArgumentException(format("Unsupported operation response type: %s", response.getClass()));
    }

    public static Optional<OasAdapter<Schema, String>> getRandomizableSchema(OpenApiOperation oasOperation, OpenApiResponse response, String acceptedMediaTypes) {
        List<String> acceptedRandomizableMediaTypes = OasModelHelper.toAcceptedRandomizableMediaTypes(acceptedMediaTypes);

        if (oasOperation instanceof OpenApi20Operation oas20Operation && response instanceof OpenApi20Response oas20Response) {
            return Oas20ModelHelper.getSchema(oas20Operation, oas20Response, acceptedRandomizableMediaTypes);
        } else if (oasOperation instanceof OpenApi30Operation oas30Operation && response instanceof OpenApi30Response oas30Response) {
            return Oas30ModelHelper.getSchema(oas30Operation, oas30Response, acceptedRandomizableMediaTypes);
        }
        throw new IllegalArgumentException(format("Unsupported operation response type: %s", response.getClass()));
    }

    public static Optional<Schema> getParameterSchema(OpenApiParameter parameter) {
        return delegate(parameter, Oas20ModelHelper::getParameterSchema, Oas30ModelHelper::getParameterSchema);
    }

    public static Map<String, Schema> getRequiredHeaders(OpenApiDocument oasDocument, OpenApiResponse response) {
        return delegate(response, Oas20ModelHelper::getHeaders, (r) -> Oas30ModelHelper.getRequiredHeaders(OpenApi30Document.class.cast(oasDocument), r));
    }

    public static Map<String, Schema> getHeaders(OpenApiDocument oasDocument, OpenApiResponse response) {
        return delegate(response, Oas20ModelHelper::getHeaders, (r) -> Oas30ModelHelper.getHeaders(OpenApi30Document.class.cast(oasDocument), r));
    }

    public static Optional<String> getRequestContentType(OpenApiOperation operation) {
        return delegate(operation, Oas20ModelHelper::getRequestContentType, Oas30ModelHelper::getRequestContentType);
    }

    public static Optional<Schema> getRequestBodySchema(OpenApiDocument openApiDoc, OpenApiOperation operation) {
        return delegate(openApiDoc, operation, Oas20ModelHelper::getRequestBodySchema, Oas30ModelHelper::getRequestBodySchema);
    }

    public static boolean isOperationRequestBodyRequired(OpenApiDocument openApiDoc, OpenApiOperation operation) {
        return delegate(openApiDoc, operation, Oas20ModelHelper::isOperationRequestBodyRequired, Oas30ModelHelper::isOperationRequestBodyRequired);
    }

    public static Collection<String> getResponseTypes(OpenApiOperation operation, OpenApiResponse response) {
        return delegate(operation, response, Oas20ModelHelper::getResponseTypes, Oas30ModelHelper::getResponseTypes);
    }

    /**
     * Determines the appropriate random response from an OpenAPI Specification operation based on the given status code.
     * If a status code is specified, return the response for the specified status code. May be empty.
     * <p>
     * If no exact match is found:
     * <ul>
     *     <li>Fallback 1: Returns the 'default_' response if it exists.</li>
     *     <li>Fallback 2: Returns the first response object related to a 2xx status code that contains an acceptable schema for random message generation.</li>
     *     <li>Fallback 3: Returns the first response object related to a 2xx status code even without a schema. This is for operations that simply do not return anything else than a status code.</li>
     *     <li>Fallback 4: Returns the first response in the list of responses, no matter which schema.</li>
     * </ul>
     * <p>
     * Note that for Fallback 3 and 4, it is very likely, that there is no schema specified. It is expected, that an empty response is a viable response in these cases.
     *
     * @param openApiDoc The OpenAPI document containing the API specifications.
     * @param operation  The OAS operation for which to determine the response.
     * @param statusCode The specific status code to match against responses, or {@code null} to search for any acceptable response.
     * @param accept     The mediatype accepted by the request
     * @return An {@link Optional} containing the resolved {@link OpenApiResponse} if found, or {@link Optional#empty()} otherwise.
     */
    public static Optional<OpenApiResponse> getResponseForRandomGeneration(OpenApiDocument openApiDoc, OpenApiOperation operation, @Nullable String statusCode, @Nullable String accept) {
        if (operation.getResponses() == null || isEmptyResponses(operation.getResponses())) {
            return Optional.empty();
        }

        // Resolve all references
        Map<String, OpenApiResponse> responseMap = OasModelHelper.resolveResponses(openApiDoc,
                operation.getResponses());

        // For a given status code, do not fall back
        if (StringUtils.isNotEmpty(statusCode)) {
            return Optional.ofNullable(responseMap.get(statusCode));
        }

        // Fallback 1: Pick the default if it exists
        Optional<OpenApiResponse> response = Optional.ofNullable(responseMap.get(DEFAULT));

        if (response.isEmpty()) {
            // Fallback 2: Pick the response object related to the first 2xx, providing an accepted schema

            // Only accept responses that provide a schema for which we can actually provide a random message.
            // That is json and plain/text. We prefer json.
            List<String> acceptedMediaTypesForRandomGeneration = toAcceptedRandomizableMediaTypes(accept);

            Predicate<OpenApiResponse> acceptableResponseWithRandomizableSchema = resp -> getSchema(operation, resp, acceptedMediaTypesForRandomGeneration).isPresent();
            response = responseMap.entrySet().stream()
                    .filter(entry -> !DEFAULT.equals(entry.getKey()) && entry.getKey().startsWith("2"))
                    .map(Map.Entry::getValue)
                    .filter(acceptableResponseWithRandomizableSchema)
                    .findFirst();
        }

        if (response.isEmpty()) {
            // Fallback 3: Pick the response object related to the first 2xx (even without schema)
            response = responseMap.entrySet().stream()
                    .filter(entry -> !DEFAULT.equals(entry.getKey()) && entry.getKey().startsWith("2"))
                    .map(Map.Entry::getValue)
                    .findFirst();
        }

        if (response.isEmpty()) {
            // Fallback 4: Pick the first response no matter which schema
            response = getStatusCodes(operation.getResponses()).stream()
                    .map(responseMap::get)
                    .filter(Objects::nonNull)
                    .findFirst();
        }

        return response;
    }

    private static boolean isEmptyResponses(OpenApiResponses responses) {
        return getStatusCodes(responses).isEmpty() && responses.getDefault() == null;
    }

    /**
     * Gets the status codes of all responses, excluding the default response.
     */
    private static List<String> getStatusCodes(OpenApiResponses responses) {
        return responses.getItemNames().stream()
                .filter(name -> !HTTP_DEFAULT_RESPONSE.equals(name))
                .toList();
    }

    /**
     * Delegate method to version specific model helpers for Open API v2 or v3.
     *
     * @param openApiDoc    the open api document either v2 or v3
     * @param oas20Function function to apply in case of v2
     * @param oas30Function function to apply in case of v3
     * @param <T>           generic return value
     * @return
     */
    private static <T> T delegate(OpenApiDocument openApiDoc, Function<OpenApi20Document, T> oas20Function, Function<OpenApi30Document, T> oas30Function) {
        if (isOas20(openApiDoc)) {
            return oas20Function.apply((OpenApi20Document) openApiDoc);
        } else if (isOas30(openApiDoc)) {
            return oas30Function.apply((OpenApi30Document) openApiDoc);
        }

        throw new IllegalArgumentException(format("Unsupported Open API document type: %s", openApiDoc.getClass()));
    }

    /**
     * Delegate method to version specific model helpers for Open API v2 or v3.
     *
     * @param response
     * @param oas20Function function to apply in case of v2
     * @param oas30Function function to apply in case of v3
     * @param <T>           generic return value
     * @return
     */
    private static <T> T delegate(OpenApiResponse response, Function<OpenApi20Response, T> oas20Function, Function<OpenApi30Response, T> oas30Function) {
        if (response instanceof OpenApi20Response oas20Response) {
            return oas20Function.apply(oas20Response);
        } else if (response instanceof OpenApi30Response oas30Response) {
            return oas30Function.apply(oas30Response);
        }

        throw new IllegalArgumentException(format("Unsupported operation response type: %s", response.getClass()));
    }

    /**
     * Delegate method to version specific model helpers for Open API v2 or v3.
     *
     * @param response
     * @param oas20Function function to apply in case of v2
     * @param oas30Function function to apply in case of v3
     * @param <T>           generic return value
     * @return
     */
    private static <T> T delegate(OpenApiOperation operation, OpenApiResponse response, BiFunction<OpenApi20Operation, OpenApi20Response, T> oas20Function, BiFunction<OpenApi30Operation, OpenApi30Response, T> oas30Function) {
        if (operation instanceof OpenApi20Operation oas20Operation && response instanceof OpenApi20Response oas20Response) {
            return oas20Function.apply(oas20Operation, oas20Response);
        } else if (operation instanceof OpenApi30Operation oas30Operation && response instanceof OpenApi30Response oas30Response) {
            return oas30Function.apply(oas30Operation, oas30Response);
        }

        throw new IllegalArgumentException(format("Unsupported operation response type: %s", response.getClass()));
    }

    /**
     * Delegate method to version specific model helpers for Open API v2 or v3.
     *
     * @param parameter
     * @param oas20Function function to apply in case of v2
     * @param oas30Function function to apply in case of v3
     * @param <T>           generic return value
     * @return
     */
    private static <T> T delegate(OpenApiParameter parameter, Function<OpenApi20Parameter, T> oas20Function, Function<OpenApi30Parameter, T> oas30Function) {
        if (parameter instanceof OpenApi20Parameter oas20Parameter) {
            return oas20Function.apply(oas20Parameter);
        } else if (parameter instanceof OpenApi30Parameter oas30Parameter) {
            return oas30Function.apply(oas30Parameter);
        }

        throw new IllegalArgumentException(format("Unsupported operation parameter type: %s", parameter.getClass()));
    }

    /**
     * Delegate method to version specific model helpers for Open API v2 or v3.
     *
     * @param schema
     * @param oas20Function function to apply in case of v2
     * @param oas30Function function to apply in case of v3
     * @param <T>           generic return value
     * @return
     */
    private static <T> T delegate(Schema schema, Function<OpenApi20Schema, T> oas20Function, Function<OpenApi30Schema, T> oas30Function) {
        if (schema == null) {
            return oas30Function.apply(null);
        }

        if (schema instanceof OpenApi20Schema oas20Schema) {
            return oas20Function.apply(oas20Schema);
        } else if (schema instanceof OpenApi30Schema oas30Schema) {
            return oas30Function.apply(oas30Schema);
        }

        throw new IllegalArgumentException(format("Unsupported operation parameter type: %s", schema.getClass()));
    }

    /**
     * Delegate method to version specific model helpers for Open API v2 or v3.
     *
     * @param operation
     * @param oas20Function function to apply in case of v2
     * @param oas30Function function to apply in case of v3
     * @param <T>           generic return value
     * @return
     */
    private static <T> T delegate(OpenApiOperation operation, Function<OpenApi20Operation, T> oas20Function, Function<OpenApi30Operation, T> oas30Function) {
        if (operation instanceof OpenApi20Operation oas20Operation) {
            return oas20Function.apply(oas20Operation);
        } else if (operation instanceof OpenApi30Operation oas30Operation) {
            return oas30Function.apply(oas30Operation);
        }

        throw new IllegalArgumentException(format("Unsupported operation type: %s", operation.getClass()));
    }

    /**
     * Delegate method to version specific model helpers for Open API v2 or v3.
     *
     * @param openApiDoc
     * @param operation
     * @param oas20Function function to apply in case of v2
     * @param oas30Function function to apply in case of v3
     * @param <T>           generic return value
     * @return
     */
    private static <T> T delegate(OpenApiDocument openApiDoc, OpenApiOperation operation, BiFunction<OpenApi20Document, OpenApi20Operation, T> oas20Function, BiFunction<OpenApi30Document, OpenApi30Operation, T> oas30Function) {
        if (isOas20(openApiDoc)) {
            return oas20Function.apply((OpenApi20Document) openApiDoc, (OpenApi20Operation) operation);
        } else if (isOas30(openApiDoc)) {
            return oas30Function.apply((OpenApi30Document) openApiDoc, (OpenApi30Operation) operation);
        }

        throw new IllegalArgumentException(format("Unsupported Open API document type: %s", openApiDoc.getClass()));
    }

    private static boolean isOas30(OpenApiDocument openApiDoc) {
        return OpenApiVersion.fromDocumentType(openApiDoc).equals(OpenApiVersion.V3);
    }

    private static boolean isOas20(OpenApiDocument openApiDoc) {
        return OpenApiVersion.fromDocumentType(openApiDoc).equals(OpenApiVersion.V2);
    }

    /**
     * Resolves all responses in the given {@link OpenApiResponses} instance.
     *
     * <p>
     * This method iterates over the responses contained in the {@link OpenApiResponses} object. If a response has a reference
     * (indicated by a non-null {@code $ref} field), it resolves the reference and adds the resolved response to the result map.
     * Non-referenced responses are added to the result map as-is. The resulting map includes the default response under
     * the key {@link OasModelHelper#DEFAULT}, if it exists.
     * </p>
     *
     * @param responses the {@link OpenApiResponses} instance containing the responses to be resolved.
     * @return a {@link Map} of {@link OpenApiResponse} instances by status code, where all references have been resolved.
     */
    private static Map<String, OpenApiResponse> resolveResponses(OpenApiDocument openApiDoc, OpenApiResponses responses) {
        Function<String, OpenApiResponse> responseResolver = getResponseResolver(openApiDoc);

        Map<String, OpenApiResponse> responseMap = new HashMap<>();
        for (String statusCode : getStatusCodes(responses)) {
            OpenApiResponse response = responses.getItem(statusCode);
            String reference = getReference(response);
            if (reference != null) {
                OpenApiResponse resolved = responseResolver.apply(getReferenceName(reference));
                if (resolved != null) {
                    // Note that we need to use the statusCode of the ref, as the referenced does not know about it.
                    responseMap.put(statusCode, resolved);
                }
            } else {
                responseMap.put(statusCode, response);
            }
        }

        OpenApiResponse defaultResponse = responses.getDefault();
        if (defaultResponse != null) {
            String reference = getReference(defaultResponse);
            if (reference != null) {
                OpenApiResponse resolved = responseResolver.apply(reference);
                if (resolved != null) {
                    responseMap.put(DEFAULT, resolved);
                }
            } else {
                responseMap.put(DEFAULT, defaultResponse);
            }
        }

        return responseMap;
    }

    private static Function<String, OpenApiResponse> getResponseResolver(OpenApiDocument openApiDoc) {
        return delegate(openApiDoc,
                doc -> (responseRef -> doc.getResponses() != null ? doc.getResponses().getItem(OasModelHelper.getReferenceName(responseRef)) : null),
                doc -> (responseRef -> doc.getComponents() != null && doc.getComponents().getResponses() != null ? doc.getComponents().getResponses().get(OasModelHelper.getReferenceName(responseRef)) : null));
    }

    /**
     * Traverses the OAS document and applies the given visitor to each OAS operation found.
     * This method uses the provided {@link OasOperationVisitor} to process each operation within the paths of the OAS document.
     *
     * @param oasDocument the OAS document to traverse
     * @param visitor     the visitor to apply to each OAS operation
     */
    public static void visitOasOperations(OpenApiDocument oasDocument, OasOperationVisitor visitor) {
        if (oasDocument == null || visitor == null || oasDocument.getPaths() == null) {
            return;
        }

        getPathItems(oasDocument.getPaths()).forEach((path, pathItem) -> {
            if (StringUtils.isEmpty(path) || pathItem == null) {
                return;
            }

            getOperationMap(pathItem).forEach((method, operation) -> visitor.visit(path, method, operation));
        });
    }

    /**
     * Resolves and normalizes a list of accepted media types. If the input list is null,
     * returns null. Otherwise, splits each media type string by comma, trims whitespace,
     * and collects them into a list of normalized types.
     *
     * @param acceptedMediaTypes List of accepted media types, may be null.
     * @return Normalized list of media types, or null if input is null.
     */
    public static List<String> resolveAllTypes(@Nullable List<String> acceptedMediaTypes) {
        if (acceptedMediaTypes == null) {
            return emptyList();
        }

        return acceptedMediaTypes.stream()
                .flatMap(types -> Arrays.stream(types.split(","))).map(String::trim).toList();
    }

    /**
     * Converts an OpenAPI document into a JSON string representation.
     * <p>
     *
     * @param openApiDoc the OpenAPI document to be converted to JSON. It must be of type {@link OpenApi20Document}
     *                   or {@link OpenApi30Document}.
     * @return the JSON string representation of the OpenAPI document.
     * @throws IllegalArgumentException if the provided OpenAPI document is neither an instance of {@link OpenApi20Document}
     *                                  nor {@link OpenApi30Document}.
     */
    public static String toJson(OpenApiDocument openApiDoc) {
        if (openApiDoc instanceof OpenApi20Document || openApiDoc instanceof OpenApi30Document) {
            return Library.writeDocumentToJSONString(openApiDoc);
        }

        throw new IllegalArgumentException(format("Unsupported Open API document type: %s", openApiDoc.getClass()));
    }

    /**
     * Converts the given accept header value into a list of accepted media types
     * that can be used for randomizable content generation.
     *
     * <p>If the accept header is non-empty, the method resolves and filters
     * the media types to include only those that contain "json" or "text/plain", as these are the
     * only ones we can generate randomly. If the accept header is empty or null, it defaults to a
     * predefined list of accepted media types.
     *
     * @param accept the value of the accept header, specifying preferred media types
     * @return a list of media types suitable for randomizable content generation
     */
    public static List<String> toAcceptedRandomizableMediaTypes(String accept) {
        List<String> acceptedMediaTypesForRandomGeneration = new ArrayList<>();
        if (hasText(accept)) {
            List<String> acceptedMediaTypes = OasModelHelper.resolveAllTypes(List.of(accept));
            acceptedMediaTypes.stream().filter(mediaType -> hasText(mediaType) && mediaType.contains("json")).forEach(acceptedMediaTypesForRandomGeneration::add);
            acceptedMediaTypes.stream().filter(mediaType -> hasText(mediaType) && mediaType.contains("text/plain")).forEach(acceptedMediaTypesForRandomGeneration::add);
        } else {
            acceptedMediaTypesForRandomGeneration.addAll(DEFAULT_ACCEPTED_MEDIA_TYPES);
        }
        return acceptedMediaTypesForRandomGeneration;
    }

}
