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

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import org.citrusframework.message.DefaultMessage;
import org.citrusframework.message.Message;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 * @since 5.3.0
 */
class MessageUtilsTest {

    @Test
    void shouldDetectJsonOnPlainStringPayload() {
        Assertions.assertTrue(MessageUtils.hasJsonPayload(new DefaultMessage("{\"id\": 1}")));
        Assertions.assertTrue(MessageUtils.hasJsonPayload(new DefaultMessage("  [1, 2]  ")));
        Assertions.assertFalse(MessageUtils.hasJsonPayload(new DefaultMessage("<id>1</id>")));
    }

    @Test
    void shouldNotDetectJsonOnObjectPayloadWithDefaultStringConversion() {
        Message message = new DefaultMessage(Map.of("id", 1));

        Assertions.assertFalse(MessageUtils.hasJsonPayload(message));
        Assertions.assertFalse(MessageUtils.hasJsonPayload(new DefaultMessage(new byte[] {1, 2})));
        Assertions.assertFalse(MessageUtils.hasJsonPayload(new DefaultMessage(
                new ByteArrayInputStream("{}".getBytes(StandardCharsets.UTF_8)))));
        Assertions.assertFalse(MessageUtils.hasJsonPayload(new DefaultMessage((Object) null)));
    }

    @Test
    void shouldDetectJsonOnObjectPayloadWithDedicatedTextRepresentation() {
        Message message = new LazyTextMessage(Map.of("id", 1), "{\"id\": 1}");
        Message xmlMessage = new LazyTextMessage(Map.of("id", 1), "<id>1</id>");

        Assertions.assertTrue(MessageUtils.hasJsonPayload(message));
        Assertions.assertEquals("JSON", message.getType());
        Assertions.assertFalse(MessageUtils.hasJsonPayload(xmlMessage));
    }

    @Test
    void shouldNotDetectJsonOnBinaryPayloadEvenWithDedicatedTextRepresentation() {
        InputStream stream = new ByteArrayInputStream("{}".getBytes(StandardCharsets.UTF_8));
        Message message = new LazyTextMessage(stream, "{}");

        Assertions.assertFalse(MessageUtils.hasJsonPayload(message));
    }

    private static final class LazyTextMessage extends DefaultMessage {

        private final String text;

        LazyTextMessage(Object payload, String text) {
            super(payload);
            this.text = text;
        }

        @Override
        public <T> T getPayload(Class<T> type) {
            if (String.class.equals(type)) {
                return type.cast(text);
            }

            return super.getPayload(type);
        }
    }
}
