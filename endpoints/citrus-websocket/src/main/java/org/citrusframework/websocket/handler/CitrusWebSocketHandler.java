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

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.socket.BinaryMessage;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.PongMessage;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.AbstractWebSocketHandler;

import java.io.IOException;
import java.util.Iterator;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Predicate;

/**
 * Web Socket Handler for handling incoming and sending outgoing Web Socket messages
 *
 * @since 2.3
 */
public class CitrusWebSocketHandler extends AbstractWebSocketHandler {

    private static final Logger logger = LoggerFactory.getLogger(CitrusWebSocketHandler.class);

    /** Inbound messages get added by the web socket container threads and polled by message consumers */
    private final Queue<WebSocketMessage<?>> inboundMessages = new ConcurrentLinkedQueue<>();

    /** Sessions get added and removed by the web socket container threads and iterated by message consumers */
    private final Map<String, WebSocketSession> sessions = new ConcurrentHashMap<>();

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        logger.debug("WebSocket connection established ({})", session.getId());
        sessions.put(session.getId(), session);
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        logger.debug("WebSocket endpoint ({}) received text message", session.getId());
        inboundMessages.add(message);
    }

    @Override
    protected void handleBinaryMessage(WebSocketSession session, BinaryMessage message) {
        logger.debug("WebSocket endpoint ({}) received binary message", session.getId());
        inboundMessages.add(message);
    }

    @Override
    protected void handlePongMessage(WebSocketSession session, PongMessage message) {
        logger.debug("WebSocket endpoint ({}) received pong message", session.getId());
        inboundMessages.add(message);
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        logger.error("WebSocket transport error ({})", session.getId(), exception);
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        logger.debug("WebSocket session ({}) closed - status : {}", session.getId(), status);
        sessions.remove(session.getId());
    }

    /**
     * Polls message from internal cache.
     */
    public synchronized WebSocketMessage<?> getMessage() {
        return inboundMessages.poll();
    }

    /**
     * Polls the first message from internal cache that matches the given filter.
     * Messages that do not match stay in the cache in their original order, so later polls can still consume them.
     * @param filter the filter that the polled message must match.
     * @return the first matching message or null if no cached message matches.
     */
    public synchronized WebSocketMessage<?> getMessage(Predicate<WebSocketMessage<?>> filter) {
        Iterator<WebSocketMessage<?>> cachedMessages = inboundMessages.iterator();
        while (cachedMessages.hasNext()) {
            WebSocketMessage<?> message = cachedMessages.next();
            if (filter.test(message)) {
                cachedMessages.remove();
                return message;
            }
        }

        return null;
    }

    /**
     * Publish message to all sessions known to this handler.
     */
    public boolean sendMessage(WebSocketMessage<?> message) {
        boolean sentSuccessfully = false;
        if (sessions.isEmpty()) {
            logger.warn("No Web Socket session exists - message cannot be sent");
        }

        for (WebSocketSession session : sessions.values()) {
            if (session != null && session.isOpen()) {
                try {
                    session.sendMessage(message);
                    sentSuccessfully = true;
                } catch (IOException e) {
                    logger.error("({}) error sending message", session.getId(), e);
                }
            }
        }

        return sentSuccessfully;
    }
}
