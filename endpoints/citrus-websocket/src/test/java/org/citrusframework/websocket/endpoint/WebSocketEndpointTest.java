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

import org.citrusframework.exceptions.ActionTimeoutException;
import org.citrusframework.message.DefaultMessage;
import org.citrusframework.context.TestContext;
import org.citrusframework.message.Message;
import org.citrusframework.junit.jupiter.AbstractUnitTest;
import org.citrusframework.messaging.SelectiveConsumer;
import org.citrusframework.websocket.handler.CitrusWebSocketHandler;
import org.citrusframework.websocket.message.WebSocketMessage;
import org.citrusframework.websocket.message.WebSocketMessageConverter;
import org.citrusframework.websocket.server.WebSocketServerEndpointConfiguration;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.web.socket.*;

import static org.mockito.Mockito.*;

public class WebSocketEndpointTest extends AbstractUnitTest {

    private WebSocketSession session = Mockito.mock(WebSocketSession.class);
    private WebSocketSession session2 = Mockito.mock(WebSocketSession.class);
    private WebSocketSession session3 = Mockito.mock(WebSocketSession.class);

    @Test
    public void testWebSocketEndpoint() throws Exception {
        WebSocketServerEndpointConfiguration endpointConfiguration = new WebSocketServerEndpointConfiguration();
        WebSocketEndpoint webSocketEndpoint = new WebSocketEndpoint(endpointConfiguration);
        String endpointUri = "/test";

        CitrusWebSocketHandler handler = new CitrusWebSocketHandler();
        endpointConfiguration.setHandler(handler);

        final String requestBody = "<TestRequest><Message>Hello World!</Message></TestRequest>";

        final Message responseMessage = new DefaultMessage("<TestResponse><Message>Hello World!</Message></TestResponse>");

        endpointConfiguration.setEndpointUri(endpointUri);

        reset(session);

        when(session.getId()).thenReturn("test-socket-1");
        when(session.isOpen()).thenReturn(true);

        doAnswer(invocation -> {
            org.springframework.web.socket.WebSocketMessage request = (org.springframework.web.socket.WebSocketMessage) invocation.getArguments()[0];

            Assertions.assertTrue(TextMessage.class.isInstance(request));
            Assertions.assertEquals(responseMessage.getPayload(String.class), ((TextMessage)request).getPayload());
            Assertions.assertTrue(request.isLast());
            return null;
        }).when(session).sendMessage(any(org.springframework.web.socket.WebSocketMessage.class));

        handler.afterConnectionEstablished(session);
        handler.handleMessage(session, new TextMessage(requestBody));

        WebSocketMessage requestMessage = (WebSocketMessage) webSocketEndpoint.createConsumer().receive(context);
        Assertions.assertEquals(requestBody, requestMessage.getPayload());
        Assertions.assertTrue(requestMessage.isLast());

        webSocketEndpoint.createProducer().send(responseMessage, context);

    }

    @Test
    public void testWebSocketEndpointMultipleSessions() throws Exception {
        WebSocketServerEndpointConfiguration endpointConfiguration = new WebSocketServerEndpointConfiguration();
        WebSocketEndpoint webSocketEndpoint = new WebSocketEndpoint(endpointConfiguration);
        String endpointUri = "/test";

        CitrusWebSocketHandler handler = new CitrusWebSocketHandler();
        endpointConfiguration.setHandler(handler);

        final String requestBody = "<TestRequest><Message>Hello World!</Message></TestRequest>";

        final Message responseMessage = new DefaultMessage("<TestResponse><Message>Hello World!</Message></TestResponse>");

        endpointConfiguration.setEndpointUri(endpointUri);

        reset(session, session2, session3);

        when(session.getId()).thenReturn("test-socket-1");
        when(session2.getId()).thenReturn("test-socket-2");
        when(session3.getId()).thenReturn("test-socket-3");
        when(session.isOpen()).thenReturn(true);
        when(session2.isOpen()).thenReturn(true);

        doAnswer(invocation -> {
            org.springframework.web.socket.WebSocketMessage request = (org.springframework.web.socket.WebSocketMessage) invocation.getArguments()[0];

            Assertions.assertTrue(TextMessage.class.isInstance(request));
            Assertions.assertEquals(responseMessage.getPayload(String.class), ((TextMessage)request).getPayload());
            Assertions.assertTrue(request.isLast());
            return null;
        }).when(session).sendMessage(any(org.springframework.web.socket.WebSocketMessage.class));

        doAnswer(invocation -> {
            org.springframework.web.socket.WebSocketMessage request = (org.springframework.web.socket.WebSocketMessage) invocation.getArguments()[0];

            Assertions.assertTrue(TextMessage.class.isInstance(request));
            Assertions.assertEquals(responseMessage.getPayload(String.class), ((TextMessage)request).getPayload());
            Assertions.assertTrue(request.isLast());
            return null;
        }).when(session2).sendMessage(any(org.springframework.web.socket.WebSocketMessage.class));

        handler.afterConnectionEstablished(session);
        handler.afterConnectionEstablished(session2);
        handler.afterConnectionEstablished(session3);
        handler.afterConnectionClosed(session3, CloseStatus.NORMAL);

        handler.handleMessage(session, new TextMessage(requestBody));

        WebSocketMessage requestMessage = (WebSocketMessage) webSocketEndpoint.createConsumer().receive(context);
        Assertions.assertEquals(requestBody, requestMessage.getPayload());
        Assertions.assertTrue(requestMessage.isLast());

        webSocketEndpoint.createProducer().send(responseMessage, context);

    }

    @Test
    public void testWebSocketEndpointTimeout() throws Exception {
        WebSocketServerEndpointConfiguration endpointConfiguration = new WebSocketServerEndpointConfiguration();
        WebSocketEndpoint webSocketEndpoint = new WebSocketEndpoint(endpointConfiguration);
        String endpointUri = "/test";

        CitrusWebSocketHandler handler = new CitrusWebSocketHandler();
        endpointConfiguration.setHandler(handler);
        endpointConfiguration.setEndpointUri(endpointUri);
        endpointConfiguration.setTimeout(1000L);

        reset(session);
        when(session.getId()).thenReturn("test-socket-1");
        handler.afterConnectionEstablished(session);

        try {
            webSocketEndpoint.createConsumer().receive(context, endpointConfiguration.getTimeout());
            Assertions.fail("Missing timeout exception on web socket endpoint");
        } catch (ActionTimeoutException e) {
            Assertions.assertTrue(e.getMessage().contains(endpointUri));
        }

    }

    @Test
    public void testWebSocketEndpointMessageSelector() throws Exception {
        WebSocketServerEndpointConfiguration endpointConfiguration = new WebSocketServerEndpointConfiguration();
        WebSocketEndpoint webSocketEndpoint = new WebSocketEndpoint(endpointConfiguration);

        CitrusWebSocketHandler handler = new CitrusWebSocketHandler();
        endpointConfiguration.setHandler(handler);
        endpointConfiguration.setEndpointUri("/test");

        final String broadcast = "{ \"type\": \"broadcast\", \"text\": \"Hello everyone!\" }";
        final String response = "{ \"type\": \"response\", \"text\": \"Hello Citrus!\" }";

        reset(session);
        when(session.getId()).thenReturn("test-socket-1");
        handler.afterConnectionEstablished(session);

        handler.handleMessage(session, new TextMessage("Hello World!"));
        handler.handleMessage(session, new TextMessage(broadcast));
        handler.handleMessage(session, new TextMessage(response));

        SelectiveConsumer consumer = webSocketEndpoint.createConsumer();

        WebSocketMessage receivedMessage = (WebSocketMessage) consumer.receive("jsonPath:$.type = 'response'", context, 1000L);
        Assertions.assertEquals(response, receivedMessage.getPayload());
        Assertions.assertTrue(receivedMessage.isLast());

        receivedMessage = (WebSocketMessage) consumer.receive("payload = '@contains(broadcast)@'", context, 1000L);
        Assertions.assertEquals(broadcast, receivedMessage.getPayload());

        // message not matching any of the selectors is still available
        receivedMessage = (WebSocketMessage) consumer.receive(context, 1000L);
        Assertions.assertEquals("Hello World!", receivedMessage.getPayload());
    }

    @Test
    public void testWebSocketEndpointMessageSelectorTimeout() throws Exception {
        WebSocketServerEndpointConfiguration endpointConfiguration = new WebSocketServerEndpointConfiguration();
        WebSocketEndpoint webSocketEndpoint = new WebSocketEndpoint(endpointConfiguration);
        String endpointUri = "/test";

        CitrusWebSocketHandler handler = new CitrusWebSocketHandler();
        endpointConfiguration.setHandler(handler);
        endpointConfiguration.setEndpointUri(endpointUri);

        final String broadcast = "{ \"type\": \"broadcast\", \"text\": \"Hello everyone!\" }";

        reset(session);
        when(session.getId()).thenReturn("test-socket-1");
        handler.afterConnectionEstablished(session);
        handler.handleMessage(session, new TextMessage(broadcast));

        SelectiveConsumer consumer = webSocketEndpoint.createConsumer();

        try {
            consumer.receive("jsonPath:$.type = 'response'", context, 1000L);
            Assertions.fail("Missing timeout exception on web socket endpoint");
        } catch (ActionTimeoutException e) {
            Assertions.assertTrue(e.getMessage().contains(endpointUri + "(jsonPath:$.type = 'response')"));
        }

        WebSocketMessage receivedMessage = (WebSocketMessage) consumer.receive(context, 1000L);
        Assertions.assertEquals(broadcast, receivedMessage.getPayload());
    }

    @Test
    public void testWebSocketEndpointMessageSelectorConvertsEachMessageOnce() throws Exception {
        WebSocketServerEndpointConfiguration endpointConfiguration = new WebSocketServerEndpointConfiguration();
        WebSocketEndpoint webSocketEndpoint = new WebSocketEndpoint(endpointConfiguration);

        AtomicInteger conversions = new AtomicInteger();
        endpointConfiguration.setMessageConverter(new WebSocketMessageConverter() {
            @Override
            public Message convertInbound(org.springframework.web.socket.WebSocketMessage externalMessage,
                                          WebSocketEndpointConfiguration config, TestContext context) {
                conversions.incrementAndGet();
                return super.convertInbound(externalMessage, config, context);
            }
        });
        endpointConfiguration.setPollingInterval(50L);

        CitrusWebSocketHandler handler = new CitrusWebSocketHandler();
        endpointConfiguration.setHandler(handler);
        endpointConfiguration.setEndpointUri("/test");

        final String broadcast = "{ \"type\": \"broadcast\", \"text\": \"Hello everyone!\" }";
        final String response = "{ \"type\": \"response\", \"text\": \"Hello Citrus!\" }";

        reset(session);
        when(session.getId()).thenReturn("test-socket-1");
        handler.afterConnectionEstablished(session);

        handler.handleMessage(session, new TextMessage(broadcast));
        handler.handleMessage(session, new TextMessage(response));

        SelectiveConsumer consumer = webSocketEndpoint.createConsumer();

        WebSocketMessage receivedMessage = (WebSocketMessage) consumer.receive("jsonPath:$.type = 'response'", context, 1000L);
        Assertions.assertEquals(response, receivedMessage.getPayload());
        // each cached message is converted once - the matching message is not converted again after the poll
        Assertions.assertEquals(2, conversions.get());

        // repeated polling for a non-matching selector must not re-convert the cached broadcast
        try {
            consumer.receive("jsonPath:$.type = 'unknown'", context, 300L);
            Assertions.fail("Missing timeout exception on web socket endpoint");
        } catch (ActionTimeoutException e) {
            Assertions.assertTrue(e.getMessage().contains("/test(jsonPath:$.type = 'unknown')"));
        }
        Assertions.assertEquals(2, conversions.get());

        // the broadcast is still cached and its converted form is reused on a later receive
        receivedMessage = (WebSocketMessage) consumer.receive("payload = '@contains(broadcast)@'", context, 1000L);
        Assertions.assertEquals(broadcast, receivedMessage.getPayload());
        Assertions.assertEquals(2, conversions.get());
    }

    @Test
    public void testInitializeResolvesEndpointUriVariable() {
        WebSocketServerEndpointConfiguration endpointConfiguration = new WebSocketServerEndpointConfiguration();
        WebSocketEndpoint webSocketEndpoint = new WebSocketEndpoint(endpointConfiguration);
        endpointConfiguration.setEndpointUri("ws://${wsHost}:${wsPort}/ws");

        context.setVariable("wsHost", "wsserver");
        context.setVariable("wsPort", "9090");

        webSocketEndpoint.initialize(context);

        Assertions.assertEquals("ws://wsserver:9090/ws", endpointConfiguration.getEndpointUri());
    }
}
