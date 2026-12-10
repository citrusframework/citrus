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

package org.citrusframework.websocket.endpoint;

import java.util.function.Function;
import java.util.function.Predicate;

import org.citrusframework.context.TestContext;
import org.citrusframework.exceptions.MessageTimeoutException;
import org.citrusframework.message.Message;
import org.citrusframework.message.MessageSelector;
import org.citrusframework.message.selector.DelegatingMessageSelector;
import org.citrusframework.messaging.AbstractSelectiveMessageConsumer;
import org.citrusframework.util.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.socket.WebSocketMessage;

/**
 * Consumer polls for incoming messages on web socket handler.
 * Supports message selectors: messages that do not match the selector stay on the web socket handler for later receive operations.
 * @since 2.3
 */
public class WebSocketConsumer extends AbstractSelectiveMessageConsumer {

    /** Logger */
    private static final Logger logger = LoggerFactory.getLogger(WebSocketConsumer.class);

    /**
     * Endpoint configuration
     */
    private final WebSocketEndpointConfiguration endpointConfiguration;

    /**
     * Default constructor using receive timeout setting.
     *
     * @param name
     * @param endpointConfiguration
     */
    public WebSocketConsumer(String name, WebSocketEndpointConfiguration endpointConfiguration) {
        super(name, endpointConfiguration);
        this.endpointConfiguration = endpointConfiguration;
    }

    @Override
    public Message receive(String selector, TestContext context, long timeout) {
        String destination = endpointConfiguration.getEndpointUri();
        Predicate<Message> filter = message -> true;
        if (StringUtils.hasText(selector)) {
            destination += "(" + selector + ")";
            MessageSelector messageSelector = new DelegatingMessageSelector(selector, context);
            filter = messageSelector::accept;
        }

        logger.debug("Waiting {} ms for Web Socket message on '{}' ...", timeout, destination);

        Function<WebSocketMessage<?>, Message> converter = message -> convertInbound(message, context);
        Message receivedMessage = receive(endpointConfiguration, filter, converter, destination, timeout);

        logger.debug("Received Web Socket message");
        context.onInboundMessage(receivedMessage);

        return receivedMessage;
    }

    /**
     * Converts the web socket message to the internal message representation.
     * @param message
     * @param context
     * @return
     */
    private Message convertInbound(WebSocketMessage<?> message, TestContext context) {
        return endpointConfiguration.getMessageConverter().convertInbound(message, endpointConfiguration, context);
    }

    /**
     * Receive web socket message by polling on web socket handler for incoming message that matches the given filter.
     * The handler caches the converted message alongside the raw message, so repeated polling does not
     * re-convert messages that are still waiting in its cache.
     * @param config
     * @param filter
     * @param converter
     * @param destination
     * @param timeout
     * @return
     */
    private Message receive(WebSocketEndpointConfiguration config, Predicate<Message> filter,
                            Function<WebSocketMessage<?>, Message> converter, String destination, long timeout) {
        long timeLeft = timeout;

        Message message = config.getHandler().getMessage(filter, converter);
        while (message == null && timeLeft > 0) {
            timeLeft -= endpointConfiguration.getPollingInterval();
            long sleep = timeLeft > 0 ? endpointConfiguration.getPollingInterval() : endpointConfiguration.getPollingInterval() + timeLeft;
            if (logger.isDebugEnabled()) {
                String msg = "Waiting for message on '%s' - retrying in %s ms";
                logger.debug(String.format(msg, destination, (sleep)));
            }

            try {
                Thread.sleep(sleep);
            } catch (InterruptedException e) {
                logger.warn("Thread interrupted while waiting for message on '{}'", destination, e);
            }

            message = config.getHandler().getMessage(filter, converter);
        }

        if (message == null) {
            throw new MessageTimeoutException(timeout, destination);
        }
        return message;
    }
}
