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

package org.citrusframework.openapi.xml;

import java.util.ArrayList;
import java.util.List;

import jakarta.xml.bind.annotation.XmlAccessType;
import jakarta.xml.bind.annotation.XmlAccessorType;
import jakarta.xml.bind.annotation.XmlAttribute;
import jakarta.xml.bind.annotation.XmlElement;
import jakarta.xml.bind.annotation.XmlRootElement;
import jakarta.xml.bind.annotation.XmlType;
import org.citrusframework.TestAction;
import org.citrusframework.TestActionBuilder;
import org.citrusframework.actions.ReceiveMessageAction;
import org.citrusframework.actions.ReceiveMessageAction.ReceiveMessageActionBuilder;
import org.citrusframework.actions.SendMessageAction;
import org.citrusframework.endpoint.resolver.EndpointUriResolver;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.http.message.HttpMessageHeaders;
import org.citrusframework.api.openapi.AutoFillType;
import org.citrusframework.openapi.actions.OpenApiActionBuilder;
import org.citrusframework.openapi.actions.OpenApiClientActionBuilder;
import org.citrusframework.openapi.actions.OpenApiClientRequestActionBuilder;
import org.citrusframework.openapi.actions.OpenApiClientResponseActionBuilder;
import org.citrusframework.openapi.actions.OpenApiServerActionBuilder;
import org.citrusframework.openapi.actions.OpenApiServerRequestActionBuilder;
import org.citrusframework.openapi.actions.OpenApiServerResponseActionBuilder;
import org.citrusframework.openapi.actions.OpenApiSpecificationSourceAwareBuilder;
import org.citrusframework.openapi.validation.OpenApiMessageValidationContext;
import org.citrusframework.spi.ReferenceResolver;
import org.citrusframework.spi.ReferenceResolverAware;
import org.citrusframework.xml.actions.Message;
import org.citrusframework.xml.actions.Receive;
import org.citrusframework.xml.actions.Send;

@XmlRootElement(name = "openapi")
public class OpenApi implements TestActionBuilder<TestAction>, ReferenceResolverAware {

    private OpenApiSpecificationSourceAwareBuilder<?> builder;

    private Receive receive;
    private Send send;

    private String description;
    private String actor;

    private String activeOperation;

    private ReferenceResolver referenceResolver;

    @XmlElement
    public void setDescription(String value) {
        this.description = value;
    }

    @XmlAttribute(name = "actor")
    public void setActor(String actor) {
        this.actor = actor;
    }

    @XmlAttribute(name = "specification", required = true)
    public void setSpecification(String specification) {
        builder = new OpenApiActionBuilder().specification(specification);
    }

    @XmlAttribute(name = "client")
    public void setHttpClient(String httpClient) {
        builder = ((OpenApiActionBuilder) builder).client(httpClient);
    }

    @XmlAttribute(name = "server")
    public void setHttpServer(String httpServer) {
        builder = ((OpenApiActionBuilder) builder).server(httpServer);
    }

    @XmlElement(name = "send-request")
    public void setSendRequest(ClientRequest request) {
        verifyNoOperationSet("send-request");
        OpenApiClientRequestActionBuilder requestBuilder =
            asClientBuilder("send-request", request.getOperation(), "sends the request").send(request.getOperation());

        requestBuilder.name("openapi:send-request");
        requestBuilder.description(description);

        if (request.getSchemaValidation() != null) {
            requestBuilder.schemaValidation(request.getSchemaValidation());
        }

        if (request.getAutoFill() != null) {
            requestBuilder.autoFill(request.getAutoFill());
        }

        send = new Send(requestBuilder) {
            @Override
            protected SendMessageAction doBuild() {
                // do not build inside delegate. the actual build is called directly on the builder.
                return null;
            }
        };

        if (request.fork != null) {
            send.setFork(request.fork);
        }

        if (request.extract != null) {
            send.setExtract(request.extract);
        }

        if (request.uri != null) {
            requestBuilder.message().header(EndpointUriResolver.ENDPOINT_URI_HEADER_NAME, request.uri);
        }

        builder = requestBuilder;
    }

    @XmlElement(name = "receive-response")
    public void setReceiveResponse(ClientResponse response) {
        verifyNoOperationSet("receive-response");
        OpenApiClientResponseActionBuilder responseBuilder =
                asClientBuilder("receive-response", response.getOperation(), "sent the request")
                        .receive(response.getOperation(), response.getStatus());

        responseBuilder.name("openapi:receive-response");
        responseBuilder.description(description);

        if (response.getSchemaValidation() != null) {
            responseBuilder.schemaValidation(response.getSchemaValidation());
        }

        receive = new Receive(responseBuilder) {
            @Override
            protected ReceiveMessageAction doBuild() {
                // do not build inside delegate. the actual build is called directly on the builder.
                return null;
            }
        };

        if (response.timeout != null) {
            receive.setTimeout(response.timeout);
        }

        receive.setSelect(response.select);
        receive.setValidator(response.validator);
        receive.setValidators(response.validators);
        receive.setHeaderValidator(response.headerValidator);
        receive.setHeaderValidators(response.headerValidators);

        if (response.selector != null) {
            receive.setSelector(response.selector);
        }

        receive.setSelect(response.select);

        response.getValidates().forEach(receive.getValidates()::add);

        if (response.extract != null) {
            receive.setExtract(response.extract);
        }

        builder = responseBuilder;
    }

    @XmlElement(name = "receive-request")
    public void setReceiveRequest(ServerRequest request) {
        verifyNoOperationSet("receive-request");
        OpenApiServerRequestActionBuilder requestBuilder =
                asServerBuilder("receive-request", request.getOperation(), "receives the request")
                        .receive(request.getOperation());

        requestBuilder.name("openapi:receive-request");
        requestBuilder.description(description);

        if (request.getSchemaValidation() != null) {
            requestBuilder.schemaValidation(request.getSchemaValidation());
        }

        receive = new Receive(requestBuilder) {
            @Override
            protected ReceiveMessageAction doBuild() {
                // do not build inside delegate. the actual build is called directly on the builder.
                return null;
            }
        };

        if (request.selector != null) {
            receive.setSelector(request.selector);
        }

        receive.setSelect(request.select);
        receive.setValidator(request.validator);
        receive.setValidators(request.validators);
        receive.setHeaderValidator(request.headerValidator);
        receive.setHeaderValidators(request.headerValidators);

        if (request.timeout != null) {
            receive.setTimeout(request.timeout);
        }

        request.getValidates().forEach(receive.getValidates()::add);

        if (request.extract != null) {
            receive.setExtract(request.extract);
        }

        builder = requestBuilder;
    }

    @XmlElement(name = "send-response")
    public void setSendResponse(ServerResponse response) {
        verifyNoOperationSet("send-response");
        OpenApiServerResponseActionBuilder responseBuilder =
                asServerBuilder("send-response", response.getOperation(), "sends the response")
                        .send(response.getOperation(), response.getStatus());

        responseBuilder.name("openapi:send-response");
        responseBuilder.description(description);

        if (response.getSchemaValidation() != null) {
            responseBuilder.schemaValidation(response.getSchemaValidation());
        }

        if (response.getAutoFill() != null) {
            responseBuilder.autoFill(response.getAutoFill());
        }

        send = new Send(responseBuilder) {
            @Override
            protected SendMessageAction doBuild() {
                // do not build inside delegate. the actual build is called directly on the builder.
                return null;
            }
        };

        if (response.extract != null) {
            send.setExtract(response.extract);
        }

        responseBuilder.message().header(HttpMessageHeaders.HTTP_STATUS_CODE, response.getStatus());

        builder = responseBuilder;
    }

    @Override
    public TestAction build() {
        if (builder == null) {
            throw new CitrusRuntimeException("Missing client or server Http action - please provide proper action details");
        }

        if (send != null) {
            send.setReferenceResolver(referenceResolver);
            send.setActor(actor);
            send.build();
        }

        if (receive != null) {
            receive.setReferenceResolver(referenceResolver);
            receive.setActor(actor);
            receive.build();
        }

        if (builder instanceof ReceiveMessageActionBuilder<?,?,?> receiveMessageActionBuilder) {
            receiveMessageActionBuilder.validate(OpenApiMessageValidationContext.Builder.openApi(builder.getOpenApiSpecificationSource().resolve(referenceResolver)));
        }
        return builder.build();
    }

    @Override
    public void setReferenceResolver(ReferenceResolver referenceResolver) {
        this.referenceResolver = referenceResolver;
    }

    /**
     * An openapi action performs exactly one operation.
     */
    private void verifyNoOperationSet(String newOperation) {
        if (activeOperation != null) {
            throw new CitrusRuntimeException(
                    String.format("An openapi action supports only one of send-request, receive-response, receive-request, send-response " +
                            "- write '%s' and '%s' as separate openapi actions", activeOperation, newOperation));
        }
        activeOperation = newOperation;
    }

    /**
     * Converts current builder to client builder. Fails with a message that names the missing attribute
     * when the action has no specification or no client.
     */
    private OpenApiClientActionBuilder asClientBuilder(String action, String operation, String purpose) {
        if (builder instanceof OpenApiClientActionBuilder clientBuilder) {
            return clientBuilder;
        }

        if (builder == null) {
            throw new CitrusRuntimeException(String.format("The openapi action %s (operation %s) needs the specification attribute",
                    action, operation));
        }

        if (builder instanceof OpenApiServerActionBuilder) {
            throw new CitrusRuntimeException(String.format("The openapi action %s (operation %s) is a client action " +
                    "- use the client attribute instead of server", action, operation));
        }

        throw new CitrusRuntimeException(String.format("The openapi action %s (operation %s) needs the client attribute " +
                "- the Http client endpoint (URI or endpoint name) that %s", action, operation, purpose));
    }

    /**
     * Converts current builder to server builder. Fails with a message that names the missing attribute
     * when the action has no specification or no server.
     */
    private OpenApiServerActionBuilder asServerBuilder(String action, String operation, String purpose) {
        if (builder instanceof OpenApiServerActionBuilder serverBuilder) {
            return serverBuilder;
        }

        if (builder == null) {
            throw new CitrusRuntimeException(String.format("The openapi action %s (operation %s) needs the specification attribute",
                    action, operation));
        }

        if (builder instanceof OpenApiClientActionBuilder) {
            throw new CitrusRuntimeException(String.format("The openapi action %s (operation %s) is a server action " +
                    "- use the server attribute instead of client", action, operation));
        }

        throw new CitrusRuntimeException(String.format("The openapi action %s (operation %s) needs the server attribute " +
                "- the Http server endpoint (URI or endpoint name) that %s", action, operation, purpose));
    }

    @XmlAccessorType(XmlAccessType.FIELD)
    @XmlType(name = "", propOrder = {})
    public static class ClientRequest {
        @XmlAttribute(name = "operation", required = true)
        protected String operation;
        @XmlAttribute(name = "uri")
        protected String uri;
        @XmlAttribute(name = "fork")
        protected Boolean fork;
        @XmlAttribute(name = "schemaValidation")
        protected Boolean schemaValidation;
        @XmlAttribute(name = "autofill")
        protected AutoFillType autoFill;

        @XmlElement
        protected Message.Extract extract;

        public String getOperation() {
            return operation;
        }

        public void setOperation(String operation) {
            this.operation = operation;
        }

        public String getUri() {
            return uri;
        }

        public void setUri(String uri) {
            this.uri = uri;
        }

        public Boolean getFork() {
            return fork;
        }

        public void setFork(Boolean fork) {
            this.fork = fork;
        }

        public Boolean getSchemaValidation() {
            return schemaValidation;
        }

        public void setSchemaValidation(Boolean schemaValidation) {
            this.schemaValidation = schemaValidation;
        }

        public Message.Extract getExtract() {
            return extract;
        }

        public void setExtract(Message.Extract extract) {
            this.extract = extract;
        }

        public AutoFillType getAutoFill() {
            return autoFill;
        }

        public void setAutoFill(AutoFillType autoFill) {
            this.autoFill = autoFill;
        }
    }

    @XmlAccessorType(XmlAccessType.FIELD)
    @XmlType(name = "", propOrder = {})
    public static class ServerRequest {
        @XmlAttribute
        protected Integer timeout;

        @XmlAttribute(required = true)
        protected String operation;

        @XmlAttribute
        protected String select;

        @XmlAttribute
        protected String validator;

        @XmlAttribute
        protected String validators;

        @XmlAttribute(name = "header-validator")
        protected String headerValidator;

        @XmlAttribute(name = "header-validators")
        protected String headerValidators;

        @XmlAttribute(name = "schema-validation")
        protected Boolean schemaValidation;

        @XmlElement
        protected Receive.Selector selector;

        @XmlElement(name = "validate")
        protected List<Receive.Validate> validates;

        @XmlElement
        protected Message.Extract extract;

        public Integer getTimeout() {
            return timeout;
        }

        public void setTimeout(Integer timeout) {
            this.timeout = timeout;
        }

        public String getOperation() {
            return operation;
        }

        public void setOperation(String operation) {
            this.operation = operation;
        }

        public String getSelect() {
            return select;
        }

        public void setSelect(String select) {
            this.select = select;
        }

        public String getValidator() {
            return validator;
        }

        public void setValidator(String validator) {
            this.validator = validator;
        }

        public String getValidators() {
            return validators;
        }

        public void setValidators(String validators) {
            this.validators = validators;
        }

        public String getHeaderValidator() {
            return headerValidator;
        }

        public void setHeaderValidator(String headerValidator) {
            this.headerValidator = headerValidator;
        }

        public String getHeaderValidators() {
            return headerValidators;
        }

        public void setHeaderValidators(String headerValidators) {
            this.headerValidators = headerValidators;
        }

        public List<Receive.Validate> getValidates() {
            if (validates == null) {
                validates = new ArrayList<>();
            }

            return validates;
        }

        public void setValidates(List<Receive.Validate> validates) {
            this.validates = validates;
        }

        public Message.Extract getExtract() {
            return extract;
        }

        public void setExtract(Message.Extract extract) {
            this.extract = extract;
        }

        public Boolean getSchemaValidation() {
            return schemaValidation;
        }

        public void setSchemaValidation(Boolean schemaValidation) {
            this.schemaValidation = schemaValidation;
        }
    }

    @XmlAccessorType(XmlAccessType.FIELD)
    @XmlType(name = "", propOrder = {})
    public static class ServerResponse {
        @XmlAttribute(name = "operation", required = true)
        protected String operation;

        @XmlAttribute
        protected String status = "200";

        @XmlAttribute(name = "schemaValidation")
        protected Boolean schemaValidation;

        @XmlAttribute(name = "autofill")
        protected AutoFillType autoFill;

        @XmlElement
        protected Message.Extract extract;

        public String getOperation() {
            return operation;
        }

        public void setOperation(String operation) {
            this.operation = operation;
        }

        public String getStatus() {
            return status;
        }

        public void setStatus(String status) {
            this.status = status;
        }

        public Message.Extract getExtract() {
            return extract;
        }

        public void setExtract(Message.Extract extract) {
            this.extract = extract;
        }

        public Boolean getSchemaValidation() {
            return schemaValidation;
        }

        public void setSchemaValidation(Boolean schemaValidation) {
            this.schemaValidation = schemaValidation;
        }

        public AutoFillType getAutoFill() {
            return autoFill;
        }

        public void setAutoFill(AutoFillType autoFill) {
            this.autoFill = autoFill;
        }
    }

    @XmlAccessorType(XmlAccessType.FIELD)
    @XmlType(name = "", propOrder = {})
    public static class ClientResponse {
        @XmlAttribute
        protected Integer timeout;

        @XmlAttribute
        protected String operation;

        @XmlAttribute
        protected String status = "200";

        @XmlAttribute
        protected String select;

        @XmlAttribute
        protected String validator;

        @XmlAttribute
        protected String validators;

        @XmlAttribute(name = "header-validator")
        protected String headerValidator;

        @XmlAttribute(name = "header-validators")
        protected String headerValidators;

        @XmlAttribute(name = "schemaValidation")
        protected Boolean schemaValidation;

        @XmlElement
        protected Receive.Selector selector;

        @XmlElement(name = "validate")
        protected List<Receive.Validate> validates;

        @XmlElement
        protected Message.Extract extract;

        public Integer getTimeout() {
            return timeout;
        }

        public void setTimeout(Integer timeout) {
            this.timeout = timeout;
        }

        public String getOperation() {
            return operation;
        }

        public void setOperation(String operation) {
            this.operation = operation;
        }

        public String getStatus() {
            return status;
        }

        public void setStatus(String status) {
            this.status = status;
        }

        public String getSelect() {
            return select;
        }

        public void setSelect(String select) {
            this.select = select;
        }

        public Receive.Selector getSelector() {
            return selector;
        }

        public void setSelector(Receive.Selector selector) {
            this.selector = selector;
        }

        public String getValidator() {
            return validator;
        }

        public void setValidator(String validator) {
            this.validator = validator;
        }

        public String getValidators() {
            return validators;
        }

        public void setValidators(String validators) {
            this.validators = validators;
        }

        public String getHeaderValidator() {
            return headerValidator;
        }

        public void setHeaderValidator(String headerValidator) {
            this.headerValidator = headerValidator;
        }

        public String getHeaderValidators() {
            return headerValidators;
        }

        public void setHeaderValidators(String headerValidators) {
            this.headerValidators = headerValidators;
        }

        public List<Receive.Validate> getValidates() {
            if (validates == null) {
                validates = new ArrayList<>();
            }

            return validates;
        }

        public Message.Extract getExtract() {
            return extract;
        }

        public void setExtract(Message.Extract extract) {
            this.extract = extract;
        }

        public Boolean getSchemaValidation() {
            return schemaValidation;
        }

        public void setSchemaValidation(Boolean schemaValidation) {
            this.schemaValidation = schemaValidation;
        }

    }
}
