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

package org.citrusframework.openapi.actions;

import io.apitomy.datamodels.models.Schema;
import io.apitomy.datamodels.models.openapi.OpenApiOperation;
import io.apitomy.datamodels.models.openapi.OpenApiParameter;
import jakarta.servlet.http.Cookie;
import org.citrusframework.CitrusSettings;
import org.citrusframework.actions.SendMessageAction;
import org.citrusframework.context.TestContext;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.http.actions.HttpClientRequestActionBuilder;
import org.citrusframework.http.message.HttpMessage;
import org.citrusframework.http.message.HttpMessageBuilder;
import org.citrusframework.message.Message;
import org.citrusframework.api.openapi.AutoFillType;
import org.citrusframework.openapi.OpenApiSpecification;
import org.citrusframework.openapi.model.OasModelHelper;
import org.citrusframework.openapi.model.OperationPathAdapter;
import org.citrusframework.openapi.validation.OpenApiOperationToMessageHeadersProcessor;
import org.citrusframework.openapi.validation.OpenApiValidationContext;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

import static java.util.Arrays.stream;
import static org.citrusframework.api.openapi.AutoFillType.NONE;
import static org.citrusframework.openapi.OpenApiMessageType.REQUEST;
import static org.citrusframework.openapi.OpenApiSettings.isRequestValidationEnabled;
import static org.citrusframework.openapi.OpenApiTestDataGenerator.createOutboundPayload;
import static org.citrusframework.openapi.OpenApiTestDataGenerator.createRandomValueExpression;
import static org.citrusframework.openapi.model.OasModelHelper.getRequestBodySchema;
import static org.citrusframework.openapi.model.OasModelHelper.isArrayType;
import static org.citrusframework.openapi.model.OasModelHelper.isOperationRequestBodyRequired;

/**
 * @since 4.1
 */
public class OpenApiClientRequestActionBuilder extends HttpClientRequestActionBuilder
    implements OpenApiSpecificationSourceAwareBuilder<SendMessageAction>,
        org.citrusframework.api.actions.openapi.OpenApiClientRequestActionBuilder<SendMessageAction, HttpClientRequestActionBuilder.HttpMessageBuilderSupport, HttpClientRequestActionBuilder> {

    private final OpenApiSpecificationSource openApiSpecificationSource;
    private final String operationKey;
    private OpenApiOperationToMessageHeadersProcessor openApiOperationToMessageHeadersProcessor;

    /**
     * Allow null to be able to identify if schemaValidation was explicitly set on builder.
     * By default, inherit enablement by OpenApi.
     */
    private Boolean schemaValidation;

    /**
     * Default constructor initializes http request message builder.
     */
    public OpenApiClientRequestActionBuilder(OpenApiSpecificationSource openApiSpec,
        String operationKey) {
        this(new HttpMessage(), openApiSpec, operationKey);
    }

    public OpenApiClientRequestActionBuilder(HttpMessage httpMessage,
        OpenApiSpecificationSource openApiSpec,
        String operationKey) {
        this(openApiSpec,
            new OpenApiClientRequestMessageBuilder(httpMessage, openApiSpec, operationKey),
            httpMessage, operationKey);
    }

    public OpenApiClientRequestActionBuilder(OpenApiSpecificationSource openApiSpec,
        OpenApiClientRequestMessageBuilder messageBuilder,
        HttpMessage message,
        String operationKey) {
        super(messageBuilder, message);
        this.openApiSpecificationSource = openApiSpec;
        this.operationKey = operationKey;
    }

    @Override
    public OpenApiSpecificationSource getOpenApiSpecificationSource() {
        return openApiSpecificationSource;
    }

    @Override
    public OpenApiClientRequestActionBuilder autoFill(AutoFillType autoFill) {
        ((OpenApiClientRequestMessageBuilder) this.messageBuilderSupport.getMessageBuilder()).autoFill(
            autoFill);
        return this;
    }

    @Override
    public SendMessageAction doBuild() {
        OpenApiSpecification openApiSpecification = openApiSpecificationSource.resolve(
            referenceResolver);

        if (schemaValidation == null) {
            // Honor default enablement of schema validation
            OpenApiValidationContext openApiValidationContext = openApiSpecification.getOpenApiValidationContext();
            if (openApiValidationContext != null) {
                schemaValidation = openApiValidationContext.isRequestValidationEnabled();
            } else {
                schemaValidation = isRequestValidationEnabled();
            }
        }

        if (schemaValidation && !messageProcessors.contains(
            openApiOperationToMessageHeadersProcessor)) {
            openApiOperationToMessageHeadersProcessor = new OpenApiOperationToMessageHeadersProcessor(
                openApiSpecification, operationKey, REQUEST);
            process(openApiOperationToMessageHeadersProcessor);
        }

        return super.doBuild();
    }

    /**
     * By default, enable schema validation as the OpenAPI is always available.
     */
    @Override
    protected HttpMessageBuilderSupport createHttpMessageBuilderSupport() {
        HttpMessageBuilderSupport httpMessageBuilderSupport = super.createHttpMessageBuilderSupport();
        httpMessageBuilderSupport.schemaValidation(true);
        return httpMessageBuilderSupport;
    }

    @Override
    public OpenApiClientRequestActionBuilder schemaValidation(boolean schemaValidation) {
        this.schemaValidation = schemaValidation;
        return this;
    }

    public static class OpenApiClientRequestMessageBuilder extends HttpMessageBuilder {

        private final OpenApiSpecificationSource openApiSpecificationSource;

        private final String operationKey;

        private AutoFillType autoFill;

        public OpenApiClientRequestMessageBuilder(HttpMessage httpMessage,
            OpenApiSpecificationSource openApiSpec,
            String operationKey) {
            super(httpMessage);
            this.openApiSpecificationSource = openApiSpec;
            this.operationKey = operationKey;
        }

        public OpenApiClientRequestMessageBuilder autoFill(AutoFillType autoFill) {
            this.autoFill = autoFill;
            return this;
        }

        @Override
        public Message build(TestContext context, String messageType) {
            OpenApiSpecification openApiSpecification = openApiSpecificationSource.resolve(
                context.getReferenceResolver());

            if (autoFill == null) {
                autoFill = openApiSpecification.getRequestAutoFill();
            }

            openApiSpecification.initOpenApiDoc(context);
            openApiSpecification.getOperation(operationKey, context)
                .ifPresentOrElse(operationPathAdapter ->
                        buildMessageFromOperation(openApiSpecification, operationPathAdapter,
                            context),
                    () -> {
                        throw new CitrusRuntimeException(
                            "Unable to locate operation with id '%s' in OpenAPI specification %s".formatted(
                                operationKey, openApiSpecification.getSpecUrl()));
                    });
            context.setVariable(openApiSpecification.getUid(), openApiSpecification);

            return super.build(context, messageType);
        }

        @Override
        public Object buildMessagePayload(TestContext context, String messageType) {
            if (getPayloadBuilder() == null) {
                this.setPayloadBuilder(new OpenApiPayloadBuilder(getMessage().getPayload()));
            }
            return super.buildMessagePayload(context, messageType);
        }

        private void buildMessageFromOperation(OpenApiSpecification openApiSpecification,
            OperationPathAdapter operationPathAdapter,
            TestContext context) {
            OpenApiOperation operation = operationPathAdapter.operation();
            String path = operationPathAdapter.fullPath();
            HttpMethod method = HttpMethod.valueOf(
                operationPathAdapter.method().toUpperCase(Locale.US));

            if (!OasModelHelper.getParameters(operation).isEmpty()) {
                setMissingHeadersToRandomValues(openApiSpecification, context, operation);
                setMissingQueryParametersToRandomValues(openApiSpecification, context, operation);
                setMissingCookiesToRandomValues(openApiSpecification, context, operation);
            }

            String randomizedPath = path;
            setMissingBodyToRandomValue(openApiSpecification, context, operation);
            if (!OasModelHelper.getParameters(operation).isEmpty()) {
                List<OpenApiParameter> pathParams = OasModelHelper.getParameters(operation).stream()
                    .filter(p -> "path".equals(p.getIn())).toList();

                for (OpenApiParameter parameter : pathParams) {

                    Object value = context.getVariables().get(parameter.getName());
                    if (value == null) {
                        if (autoFill != NONE) {
                            // Fill the path parameter via context
                            context.setVariable(
                                    parameter.getName(),
                                    context.replaceDynamicContentInString(
                                            createRandomValueExpression(
                                                    parameter.getSchema()
                                            )
                                    )
                            );
                            randomizedPath = path.replace("{"+parameter.getName()+"}", "${"+parameter.getName()+"}");
                        }
                    } else {
                         randomizedPath = path.replace("{"+parameter.getName()+"}", "${"+parameter.getName()+"}");
                    }
                }
            }

            OasModelHelper.getRequestContentType(operation)
                .ifPresent(
                    contentType -> getMessage().setHeader(HttpHeaders.CONTENT_TYPE, contentType));

            getMessage().path(randomizedPath);
            getMessage().method(method);
        }

        protected String getDefinedPathParameter(TestContext context, String name) {
            if (context.getVariables().containsKey(name)) {
                return CitrusSettings.VARIABLE_PREFIX + name + CitrusSettings.VARIABLE_SUFFIX;
            }
            return null;
        }

        private void setMissingBodyToRandomValue(OpenApiSpecification openApiSpecification,
            TestContext context, OpenApiOperation operation) {
            if (getMessage().getPayload() == null || (
                getMessage().getPayload() instanceof String payloadString
                    && payloadString.isEmpty())) {
                Optional<Schema> body = getRequestBodySchema(
                    openApiSpecification.getOpenApiDoc(context), operation);

                body.ifPresent(oasSchema -> {

                    if (autoFill.shouldFill(
                        isOperationRequestBodyRequired(openApiSpecification.getOpenApiDoc(context),
                            operation))) {
                        getMessage().setPayload(
                            createOutboundPayload(oasSchema, openApiSpecification));
                    }
                });
            }
        }

        /**
         * Creates all required query parameters, if they have not already been specified.
         */
        private void setMissingQueryParametersToRandomValues(
            OpenApiSpecification openApiSpecification, TestContext context,
            OpenApiOperation operation) {
            OasModelHelper.getParameters(operation).stream()
                .filter(param -> "query".equals(param.getIn()))
                // Not configured manually
                .filter(param -> !getMessage().getQueryParams().containsKey(param.getName()))
                // Only targeted parameters
                .filter(param -> autoFill.shouldFill(param.isRequired()))
                .forEach(param -> {
                    Object queryParameterValue = context.getVariables()
                        .get(param.getName());
                    if (queryParameterValue == null) {
                        queryParameterValue = createRandomValueExpression(param.getName(),
                            param.getSchema(), openApiSpecification,
                            context);
                        if (isArrayType(param.getSchema())) {
                            String arrayString = queryParameterValue.toString();
                            // Strip array brackets and resolve
                            arrayString = context.replaceDynamicContentInString(arrayString.substring(1, arrayString.length() - 1));
                            queryParameterValue = arrayString.split(",");
                        }
                    }
                    try {
                        if (queryParameterValue instanceof String[] stringArray) {
                            stream(stringArray).forEach(value -> getMessage().queryParam(param.getName(), value));
                        } else {
                            getMessage().queryParam(param.getName(), queryParameterValue.toString());
                        }
                    } catch (Exception e) {
                        // Note that exploded object query parameter representation for example, cannot properly
                        // be randomized.
                        logger.warn(
                            "Unable to set missing required query parameter to random value: {}",
                            param);
                    }
                });
        }

        /**
         * Creates all required headers, if they have not already been specified.
         */
        private void setMissingHeadersToRandomValues(OpenApiSpecification openApiSpecification,
            TestContext context, OpenApiOperation operation) {
            List<String> configuredHeaders = getHeaderBuilders()
                .stream()
                .flatMap(b -> b.builderHeaders(context).keySet().stream())
                .toList();
            OasModelHelper.getParameters(operation).stream()
                .filter(param -> "header".equals(param.getIn()))
                // Not configured manually
                .filter(param -> getMessage().getHeader(param.getName()) == null
                    && !configuredHeaders.contains(param.getName()))
                // Only targeted parameters
                .filter(param -> autoFill.shouldFill(param.isRequired()))
                .forEach(param -> {
                    Object headerValue = context.getVariables()
                        .get(param.getName());
                    if (headerValue == null) {
                        headerValue = createRandomValueExpression(param.getName(),
                            param.getSchema(),
                            openApiSpecification, context);
                    }
                    getMessage().setHeader(param.getName(), headerValue);
                });
        }

        /**
         * Creates all required cookies, if they have not already been specified.
         */
        private void setMissingCookiesToRandomValues(
                OpenApiSpecification openApiSpecification,
                TestContext context,
                OpenApiOperation operation
        ) {
            List<String> configuredHeaders = getHeaderBuilders()
                    .stream()
                    .flatMap(
                            messageHeaderBuilder -> messageHeaderBuilder.builderHeaders(context)
                                    .keySet()
                                    .stream()
                    )
                    .toList();
            OasModelHelper.getParameters(operation).stream()
                    .filter(param -> "cookie".equals(param.getIn()))
                    // Not configured manually
                    .filter(
                            param -> getMessage().getHeader(param.getName()) == null
                                    && !configuredHeaders.contains(param.getName())
                    )
                    // Only targeted parameters
                    .filter(param -> autoFill.shouldFill(param.isRequired()))
                    .forEach(param -> {
                        Object headerValue = context.getVariables()
                                .get(param.getName());
                        if (headerValue == null) {
                            headerValue = createRandomValueExpression(
                                    param.getName(),
                                    param.getSchema(),
                                    openApiSpecification,
                                    context
                            );
                        }
                        getMessage().cookie(new Cookie(param.getName(), headerValue.toString()));
                    });
        }
    }
}
