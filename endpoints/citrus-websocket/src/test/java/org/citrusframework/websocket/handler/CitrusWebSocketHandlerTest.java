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

import org.citrusframework.message.DefaultMessage;
import org.citrusframework.message.Message;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketMessage;
import org.springframework.web.socket.WebSocketSession;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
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

    @Test
    public void shouldConvertEachCachedMessageOnce() throws Exception {
        handler.handleMessage(session, new TextMessage("Hello"));
        handler.handleMessage(session, new TextMessage("Hola"));
        handler.handleMessage(session, new TextMessage("Hallo"));

        AtomicInteger conversions = new AtomicInteger();
        List<Message> seen = new ArrayList<>();
        Function<WebSocketMessage<?>, Message> converter = message -> {
            conversions.incrementAndGet();
            return new DefaultMessage(message.getPayload());
        };

        // first poll converts every cached message once, even though none matches
        assertNull(handler.getMessage(message -> false, converter));
        assertEquals(3, conversions.get());

        // repeated polls reuse the cached conversions instead of converting again
        assertNull(handler.getMessage(message -> {
            seen.add(message);
            return false;
        }, converter));
        assertEquals(3, conversions.get());

        Message polled = handler.getMessage(message -> "Hola".equals(message.getPayload(String.class)), converter);
        assertEquals("Hola", polled.getPayload());
        assertEquals(3, conversions.get());
        assertSame(seen.stream()
                .filter(message -> "Hola".equals(message.getPayload(String.class)))
                .findFirst()
                .orElseThrow(), polled);

        // messages that did not match stay in the cache with their converted representation
        assertEquals("Hello", handler.getMessage(message -> true, converter).getPayload());
        assertEquals("Hallo", handler.getMessage().getPayload());
        assertEquals(3, conversions.get());
        assertNull(handler.getMessage());
    }

    @Test
    public void shouldConvertEqualMessagesSeparately() throws Exception {
        // equal payloads make both messages equal, so each cached message needs its own converted representation
        handler.handleMessage(session, new TextMessage("Hello", false));
        handler.handleMessage(session, new TextMessage("Hello", true));

        AtomicInteger conversions = new AtomicInteger();
        Function<WebSocketMessage<?>, Message> converter = message -> {
            conversions.incrementAndGet();
            return new org.citrusframework.websocket.message.WebSocketMessage(message.getPayload()).last(message.isLast());
        };

        Message polled = handler.getMessage(message -> ((org.citrusframework.websocket.message.WebSocketMessage) message).isLast(), converter);
        assertTrue(((org.citrusframework.websocket.message.WebSocketMessage) polled).isLast());
        assertEquals(2, conversions.get());

        polled = handler.getMessage(message -> true, converter);
        assertFalse(((org.citrusframework.websocket.message.WebSocketMessage) polled).isLast());
        assertEquals(2, conversions.get());
        assertNull(handler.getMessage());
    }

    @Test
    public void shouldSendMessageWhenSessionIsClosedDuringBroadcast() throws Exception {
        CitrusWebSocketHandler handler = new CitrusWebSocketHandler();

        WebSocketSession firstSession = mock(WebSocketSession.class);
        when(firstSession.getId()).thenReturn("session-1");
        when(firstSession.isOpen()).thenReturn(true);

        WebSocketSession secondSession = mock(WebSocketSession.class);
        when(secondSession.getId()).thenReturn("session-2");
        when(secondSession.isOpen()).thenReturn(true);

        handler.afterConnectionEstablished(firstSession);
        handler.afterConnectionEstablished(secondSession);

        // simulate a container thread closing a session while the test thread is broadcasting
        doAnswer(invocation -> {
            handler.afterConnectionClosed(secondSession, CloseStatus.NORMAL);
            return null;
        }).when(firstSession).sendMessage(any());

        assertTrue(handler.sendMessage(new TextMessage("Hello")));
        verify(firstSession, atLeastOnce()).sendMessage(any());
    }

    @Test
    public void shouldHandleConcurrentSessionLifecycleAndBroadcast() throws Exception {
        CitrusWebSocketHandler handler = new CitrusWebSocketHandler();

        int threadCount = 8;
        int sessionsPerThread = 50;
        List<WebSocketSession> sessions = new ArrayList<>();
        for (int t = 0; t < threadCount; t++) {
            for (int i = 0; i < sessionsPerThread; i++) {
                WebSocketSession session = mock(WebSocketSession.class);
                when(session.getId()).thenReturn("session-" + t + "-" + i);
                when(session.isOpen()).thenReturn(true);
                sessions.add(session);
            }
        }

        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        try {
            CountDownLatch start = new CountDownLatch(1);
            List<Future<?>> futures = new ArrayList<>();
            for (int t = 0; t < threadCount; t++) {
                int offset = t * sessionsPerThread;
                futures.add(executor.submit(() -> {
                    start.await();
                    for (int i = 0; i < sessionsPerThread; i++) {
                        WebSocketSession session = sessions.get(offset + i);
                        handler.afterConnectionEstablished(session);
                        handler.sendMessage(new TextMessage("Hello"));
                        if (i % 2 == 0) {
                            handler.afterConnectionClosed(session, CloseStatus.NORMAL);
                        }
                    }
                    return null;
                }));
            }

            start.countDown();
            for (Future<?> future : futures) {
                future.get(60, TimeUnit.SECONDS);
            }
        } finally {
            executor.shutdownNow();
        }

        WebSocketSession remainingSession = mock(WebSocketSession.class);
        when(remainingSession.getId()).thenReturn("remaining-session");
        when(remainingSession.isOpen()).thenReturn(true);
        handler.afterConnectionEstablished(remainingSession);

        assertTrue(handler.sendMessage(new TextMessage("Hello")));
        verify(remainingSession, atLeastOnce()).sendMessage(any());
    }
}
