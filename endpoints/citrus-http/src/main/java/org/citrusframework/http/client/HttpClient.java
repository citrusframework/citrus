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

package org.citrusframework.http.client;

import java.net.URI;
import java.util.Optional;

import org.citrusframework.api.common.InitializingPhase;
import org.citrusframework.context.TestContext;
import org.citrusframework.endpoint.AbstractEndpoint;
import org.citrusframework.endpoint.AddressableEndpoint;
import org.citrusframework.exceptions.MessageTimeoutException;
import org.citrusframework.http.interceptor.LoggingClientInterceptor;
import org.citrusframework.http.message.DelegatingHttpEntityMessageConverter;
import org.citrusframework.http.message.HttpMessage;
import org.citrusframework.message.Message;
import org.citrusframework.message.MessageHeaders;
import org.citrusframework.message.correlation.CorrelationManager;
import org.citrusframework.message.correlation.PollingCorrelationManager;
import org.citrusframework.messaging.Producer;
import org.citrusframework.messaging.ReplyConsumer;
import org.citrusframework.messaging.SelectiveConsumer;
import org.citrusframework.util.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.client.RestClient;

import static org.apache.commons.lang3.exception.ExceptionUtils.getRootCause;

/**
 * Http client sends messages via Http protocol to some Http server instance, defined by a request endpoint url. Synchronous response
 * messages are cached in local memory and receive operations are able to fetch responses from this cache later on.
 *
 * @since 1.4
 */
public class HttpClient extends AbstractEndpoint implements AddressableEndpoint, Producer, ReplyConsumer, InitializingPhase {

    /** Logger */
    private static final Logger logger = LoggerFactory.getLogger(HttpClient.class);

    /** Store of reply messages */
    private CorrelationManager<Message> correlationManager;

    /**
     * Default constructor initializing endpoint configuration.
     */
    public HttpClient() {
        this(new HttpEndpointConfiguration());
    }

    /**
     * Default constructor using endpoint configuration.
     * @param endpointConfiguration
     */
    public HttpClient(HttpEndpointConfiguration endpointConfiguration) {
        super(endpointConfiguration);

        this.correlationManager = new PollingCorrelationManager<>(endpointConfiguration, "Reply message did not arrive yet");
    }

    @Override
    public HttpEndpointConfiguration getEndpointConfiguration() {
        return (HttpEndpointConfiguration) super.getEndpointConfiguration();
    }

    @Override
    public String getEndpointAddress() {
        return getEndpointConfiguration().getRequestUrl();
    }

    @Override
    public void initialize() {
    }

    @Override
    public void initialize(TestContext context) {
        if (StringUtils.hasText(getEndpointConfiguration().getRequestUrl())) {
            getEndpointConfiguration().setRequestUrl(
                    context.replaceDynamicContentInString(getEndpointConfiguration().getRequestUrl()));
        }
    }

    @Override
    public void send(Message message, TestContext context) {
        getEndpointConfiguration().getRequestInterceptors()
                .stream()
                .filter(LoggingClientInterceptor.class::isInstance)
                .map(LoggingClientInterceptor.class::cast)
                .filter(interceptor -> !interceptor.hasMessageListeners())
                .forEach(interceptor -> interceptor.setMessageListener(context.getMessageListeners()));

        HttpMessage httpMessage;
        if (message instanceof HttpMessage) {
            httpMessage = (HttpMessage) message;
        } else {
            httpMessage = new HttpMessage(message);
        }

        String correlationKeyName = getCorrelationKeyName();
        String correlationKey = getEndpointConfiguration().getCorrelator().getCorrelationKey(httpMessage);
        correlationManager.saveCorrelationKey(correlationKeyName, correlationKey, context);

        final String endpointUri = getEndpointUri(httpMessage);
        context.setVariable(MessageHeaders.MESSAGE_REPLY_TO + "_" + correlationKeyName, endpointUri);

        logger.debug("Sending HTTP message to: '{}'", endpointUri);
        if (logger.isDebugEnabled()) {
            logger.debug("Message to send:\n{}", httpMessage.getPayload(String.class));
        }

        RequestMethod method = getEndpointConfiguration().getRequestMethod();
        if (httpMessage.getRequestMethod() != null) {
            method = httpMessage.getRequestMethod();
        }

        HttpEntity<?> requestEntity = getEndpointConfiguration().getMessageConverter().convertOutbound(httpMessage, getEndpointConfiguration(), context);

        try {
            ResponseEntity<?> response;
            MediaType accept = Optional.ofNullable(httpMessage.getAccept())
                                .map(mediaType -> mediaType.split(","))
                                .map(mediaType -> {
                                    try {
                                        return MediaType.valueOf(mediaType[0]);
                                    } catch (InvalidMediaTypeException e) {
                                        logger.warn("Failed to parse accept media type '{}' - using default media type '{}'!", mediaType[0], MediaType.ALL_VALUE, e);
                                        return MediaType.ALL;
                                    }
                                })
                                .orElse(MediaType.ALL);

            boolean binaryResponse = getEndpointConfiguration().getBinaryMediaTypes().stream()
                    .anyMatch(mediaType -> mediaType.includes(accept))
                    || DelegatingHttpEntityMessageConverter.isBinaryMediaType(accept);

            RestClient.RequestBodySpec request = getEndpointConfiguration().getRestClient()
                    .method(HttpMethod.valueOf(method.toString()))
                    .uri(URI.create(endpointUri))
                    .headers(headers -> headers.putAll(requestEntity.getHeaders()))
                    .attribute(DefaultAcceptHeaderInterceptor.BINARY_RESPONSE_ATTRIBUTE, binaryResponse);
            if (requestEntity.getBody() != null) {
                request.body(requestEntity.getBody());
            }

            RestClient.ResponseSpec.ErrorHandler errorHandler = getEndpointConfiguration().getErrorHandler();
            response = request.exchange((clientRequest, clientResponse) -> {
                if (clientResponse.getStatusCode().isError()) {
                    errorHandler.handle(clientRequest, clientResponse);
                }

                MediaType responseContentType = clientResponse.getHeaders().getContentType();
                Class<?> responseType = binaryResponse || DelegatingHttpEntityMessageConverter.isBinaryMediaType(responseContentType)
                        ? byte[].class : String.class;
                Object body = clientResponse.bodyTo(responseType);
                return ResponseEntity.status(clientResponse.getStatusCode())
                        .headers(clientResponse.getHeaders())
                        .body(body);
            });

            logger.debug("HTTP message was sent to endpoint: '{}'", endpointUri);
            correlationManager.store(correlationKey, getEndpointConfiguration().getMessageConverter().convertInbound(response, getEndpointConfiguration(), context));
        } catch (HttpErrorPropagatingException e) {
            logger.warn("Caught HTTP rest client exception: {}", getRootCause(e).getMessage());
            logger.debug("Propagating HTTP rest client exception according to error handling strategy");
            Message responseMessage = getEndpointConfiguration().getMessageConverter().convertInbound(
                    new ResponseEntity<>(e.getResponseBodyAsString(), e.getResponseHeaders(), e.getStatusCode()), getEndpointConfiguration(), context);
            correlationManager.store(correlationKey, responseMessage);
        }
    }

    @Override
    public Message receive(TestContext context) {
        return receive(correlationManager.getCorrelationKey(getCorrelationKeyName(), context), context);
    }

    @Override
    public Message receive(String selector, TestContext context) {
        return receive(selector, context, getEndpointConfiguration().getTimeout());
    }

    @Override
    public Message receive(TestContext context, long timeout) {
        return receive(correlationManager.getCorrelationKey(getCorrelationKeyName(), context), context, timeout);
    }

    @Override
    public Message receive(String selector, TestContext context, long timeout) {
        Message message = correlationManager.find(selector, timeout);

        String endpointUri;
        if (context.getVariables().containsKey(MessageHeaders.MESSAGE_REPLY_TO + "_" + selector)) {
            endpointUri = context.getVariable(MessageHeaders.MESSAGE_REPLY_TO + "_" + selector);
        } else {
            endpointUri = getName();
        }

        if (message == null) {
            throw new MessageTimeoutException(timeout, endpointUri);
        }

        return message;
    }

    /**
     * Creates a message producer for this endpoint for sending messages
     * to this endpoint.
     */
    @Override
    public Producer createProducer() {
        return this;
    }

    /**
     * Creates a message consumer for this endpoint. Consumer receives
     * messages on this endpoint.
     *
     * @return
     */
    @Override
    public SelectiveConsumer createConsumer() {
        return this;
    }

    /**
     * Sets the correlation manager.
     * @param correlationManager
     */
    public void setCorrelationManager(CorrelationManager<Message> correlationManager) {
        this.correlationManager = correlationManager;
    }

    private String getEndpointUri(HttpMessage httpMessage) {
        if (getEndpointConfiguration().getEndpointUriResolver() != null) {
            return getEndpointConfiguration().getEndpointUriResolver().resolveEndpointUri(httpMessage, getEndpointConfiguration().getRequestUrl());
        } else {
            return getEndpointConfiguration().getRequestUrl();
        }
    }

    private String getCorrelationKeyName() {
        return getEndpointConfiguration().getCorrelator().getCorrelationKeyName(getName());
    }
}
