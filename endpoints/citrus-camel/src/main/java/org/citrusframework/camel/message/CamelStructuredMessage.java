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


package org.citrusframework.camel.message;

import java.util.Collection;
import java.util.Map;

import org.citrusframework.message.DefaultMessage;
import org.citrusframework.message.StructuredPayloadMessage;

/**
 * Inbound Camel message that keeps the original structured payload object (e.g. {@code org.bson.Document},
 * {@code List}, {@code Map}) and converts it to JSON only when the payload is requested as a {@link String}.
 * This lets validation callbacks work with the raw Java object while JSON and JsonPath validation,
 * JsonPath variable extraction and message printing read the same message as JSON text. The message is a
 * {@link StructuredPayloadMessage}, so message type detection inspects that JSON text.
 * <p>
 * The JSON text is computed on first access and cached. It is recomputed after {@link #setPayload(Object)}.
 * Payloads that have no JSON representation keep their default {@code String} conversion.
 *
 * @since 5.3.0
 */
public class CamelStructuredMessage extends DefaultMessage implements StructuredPayloadMessage {

    private final Collection<StructuredBodyJsonSerializer> serializers;

    private volatile boolean jsonResolved;
    private volatile String json;

    public CamelStructuredMessage(Object payload, Map<String, Object> headers,
                                  Collection<StructuredBodyJsonSerializer> serializers) {
        super(payload, headers);
        this.serializers = serializers;
    }

    @Override
    public <T> T getPayload(Class<T> type) {
        if (String.class.equals(type)) {
            String jsonPayload = resolveJson();
            if (jsonPayload != null) {
                return type.cast(jsonPayload);
            }
        }

        return super.getPayload(type);
    }

    @Override
    public CamelStructuredMessage setPayload(Object payload) {
        synchronized (this) {
            jsonResolved = false;
            json = null;
            super.setPayload(payload);
            return this;
        }
    }

    private String resolveJson() {
        synchronized (this) {
            if (!jsonResolved) {
                Object converted = StructuredBodyJsonConverter.convertIfStructured(getPayload(), serializers);
                if (converted instanceof String convertedJson) {
                    json = convertedJson;
                }
                jsonResolved = true;
            }

            // Return the cached value while still holding the monitor. setPayload() clears it under
            // the same monitor, so reading it after leaving the block could observe null and fall
            // back to the replaced payload's default String conversion.
            return json;
        }
    }
}
