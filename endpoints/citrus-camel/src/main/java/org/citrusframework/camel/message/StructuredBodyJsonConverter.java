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

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import org.apache.camel.util.json.Jsoner;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Converts structured inbound Camel payloads (BSON documents, collections, and JSON-compatible maps)
 * into JSON strings so Citrus JSON / JsonPath validators and extractors work transparently without
 * introducing compile-time dependencies on third-party document libraries such as {@code org.bson}.
 */
public final class StructuredBodyJsonConverter {

    private static final Logger logger = LoggerFactory.getLogger(StructuredBodyJsonConverter.class);

    private static final String BSON_DOCUMENT_CLASS = "org.bson.Document";
    private static final String BSON_RAW_DOCUMENT_CLASS = "org.bson.BsonDocument";

    private static final ClassValue<Optional<Method>> BSON_TO_JSON_METHOD = new ClassValue<>() {
        @Override
        protected Optional<Method> computeValue(Class<?> type) {
            Class<?> bsonClass = findBsonDocumentClass(type);
            if (bsonClass == null) {
                return Optional.empty();
            }
            try {
                Method toJson = bsonClass.getMethod("toJson");
                if (String.class.equals(toJson.getReturnType())) {
                    return Optional.of(toJson);
                }
            } catch (NoSuchMethodException e) {
                logger.debug("BSON type {} has no zero-arg toJson() method", bsonClass.getName(), e);
            }
            return Optional.empty();
        }
    };

    private StructuredBodyJsonConverter() {
        // utility class
    }

    /**
     * Converts {@code body} to a JSON {@link String} when it is a BSON document, a {@link Collection},
     * or a JSON-compatible {@link Map}. Returns the original {@code body} unchanged otherwise.
     */
    public static Object convertIfStructured(Object body) {
        if (body == null) {
            return null;
        }

        Optional<Method> bsonToJson = BSON_TO_JSON_METHOD.get(body.getClass());
        if (bsonToJson.isPresent()) {
            String json = invokeBsonToJson(bsonToJson.get(), body);
            return json != null ? json : body;
        }

        if (!(body instanceof Collection<?>) && !(body instanceof Map<?, ?>)) {
            return body;
        }

        StringBuilder out = new StringBuilder();
        Set<Object> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        if (appendValue(body, out, visited)) {
            return out.toString();
        }
        return body;
    }

    private static boolean appendValue(Object value, StringBuilder out, Set<Object> visited) {
        if (value == null) {
            out.append("null");
            return true;
        }
        if (value instanceof Boolean) {
            out.append(value);
            return true;
        }
        if (value instanceof Number number) {
            if (!isJsonSafeNumber(number)) {
                return false;
            }
            out.append(number);
            return true;
        }
        if (value instanceof CharSequence chars) {
            out.append('"').append(Jsoner.escape(chars.toString())).append('"');
            return true;
        }

        Optional<Method> bsonToJson = BSON_TO_JSON_METHOD.get(value.getClass());
        if (bsonToJson.isPresent()) {
            String json = invokeBsonToJson(bsonToJson.get(), value);
            if (json == null) {
                return false;
            }
            out.append(json);
            return true;
        }

        if (value instanceof Collection<?> collection) {
            if (!visited.add(collection)) {
                return false;
            }
            try {
                out.append('[');
                Iterator<?> it = collection.iterator();
                while (it.hasNext()) {
                    if (!appendValue(it.next(), out, visited)) {
                        return false;
                    }
                    if (it.hasNext()) {
                        out.append(',');
                    }
                }
                out.append(']');
                return true;
            } finally {
                visited.remove(collection);
            }
        }

        if (value instanceof Map<?, ?> map) {
            if (!visited.add(map)) {
                return false;
            }
            try {
                out.append('{');
                Iterator<? extends Map.Entry<?, ?>> it = map.entrySet().iterator();
                while (it.hasNext()) {
                    Map.Entry<?, ?> entry = it.next();
                    if (!(entry.getKey() instanceof String key)) {
                        return false;
                    }
                    out.append('"').append(Jsoner.escape(key)).append("\":");
                    if (!appendValue(entry.getValue(), out, visited)) {
                        return false;
                    }
                    if (it.hasNext()) {
                        out.append(',');
                    }
                }
                out.append('}');
                return true;
            } finally {
                visited.remove(map);
            }
        }

        return false;
    }

    private static boolean isJsonSafeNumber(Number number) {
        if (number instanceof Integer
                || number instanceof Long
                || number instanceof Short
                || number instanceof Byte
                || number instanceof BigInteger
                || number instanceof BigDecimal
                || number instanceof AtomicInteger
                || number instanceof AtomicLong) {
            return true;
        }
        if (number instanceof Double d) {
            return Double.isFinite(d);
        }
        if (number instanceof Float f) {
            return Float.isFinite(f);
        }
        return false;
    }

    private static Class<?> findBsonDocumentClass(Class<?> type) {
        for (Class<?> current = type; current != null && current != Object.class; current = current.getSuperclass()) {
            String name = current.getName();
            if (BSON_DOCUMENT_CLASS.equals(name) || BSON_RAW_DOCUMENT_CLASS.equals(name)) {
                return current;
            }
        }
        return null;
    }

    private static String invokeBsonToJson(Method toJson, Object target) {
        try {
            return (String) toJson.invoke(target);
        } catch (ReflectiveOperationException | RuntimeException e) {
            logger.debug("Failed to serialize BSON payload of type {} via toJson()", target.getClass().getName(), e);
            return null;
        }
    }
}