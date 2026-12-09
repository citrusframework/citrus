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

package org.citrusframework.util;

import java.io.InputStream;
import java.io.Reader;
import java.util.Optional;

import org.citrusframework.message.Message;
import org.citrusframework.message.StructuredPayloadMessage;

public class MessageUtils {

    /**
     * Prevent instantiation of utility class.
     */
    private MessageUtils() {
        // prevent instantiation
    }

    /**
     * Checks if given message payload is of type XML. An empty payload is considered to be a valid Json payload.
     * @param message to check.
     * @return true if message payload is XML, false otherwise.
     */
    public static boolean hasXmlPayload(Message message) {
        if (!(message.getPayload() instanceof String)) {
            return false;
        }

        return Optional.ofNullable(message.getPayload(String.class))
                .map(String::trim)
                .map(payload -> IsXmlPredicate.getInstance().test(payload))
                .orElse(true);
    }

    /**
     * Checks if message payload is of type Json. An empty payload is considered to be a valid Json payload.
     * @param message to check.
     * @return true if payload is Json, false otherwise.
     */
    public static boolean hasJsonPayload(Message message) {
        Object messagePayload = message.getPayload();
        if (!(messagePayload instanceof String) && !hasStructuredTextPayload(message, messagePayload)) {
            return false;
        }

        return Optional.ofNullable(message.getPayload(String.class))
                .map(String::trim)
                .map(payload->IsJsonPredicate.getInstance().test(payload))
                .orElse(true);
    }

    /**
     * Checks if given message is a {@link StructuredPayloadMessage} with a non-binary payload, so that the payload
     * is exposed as dedicated text when it is requested as String. Binary payloads never provide a text
     * representation.
     * @param message to check.
     * @param payload the payload of the message.
     * @return true if the message provides dedicated text for its payload, false otherwise.
     */
    private static boolean hasStructuredTextPayload(Message message, Object payload) {
        return message instanceof StructuredPayloadMessage
                && payload != null
                && !(payload instanceof byte[])
                && !(payload instanceof InputStream)
                && !(payload instanceof Reader);
    }

    /**
     * Checks if message payload is of type Json. An empty payload is considered to be a valid Json payload.
     * @param message to check.
     * @return true if payload is Json, false otherwise.
     */
    public static boolean hasYamlPayload(Message message) {
        if (!(message.getPayload() instanceof String)) {
            return false;
        }

        return Optional.ofNullable(message.getPayload(String.class))
                .map(String::trim)
                .map(payload->IsYamlPredicate.getInstance().test(payload))
                .orElse(true);
    }
}
