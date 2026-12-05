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

package org.citrusframework.websocket.handler;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketMessage;
import org.springframework.web.socket.WebSocketSession;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class CitrusWebSocketHandlerTest {

    private final WebSocketSession session = mock(WebSocketSession.class);

    private CitrusWebSocketHandler handler;

    @BeforeEach
    public void setup() {
        when(session.getId()).thenReturn("test-socket-1");

        handler = new CitrusWebSocketHandler();
        handler.afterConnectionEstablished(session);
    }

    @Test
    public void shouldPollFirstMatchingMessage() throws Exception {
        handler.handleMessage(session, new TextMessage("Hello"));
        handler.handleMessage(session, new TextMessage("Hola"));
        handler.handleMessage(session, new TextMessage("Hallo"));

        assertEquals("Hola", handler.getMessage(message -> message.getPayload().toString().startsWith("Ho")).getPayload());
        assertEquals("Hallo", handler.getMessage(message -> message.getPayload().toString().startsWith("Ha")).getPayload());

        // messages that did not match stay in the cache
        assertEquals("Hello", handler.getMessage().getPayload());
        assertNull(handler.getMessage());
    }

    @Test
    public void shouldKeepMessagesWhenNoMessageMatches() throws Exception {
        handler.handleMessage(session, new TextMessage("Hello"));
        handler.handleMessage(session, new TextMessage("Hallo"));

        assertNull(handler.getMessage(message -> message.getPayload().toString().startsWith("Ho")));

        assertEquals("Hello", handler.getMessage().getPayload());
        assertEquals("Hallo", handler.getMessage().getPayload());
        assertNull(handler.getMessage());
    }

    @Test
    public void shouldPollMatchingMessageInstance() throws Exception {
        // equal payloads make both messages equal, so the handler has to remove the very message that matches
        TextMessage partial = new TextMessage("Hello", false);
        TextMessage last = new TextMessage("Hello", true);
        handler.handleMessage(session, partial);
        handler.handleMessage(session, last);

        WebSocketMessage<?> polled = handler.getMessage(WebSocketMessage::isLast);
        assertSame(last, polled);
        assertTrue(polled.isLast());

        polled = handler.getMessage();
        assertSame(partial, polled);
        assertFalse(polled.isLast());
        assertNull(handler.getMessage());
    }
}
