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

package org.citrusframework.openapi;

import java.io.File;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URL;
import java.net.URLDecoder;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import com.fasterxml.jackson.databind.JsonNode;
import io.apitomy.datamodels.models.Info;
import io.apitomy.datamodels.models.openapi.OpenApiDocument;
import io.apitomy.datamodels.models.openapi.OpenApiOperation;
import io.apitomy.datamodels.models.openapi.v2x.v20.OpenApi20Info;
import io.apitomy.datamodels.models.openapi.v3x.v30.OpenApi30Info;
import org.apache.commons.codec.digest.DigestUtils;
import org.citrusframework.api.openapi.AutoFillType;
import org.citrusframework.api.openapi.Specification;
import org.citrusframework.context.TestContext;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.http.client.HttpClient;
import org.citrusframework.openapi.model.OasModelHelper;
import org.citrusframework.openapi.model.OperationPathAdapter;
import org.citrusframework.openapi.util.OpenApiUtils;
import org.citrusframework.openapi.validation.OpenApiValidationContext;
import org.citrusframework.openapi.validation.OpenApiValidationContextLoader;
import org.citrusframework.openapi.validation.OpenApiValidationPolicy;
import org.citrusframework.spi.Resource;
import org.citrusframework.spi.Resources;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import static java.lang.String.format;
import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.Collections.emptySet;
import static java.util.Collections.singletonList;
import static java.util.Collections.synchronizedSet;
import static org.citrusframework.openapi.OpenApiSettings.getResponseAutoFillRandomValues;
import static org.citrusframework.openapi.model.OasModelHelper.getBasePath;
import static org.citrusframework.util.StringUtils.appendSegmentToUrlPath;
import static org.citrusframework.util.StringUtils.hasText;
import static org.citrusframework.util.StringUtils.isEmpty;

/**
 * The OpenApiSpecification class is responsible for handling the loading and processing of OpenAPI
 * specification documents from various sources, such as URLs or local files. It supports the
 * extraction and usage of key information from these documents, facilitating the interaction with
 * OpenAPI-compliant APIs.
 * <p>
 * The class maintains a set of aliases derived from the OpenAPI document's information. These
 * aliases typically include the title of the API and its version, providing easy reference and
 * identification. For example, if the OpenAPI document's title is "Sample API" and its version is
 * "1.0", the aliases set will include "Sample API" and "Sample API/1.0".
 * <p>
 * Users are responsible for ensuring that the sources provided to this class have unique aliases,
 * or at least use the correct alias. If the same API is registered with different versions, all
 * versions will likely share the same title alias but can be distinguished by the version alias
 * (e.g., "Sample API/1.0" and "Sample API/2.0"). This distinction is crucial to avoid conflicts and
 * ensure the correct identification and reference of each OpenAPI specification. Also note, that
 * aliases may be added manually or programmatically by
 * {@link OpenApiSpecification#addAlias(String)}.
 */
public class OpenApiSpecification implements Specification {

    private static final Logger logger = LoggerFactory.getLogger(OpenApiSpecification.class);

    private static final String HTTPS = "https";
    private static final String HTTP = "http";

    /**
     * A unique identifier (UID) for this specification at runtime. The UID is generated based on
     * the SHA of the OpenAPI document combined with the full context path to which the API is
     * attached.
     *
     * @see OpenApiSpecification#determineUid for detailed information on how the UID is generated.
     */
    private String uid;

    private final Set<String> aliases = synchronizedSet(new HashSet<>());

    /**
     * Maps the keys of an operation to OperationPathAdapters. Two different keys may be
     * available for each operation. Refer to
     * {@link org.citrusframework.openapi.OpenApiSpecification#storeOperationPathAdapter} for more
     * details.
     */
    private final Map<String, OperationPathAdapter> operationKeyToOperationPathAdapter = new ConcurrentHashMap<>();

    /**
     * Stores the unique identifier (uniqueId) of an operation, derived from its HTTP method and
     * path. This identifier can always be determined and is therefore safe to use, even for
     * operations without an optional operationId defined.
     */
    private final Map<OpenApiOperation, String> operationToUniqueId = new ConcurrentHashMap<>();

    /**
     * URL to load the OpenAPI specification
     */
    private String specUrl;
    private String httpClient;
    private String requestUrl;

    /**
     * Flag indicating whether the base path should be excluded when constructing the complete
     * operation path.
     * <p>
     * If set to {@code true}, the base path will be omitted from the final URL path construction.
     * This allows for more flexible path handling where the base path is not required.
     * </p>
     *
     * @see #getFullPath(String) for the method affected by this flag
     */
    private boolean neglectBasePath = OpenApiSettings.isNeglectBasePathEnabled();

    /**
     * The optional root context path to which the OpenAPI is hooked.
     * <p>
     * This path is prepended to the base path specified in the OpenAPI configuration. If no root
     * context path is specified, only the base path and additional segments are used when
     * constructing the complete URL path.
     * </p>
     *
     * @see #neglectBasePath for information on excluding the base path
     * @see #getFullPath(String) for how this path is used in constructing the full operation
     * path
     */
    private String rootContextPath;

    private OpenApiDocument openApiDoc;
    private OpenApiValidationContext openApiValidationContext;

    /**
     * Generate optional attributes when generating random schema objects.
     */
    private boolean generateOptionalFields = OpenApiSettings.isGenerateOptionalFieldsEnabled();

    /**
     * Autofill parameters and body of request with random data.
     */
    private AutoFillType requestAutoFill = OpenApiSettings.getRequestAutoFillRandomValues();

    /**
     * Autofill parameters and body of response with random data.
     */
    private AutoFillType responseAutoFill = getResponseAutoFillRandomValues();

    /**
     * Flag to indicate, whether request validation is enabled on api level. Api level overrules
     * global level and may be overruled by request level.
     */

    private boolean apiRequestValidationEnabled = OpenApiSettings.isRequestValidationEnabled();

    /**
     * Flag to indicate, whether response validation is enabled on api level. Api level overrules
     * global level and may be overruled by request level.
     */
    private boolean apiResponseValidationEnabled = OpenApiSettings.isResponseValidationEnabled();

    /**
     * The policy that determines how OpenAPI validation errors are handled.
     */
    private final OpenApiValidationPolicy openApiValidationPolicy;

    public OpenApiSpecification() {
        this(OpenApiSettings.getOpenApiValidationPolicy());
    }

    public OpenApiSpecification(OpenApiValidationPolicy openApiValidationPolicy) {
        this.openApiValidationPolicy = openApiValidationPolicy;
    }

    /**
     * Creates an OpenAPI specification instance from the given URL applying the default validation
     * policy.
     *
     * @param specUrl the URL pointing to the OpenAPI specification to load
     * @return an OpenApiSpecification instance populated with the document and validation context
     */
    public static OpenApiSpecification from(String specUrl) {
        return from(specUrl, OpenApiSettings.getOpenApiValidationPolicy());
    }

    /**
     * Creates an OpenAPI specification instance from the given url string.
     *
     * @param specUrl                 the URL pointing to the OpenAPI specification to load
     * @param openApiValidationPolicy the validation policy to apply to the loaded OpenApi
     * @return an OpenApiSpecification instance populated with the document and validation context
     */
    public static OpenApiSpecification from(String specUrl,
        OpenApiValidationPolicy openApiValidationPolicy) {
        OpenApiSpecification specification = new OpenApiSpecification(openApiValidationPolicy);
        specification.setSpecUrl(specUrl);

        try {
            determineUrlAlias(URI.create(specUrl).toURL()).ifPresent(specification::addAlias);
        } catch (IllegalArgumentException | MalformedURLException e) {
            // Ignore;
        }

        return specification;
    }

    /**
     * Creates an OpenAPI specification instance from the given URL applying the default validation
     * policy.
     *
     * @param specUrl the URL pointing to the OpenAPI specification to load
     * @return an OpenApiSpecification instance populated with the document and validation context
     */
    public static OpenApiSpecification from(URL specUrl) {
        return from(specUrl, OpenApiSettings.getOpenApiValidationPolicy());
    }

    /**
     * Creates an OpenAPI specification instance from the given URL.
     *
     * @param specUrl                 the URL pointing to the OpenAPI specification to load
     * @param openApiValidationPolicy the validation policy to apply to the loaded OpenApi
     * @return an OpenApiSpecification instance populated with the document and validation context
     */
    public static OpenApiSpecification from(URL specUrl,
        OpenApiValidationPolicy openApiValidationPolicy) {
        OpenApiSpecification specification = new OpenApiSpecification(openApiValidationPolicy);
        String rawSpec;
        if (specUrl.getProtocol().startsWith(HTTPS)) {
            rawSpec = OpenApiResourceLoader.rawFromSecuredWebResource(specUrl);
        } else {
            rawSpec = OpenApiResourceLoader.rawFromWebResource(specUrl);
        }
        OpenApiDocument openApiDoc = OpenApiResourceLoader.fromString(rawSpec);

        specification.setOpenApiValidationContext(
            OpenApiValidationContextLoader.fromSpec(rawSpec, openApiValidationPolicy));

        determineUrlAlias(specUrl).ifPresent(specification::addAlias);

        specification.setSpecUrl(specUrl.toString());
        specification.initPathLookups();
        specification.setOpenApiDoc(openApiDoc);
        specification.setRequestUrl(
            format("%s://%s%s%s", specUrl.getProtocol(), specUrl.getHost(),
                specUrl.getPort() > 0 ? ":" + specUrl.getPort() : "",
                specification.rootContextPath));

        return specification;
    }

    /**
     * Creates an OpenAPI specification instance from the specified resource, applying the default
     * validation strategy.
     *
     * @param resource the file resource containing the OpenAPI specification to load
     * @return an OpenApiSpecification instance populated with the document and validation context
     */
    public static OpenApiSpecification from(Resource resource) {
        return from(resource, OpenApiSettings.getOpenApiValidationPolicy());
    }

    /**
     * Creates an OpenAPI specification instance from the specified resource.
     *
     * @param resource                the file resource containing the OpenAPI specification to
     *                                load
     * @param openApiValidationPolicy the validation policy to apply to the loaded OpenApi
     * @return an OpenApiSpecification instance populated with the document and validation context
     */
    public static OpenApiSpecification from(Resource resource, OpenApiValidationPolicy openApiValidationPolicy) {
        OpenApiSpecification specification = new OpenApiSpecification(openApiValidationPolicy);

        String rawSpec = OpenApiResourceLoader.rawFromFile(resource);
        OpenApiDocument openApiDoc = OpenApiResourceLoader.fromString(rawSpec);

        specification.setOpenApiValidationContext(
            OpenApiValidationContextLoader.fromSpec(rawSpec, openApiValidationPolicy));
        specification.setOpenApiDoc(openApiDoc);

        determineResourceAlias(resource).ifPresent(specification::addAlias);

        String schemeToUse = Optional.ofNullable(OasModelHelper.getSchemes(openApiDoc))
            .orElse(singletonList(HTTP))
            .stream()
            .filter(s -> s.equals(HTTP) || s.equals(HTTPS))
            .findFirst()
            .orElse(HTTP);

        specification.setSpecUrl(resource.location());
        specification.setRequestUrl(
            format("%s://%s%s", schemeToUse, OasModelHelper.getHost(openApiDoc),
                getBasePath(openApiDoc)));

        return specification;
    }

    /**
     * Creates an OpenAPI specification instance from the provided OpenAPI specification string.
     *
     * @param openApi the OpenAPI specification content as a string
     * @return an OpenApiSpecification instance populated with the document and validation context
     */
    public static OpenApiSpecification fromString(String openApi) {
        OpenApiSpecification specification = new OpenApiSpecification();
        OpenApiDocument openApiDoc = OpenApiResourceLoader.fromString(openApi);

        specification.setOpenApiDoc(openApiDoc);
        specification.setOpenApiValidationContext(
            OpenApiValidationContextLoader.fromSpec(openApi, OpenApiSettings.getOpenApiValidationPolicy()));

        String schemeToUse = Optional.ofNullable(OasModelHelper.getSchemes(openApiDoc))
            .orElse(singletonList(HTTP))
            .stream()
            .filter(s -> s.equals(HTTP) || s.equals(HTTPS))
            .findFirst()
            .orElse(HTTP);

        specification.setSpecUrl("loaded from memory");
        specification.setRequestUrl(
            format("%s://%s%s", schemeToUse, OasModelHelper.getHost(openApiDoc),
                specification.rootContextPath));

        return specification;
    }

    /**
     * Get the UID of this specification.
     */
    public String getUid() {
        return uid;
    }

    /**
     * Get the unique id of the given operation.
     */
    @SuppressWarnings("unused")
    public String getUniqueId(OpenApiOperation oasOperation) {
        return operationToUniqueId.get(oasOperation);
    }

    public synchronized OpenApiDocument getOpenApiDoc(TestContext context) {
        if (openApiDoc != null) {
            return openApiDoc;
        }

        String rawSpec = null;
        if (specUrl != null) {
            String resolvedSpecUrl = context.replaceDynamicContentInString(specUrl);

            if (resolvedSpecUrl.startsWith("/")) {
                // relative path URL - try to resolve with given request URL
                if (requestUrl != null) {
                    resolvedSpecUrl =
                        requestUrl.endsWith("/") ? requestUrl + resolvedSpecUrl.substring(1)
                            : requestUrl + resolvedSpecUrl;
                } else if (httpClient != null && context.getReferenceResolver()
                    .isResolvable(httpClient, HttpClient.class)) {
                    String baseUrl = context.getReferenceResolver()
                        .resolve(httpClient, HttpClient.class).getEndpointConfiguration()
                        .getRequestUrl();
                    resolvedSpecUrl = baseUrl.endsWith("/") ? baseUrl + resolvedSpecUrl.substring(1)
                        : baseUrl + resolvedSpecUrl;
                } else {
                    throw new CitrusRuntimeException(
                        ("Failed to resolve OpenAPI spec URL from relative path %s - " +
                            "make sure to provide a proper base URL when using relative paths").formatted(
                            resolvedSpecUrl));
                }
            }

            if (resolvedSpecUrl.startsWith(HTTP)) {
                URL specWebResource = toSpecUrl(resolvedSpecUrl);
                if (resolvedSpecUrl.startsWith(HTTPS)) {
                    rawSpec = OpenApiResourceLoader.rawFromSecuredWebResource(specWebResource);
                } else {
                    rawSpec = OpenApiResourceLoader.rawFromWebResource(specWebResource);
                }
                initApiDoc(rawSpec);

                if (requestUrl == null) {
                    setRequestUrl(format("%s://%s%s%s", specWebResource.getProtocol(),
                        specWebResource.getHost(),
                        specWebResource.getPort() > 0 ? ":" + specWebResource.getPort() : "",
                        getBasePath(openApiDoc)));
                }

            } else {
                rawSpec = OpenApiResourceLoader.rawFromFile(Resources.create(resolvedSpecUrl));
                initApiDoc(rawSpec);

                if (requestUrl == null) {
                    String schemeToUse = Optional.ofNullable(OasModelHelper.getSchemes(openApiDoc))
                        .orElse(singletonList(HTTP))
                        .stream()
                        .filter(s -> s.equals(HTTP) || s.equals(HTTPS))
                        .findFirst()
                        .orElse(HTTP);

                    setRequestUrl(
                        format("%s://%s%s", schemeToUse, OasModelHelper.getHost(openApiDoc),
                            getBasePath(openApiDoc)));
                }
            }
        }

        // Validate against the original specification, as the data model does not support all
        // features of OpenAPI 3.1, see OpenApiResourceLoader.
        setOpenApiValidationContext(
            OpenApiValidationContextLoader.fromSpec(
                rawSpec != null ? rawSpec : OasModelHelper.toJson(openApiDoc), openApiValidationPolicy));

        return openApiDoc;
    }

    public OpenApiValidationContext getOpenApiValidationContext() {
        return openApiValidationContext;
    }

    private void setOpenApiValidationContext(OpenApiValidationContext openApiValidationContext) {
        this.openApiValidationContext = openApiValidationContext;
        this.openApiValidationContext.setResponseValidationEnabled(apiResponseValidationEnabled);
        this.openApiValidationContext.setRequestValidationEnabled(apiRequestValidationEnabled);
    }

    // exposed for testing
    URL toSpecUrl(String resolvedSpecUrl) {
        try {
            return URI.create(resolvedSpecUrl).toURL();
        } catch (MalformedURLException e) {
            throw new IllegalStateException(
                "Failed to retrieve Open API specification as web resource: " + resolvedSpecUrl, e);
        }
    }

    void setOpenApiDoc(OpenApiDocument openApiDoc) {
        initApiDoc(openApiDoc);
    }

    private void initApiDoc(String rawSpec) {
        initApiDoc(OpenApiResourceLoader.fromString(rawSpec));
    }

    private void initApiDoc(OpenApiDocument openApiDoc) {
        this.openApiDoc = openApiDoc;

        this.aliases.addAll(collectAliases(openApiDoc));
        initPathLookups();
    }

    private void initPathLookups() {
        if (this.openApiDoc == null) {
            return;
        }

        determineUid();

        operationKeyToOperationPathAdapter.clear();
        OasModelHelper.visitOasOperations(this.openApiDoc, (path, method, operation) -> {
            if (isEmpty(path)) {
                logger.warn("Skipping path item without path.");
                return;
            }

            storeOperationPathAdapter(path, method, operation);
        });
    }

    private void determineUid() {
        if (uid != null) {
            aliases.remove(uid);
        }
        uid = DigestUtils.sha256Hex(OasModelHelper.toJson(openApiDoc) + getFullContextPath());
        aliases.add(uid);
    }

    /**
     * Stores an {@link OperationPathAdapter} in
     * {@link org.citrusframework.openapi.OpenApiSpecification#operationKeyToOperationPathAdapter}.
     * The adapter is stored using two keys: the operationId (optional) and the full path of the
     * operation, including the method. The full path is always determinable and thus can always be
     * safely used.
     *
     * @param path      The path of the operation.
     * @param method    The http method of the operation.
     * @param operation The operation to store.
     */
    private void storeOperationPathAdapter(String path, String method, OpenApiOperation operation) {

        String fullContextPath = getFullContextPath();
        String fullOperationPath = getFullPath(path);

        String uniqueOperationId = OpenApiUtils.createFullPathOperationIdentifier(method,
            fullOperationPath);
        operationToUniqueId.put(operation, uniqueOperationId);

        OperationPathAdapter operationPathAdapter = new OperationPathAdapter(path, fullContextPath,
            appendSegmentToUrlPath(fullContextPath, path), method, operation, uniqueOperationId);

        operationKeyToOperationPathAdapter.put(uniqueOperationId, operationPathAdapter);

        if (hasText(operation.getOperationId())) {
            operationKeyToOperationPathAdapter.put(operation.getOperationId(), operationPathAdapter);
        }
    }

    public String getSpecUrl() {
        return specUrl;
    }

    public void setSpecUrl(String specUrl) {
        this.specUrl = specUrl;
    }

    public String getHttpClient() {
        return httpClient;
    }

    public void setHttpClient(String httpClient) {
        this.httpClient = httpClient;
    }

    public String getRequestUrl() {
        if (requestUrl == null) {
            return specUrl;
        }

        return requestUrl;
    }

    public void setRequestUrl(String requestUrl) {
        this.requestUrl = requestUrl;
    }

    public boolean isApiRequestValidationEnabled() {
        return apiRequestValidationEnabled;
    }

    public void setApiRequestValidationEnabled(boolean enabled) {
        this.apiRequestValidationEnabled = enabled;
        if (this.openApiValidationContext != null) {
            this.openApiValidationContext.setRequestValidationEnabled(enabled);
        }
    }

    public boolean isApiResponseValidationEnabled() {
        return apiResponseValidationEnabled;
    }

    public void setApiResponseValidationEnabled(boolean enabled) {
        this.apiResponseValidationEnabled = enabled;
        if (this.openApiValidationContext != null) {
            this.openApiValidationContext.setResponseValidationEnabled(enabled);
        }
    }

    public boolean isGenerateOptionalFields() {
        return generateOptionalFields;
    }

    public void setGenerateOptionalFields(boolean generateOptionalFields) {
        this.generateOptionalFields = generateOptionalFields;
    }

    public AutoFillType getRequestAutoFill() {
        return requestAutoFill;
    }

    public void setRequestAutoFill(AutoFillType requestAutoFill) {
        this.requestAutoFill = requestAutoFill;
    }

    public OpenApiSpecification requestAutoFill(AutoFillType requestAutoFill) {
        setRequestAutoFill(requestAutoFill);
        return this;
    }

    public AutoFillType getResponseAutoFill() {
        return responseAutoFill;
    }

    public void setResponseAutoFill(AutoFillType responseAutoFill) {
        this.responseAutoFill = responseAutoFill;
    }

    public OpenApiSpecification responseAutoFill(AutoFillType responseAutoFill) {
        setResponseAutoFill(responseAutoFill);
        return this;
    }

    public String getRootContextPath() {
        return rootContextPath;
    }

    /**
     * Sets the root context path for the OpenAPI integration.
     * <p>
     * This path will be prepended to the base path when constructing the full URL path. After
     * setting the root context path, the internal path lookups are re-initialized to reflect the
     * updated configuration.
     * </p>
     * <p><b>Side Effect:</b> Invokes {@link #initPathLookups()} to update internal path mappings
     * based on the new root context path.</p>
     *
     * @param rootContextPath the root context path to set
     * @see #rootContextPath for more details on how this path is used
     * @see #initPathLookups() for the re-initialization of path lookups
     */
    public void setRootContextPath(String rootContextPath) {
        this.rootContextPath = rootContextPath;
        initPathLookups();
    }

    public OpenApiSpecification rootContextPath(String rootContextPath) {
        setRootContextPath(rootContextPath);
        return this;
    }

    public void addAlias(String alias) {
        aliases.add(alias);
    }

    public Set<String> getAliases() {
        return Collections.unmodifiableSet(aliases);
    }

    private Collection<String> collectAliases(OpenApiDocument document) {
        if (document == null) {
            return emptySet();
        }

        Info info = document.getInfo();
        if (info == null) {
            return emptySet();
        }

        Set<String> set = new HashSet<>();
        if (hasText(info.getTitle())) {
            set.add(info.getTitle());

            if (hasText(info.getVersion())) {
                set.add(info.getTitle() + "/" + info.getVersion());
            }
        }

        Map<String, JsonNode> extensions = null;
        if (info instanceof OpenApi20Info oas20Info) {
            extensions = oas20Info.getExtensions();
        } else if (info instanceof OpenApi30Info oas30Info) {
            extensions = oas30Info.getExtensions();
        }

        if (extensions != null) {
            JsonNode xAlias = extensions.get("x-citrus-alias");
            if (xAlias != null && !xAlias.isNull()) {
                set.add(xAlias.asText());
            }
        }

        return set;
    }

    public Optional<OperationPathAdapter> getOperation(String operationKey, TestContext context) {
        if (operationKey == null) {
            return Optional.empty();
        }

        // This is ugly, but we need not make sure that the openApiDoc is initialized, which might
        // happen, when instance is created with org.citrusframework.openapi.OpenApiSpecification.from(java.lang.String)
        initOpenApiDoc(context);

        return Optional.ofNullable(operationKeyToOperationPathAdapter.get(operationKey));
    }

    public void initOpenApiDoc(TestContext context) {
        if (openApiDoc == null) {
            getOpenApiDoc(context);
        }
    }

    /**
     * Get the full path for the given path.
     * <p>
     * The full path is constructed by concatenating the root context path, the base path (if
     * applicable), and the path of the given {@code path}. The resulting format is:
     * </p>
     * <pre>
     * /rootContextPath/basePath/pathItemPath
     * </pre>
     * If the base path is to be neglected, it is excluded from the final constructed path.
     *
     * @param path the OpenAPI path whose full path is to be constructed
     * @return the full URL path, consisting of the root context path, base path, and the given path
     * item
     */
    public String getFullPath(String path) {
        return appendSegmentToUrlPath(rootContextPath,
            getFullBasePath(path));
    }

    /**
     * Get the full base-path for the given path.
     * <p>
     * The full base-path is constructed by concatenating the base path (if applicable), and the
     * path of the given {@code path}. The resulting format is:
     * </p>
     * <pre>
     * /basePath/pathItemPath
     * </pre>
     * If the base path is to be neglected, it is excluded from the final constructed path.
     *
     * @param path the OpenAPI path whose full base-path is to be constructed
     * @return the full base URL path, consisting of the base path, and the given path item
     */
    public String getFullBasePath(String path) {
        return appendSegmentToUrlPath(
            getApplicableBasePath(), path);
    }


    /**
     * Constructs the full context path.
     * <p>
     * The full context path is constructed by appending the root context path to the base path
     * specified in the OpenAPI document. If the base path should be neglected (as indicated by
     * {@link #neglectBasePath}), only the root context path will be used.
     * </p>
     *
     * @return the full context path, consisting of the root context path and optionally the base
     * path
     * @see #neglectBasePath to understand when the base path is omitted
     * @see #rootContextPath for the field used as the root context path
     */
    public String getFullContextPath() {
        return appendSegmentToUrlPath(rootContextPath,
            getApplicableBasePath());
    }

    /**
     * Sets whether the base path should be excluded when constructing the full operation path.
     *
     * <p><b>Side Effect:</b> Invokes {@link #initPathLookups()} to update internal path mappings
     * based on the new root context path.</p>
     *
     * @param neglectBasePath {@code true} to exclude the base path, {@code false} to include it
     * @see #neglectBasePath for the field description
     * @see #getFullPath(String) for the method affected by this flag
     * @see #initPathLookups() for the re-initialization of path lookups
     */
    public void setNeglectBasePath(boolean neglectBasePath) {
        this.neglectBasePath = neglectBasePath;
        initPathLookups();
    }

    public OpenApiSpecification neglectBasePath(boolean neglectBasePath) {
        setNeglectBasePath(neglectBasePath);
        return this;
    }

    /**
     * Gets the base path if basePath should be applied.
     */
    private String getApplicableBasePath() {
        return neglectBasePath ? "" : getBasePath(openApiDoc);
    }


    /**
     * Add another alias for this specification.
     */
    public OpenApiSpecification alias(String alias) {
        addAlias(alias);
        return this;
    }

    /**
     * @param openApiResource the OpenAPI resource from which to determine the alias
     * @return an {@code Optional} containing the resource alias if it can be resolved, otherwise an
     * empty {@code Optional}
     */
    // Package protection for testing
    static Optional<String> determineResourceAlias(Resource openApiResource) {
        String resourceAlias = null;

        try {
            File file = openApiResource.file();
            if (file != null) {
                resourceAlias = file.getName();
                int index = resourceAlias.lastIndexOf(".");
                if (index != -1 && index != resourceAlias.length() - 1) {
                    resourceAlias = resourceAlias.substring(0, index);
                }
                return Optional.of(resourceAlias);
            }
        } catch (Exception e) {
            // Ignore and try with url
        }

        try {
            URL url = openApiResource.getURL();
            return determineUrlAlias(url);
        } catch (MalformedURLException e) {
            logger.error("Unable to determine resource alias from resource!", e);
        }

        return Optional.ofNullable(resourceAlias);
    }

    static Optional<String> determineUrlAlias(URL url) {
        String resourceAlias = null;

        if (url != null) {
            String urlString = URLDecoder.decode(url.getPath(), UTF_8).replace("\\", "/");
            int index = urlString.lastIndexOf("/");
            resourceAlias = urlString;
            if (index != -1 && index != urlString.length() - 1) {
                resourceAlias = resourceAlias.substring(index + 1);
            }
            index = resourceAlias.lastIndexOf(".");
            if (index != -1 && index != resourceAlias.length() - 1) {
                resourceAlias = resourceAlias.substring(0, index);
            }

        }

        return Optional.ofNullable(resourceAlias);
    }

}
