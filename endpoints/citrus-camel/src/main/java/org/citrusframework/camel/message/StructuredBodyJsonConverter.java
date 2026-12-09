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
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Queue;
import java.util.ServiceLoader;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import org.citrusframework.spi.ResourcePathTypeResolver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Pure-JDK generic converter that serializes structured inbound Camel payloads into JSON strings
 * so Citrus JSON / JsonPath validators and extractors work transparently without coupling
 * {@code citrus-camel} to any third-party database or JSON library.
 *
 * <p>Conversion order:
 * <ol>
 *     <li>Pluggable {@link StructuredBodyJsonSerializer} implementations (from {@link org.citrusframework.spi.ReferenceResolver},
 *     Citrus {@value StructuredBodyJsonSerializer#RESOURCE_PATH} SPI, and Java {@link ServiceLoader}).</li>
 *     <li>Any object exposing a public zero-arg {@code String toJson()} method on a public class or interface.</li>
 *     <li>Standard JDK structured containers ({@link Collection}, {@link Map} with {@link String} keys,
 *     and non-byte arrays) containing JSON-compatible values.</li>
 * </ol>
 */
public final class StructuredBodyJsonConverter {

    private static final Logger logger = LoggerFactory.getLogger(StructuredBodyJsonConverter.class);

    private static final Comparator<StructuredBodyJsonSerializer> BY_ORDER =
            Comparator.comparingInt(StructuredBodyJsonSerializer::order);

    private static final ClassValue<Optional<Method>> PUBLIC_TO_JSON_METHOD = new ClassValue<>() {
        @Override
        protected Optional<Method> computeValue(Class<?> type) {
            return findPublicToJsonMethod(type);
        }
    };

    private static volatile List<StructuredBodyJsonSerializer> discoveredSerializers;

    private StructuredBodyJsonConverter() {
        // utility class
    }

    /**
     * Converts {@code body} to a JSON {@link String} when it is supported by a classpath
     * {@link StructuredBodyJsonSerializer}, exposes a public zero-arg {@code String toJson()} method,
     * or is a JSON-compatible {@link Collection}, {@link Map}, or non-byte array.
     * Returns the original {@code body} unchanged otherwise.
     */
    public static Object convertIfStructured(Object body) {
        return convertIfStructured(body, Collections.emptyList());
    }

    /**
     * Converts {@code body} to a JSON {@link String}, consulting {@code customSerializers}
     * (sorted by {@link StructuredBodyJsonSerializer#order()}) ahead of classpath SPI serializers
     * and built-in generic structural conversion.
     */
    public static Object convertIfStructured(Object body,
                                             Collection<StructuredBodyJsonSerializer> customSerializers) {
        if (body == null) {
            return null;
        }

        List<StructuredBodyJsonSerializer> serializers = combineSerializers(customSerializers);

        String serialized = tryCustomSerializers(body, serializers, true);
        if (serialized != null) {
            return serialized;
        }

        Optional<Method> toJsonMethod = PUBLIC_TO_JSON_METHOD.get(body.getClass());
        if (toJsonMethod.isPresent()) {
            String json = invokeToJson(toJsonMethod.get(), body);
            if (isJsonContainer(json)) {
                return json;
            }
        }

        if (!(body instanceof Collection<?>) && !(body instanceof Map<?, ?>) && !isConvertibleArray(body)) {
            return body;
        }

        StringBuilder out = new StringBuilder();
        Set<Object> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        if (appendValue(body, out, visited, serializers)) {
            return out.toString();
        }
        return body;
    }

    private static boolean appendValue(Object value,
                                       StringBuilder out,
                                       Set<Object> visited,
                                       List<StructuredBodyJsonSerializer> serializers) {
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
            appendJsonString(out, chars);
            return true;
        }
        if (value instanceof Enum<?> enumValue) {
            appendJsonString(out, enumValue.name());
            return true;
        }
        if (value instanceof UUID uuid) {
            appendJsonString(out, uuid.toString());
            return true;
        }
        if (value instanceof Date date) {
            appendJsonString(out, date.toInstant().toString());
            return true;
        }
        if (value instanceof Instant
                || value instanceof OffsetDateTime
                || value instanceof ZonedDateTime
                || value instanceof LocalDate
                || value instanceof LocalDateTime
                || value instanceof LocalTime) {
            appendJsonString(out, value.toString());
            return true;
        }

        String customJson = tryCustomSerializers(value, serializers, false);
        if (customJson != null) {
            out.append(customJson);
            return true;
        }

        Optional<Method> toJsonMethod = PUBLIC_TO_JSON_METHOD.get(value.getClass());
        if (toJsonMethod.isPresent()) {
            String json = invokeToJson(toJsonMethod.get(), value);
            if (isJsonValue(json)) {
                out.append(json);
                return true;
            }
            return false;
        }

        if (value instanceof Collection<?> collection) {
            if (!visited.add(collection)) {
                return false;
            }
            try {
                out.append('[');
                Iterator<?> it = collection.iterator();
                while (it.hasNext()) {
                    if (!appendValue(it.next(), out, visited, serializers)) {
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
                    appendJsonString(out, key);
                    out.append(':');
                    if (!appendValue(entry.getValue(), out, visited, serializers)) {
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

        if (isConvertibleArray(value)) {
            return appendArray(value, out, visited, serializers);
        }

        return false;
    }

    private static boolean isConvertibleArray(Object value) {
        return value instanceof Object[]
                || value instanceof int[]
                || value instanceof long[]
                || value instanceof short[]
                || value instanceof double[]
                || value instanceof float[]
                || value instanceof boolean[];
    }

    private static boolean appendArray(Object array,
                                       StringBuilder out,
                                       Set<Object> visited,
                                       List<StructuredBodyJsonSerializer> serializers) {
        if (array instanceof Object[] objects) {
            if (!visited.add(objects)) {
                return false;
            }
            try {
                out.append('[');
                for (int i = 0; i < objects.length; i++) {
                    if (i > 0) {
                        out.append(',');
                    }
                    if (!appendValue(objects[i], out, visited, serializers)) {
                        return false;
                    }
                }
                out.append(']');
                return true;
            } finally {
                visited.remove(objects);
            }
        }
        if (array instanceof int[] ints) {
            out.append('[');
            for (int i = 0; i < ints.length; i++) {
                if (i > 0) {
                    out.append(',');
                }
                out.append(ints[i]);
            }
            out.append(']');
            return true;
        }
        if (array instanceof long[] longs) {
            out.append('[');
            for (int i = 0; i < longs.length; i++) {
                if (i > 0) {
                    out.append(',');
                }
                out.append(longs[i]);
            }
            out.append(']');
            return true;
        }
        if (array instanceof short[] shorts) {
            out.append('[');
            for (int i = 0; i < shorts.length; i++) {
                if (i > 0) {
                    out.append(',');
                }
                out.append(shorts[i]);
            }
            out.append(']');
            return true;
        }
        if (array instanceof double[] doubles) {
            out.append('[');
            for (int i = 0; i < doubles.length; i++) {
                if (!Double.isFinite(doubles[i])) {
                    return false;
                }
                if (i > 0) {
                    out.append(',');
                }
                out.append(doubles[i]);
            }
            out.append(']');
            return true;
        }
        if (array instanceof float[] floats) {
            out.append('[');
            for (int i = 0; i < floats.length; i++) {
                if (!Float.isFinite(floats[i])) {
                    return false;
                }
                if (i > 0) {
                    out.append(',');
                }
                out.append(floats[i]);
            }
            out.append(']');
            return true;
        }
        if (array instanceof boolean[] booleans) {
            out.append('[');
            for (int i = 0; i < booleans.length; i++) {
                if (i > 0) {
                    out.append(',');
                }
                out.append(booleans[i]);
            }
            out.append(']');
            return true;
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

    private static void appendJsonString(StringBuilder out, CharSequence value) {
        out.append('"');
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\b' -> out.append("\\b");
                case '\f' -> out.append("\\f");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        out.append('"');
    }

    private static boolean isJsonContainer(String json) {
        if (json == null) {
            return false;
        }
        String trimmed = json.trim();
        return (trimmed.startsWith("{") && trimmed.endsWith("}"))
                || (trimmed.startsWith("[") && trimmed.endsWith("]"));
    }

    private static boolean isJsonValue(String json) {
        if (json == null) {
            return false;
        }
        String trimmed = json.trim();
        if (trimmed.isEmpty()) {
            return false;
        }
        if (isJsonContainer(trimmed)
                || "true".equals(trimmed)
                || "false".equals(trimmed)
                || "null".equals(trimmed)) {
            return true;
        }
        if (trimmed.length() >= 2 && trimmed.startsWith("\"") && trimmed.endsWith("\"")) {
            return true;
        }
        try {
            new BigDecimal(trimmed);
            return true;
        } catch (NumberFormatException ignored) {
            return false;
        }
    }

    private static Optional<Method> findPublicToJsonMethod(Class<?> type) {
        Queue<Class<?>> queue = new ArrayDeque<>();
        Set<Class<?>> seen = new HashSet<>();
        queue.add(type);
        seen.add(type);

        while (!queue.isEmpty()) {
            Class<?> current = queue.poll();
            if (current == Object.class) {
                continue;
            }
            if (Modifier.isPublic(current.getModifiers())) {
                try {
                    Method toJson = current.getMethod("toJson");
                    if (String.class.equals(toJson.getReturnType())) {
                        return Optional.of(toJson);
                    }
                } catch (NoSuchMethodException ignored) {
                    // continue walking hierarchy
                }
            }

            Class<?> superclass = current.getSuperclass();
            if (superclass != null && seen.add(superclass)) {
                queue.add(superclass);
            }
            for (Class<?> iface : current.getInterfaces()) {
                if (seen.add(iface)) {
                    queue.add(iface);
                }
            }
        }
        return Optional.empty();
    }

    private static String invokeToJson(Method toJson, Object target) {
        try {
            return (String) toJson.invoke(target);
        } catch (ReflectiveOperationException | RuntimeException e) {
            logger.debug("Failed to serialize payload of type {} via toJson()", target.getClass().getName(), e);
            return null;
        }
    }

    private static String tryCustomSerializers(Object value,
                                               List<StructuredBodyJsonSerializer> serializers,
                                               boolean requireJsonContainer) {
        if (serializers.isEmpty()) {
            return null;
        }
        for (StructuredBodyJsonSerializer serializer : serializers) {
            try {
                if (serializer != null && serializer.supports(value)) {
                    String json = serializer.toJson(value);
                    if (requireJsonContainer ? isJsonContainer(json) : isJsonValue(json)) {
                        return json;
                    }
                }
            } catch (RuntimeException e) {
                logger.debug("StructuredBodyJsonSerializer {} failed for payload of type {}",
                        serializer.getClass().getName(), value.getClass().getName(), e);
            }
        }
        return null;
    }

    private static List<StructuredBodyJsonSerializer> combineSerializers(
            Collection<StructuredBodyJsonSerializer> customSerializers) {
        List<StructuredBodyJsonSerializer> spi = getDiscoveredSerializers();
        if (customSerializers == null || customSerializers.isEmpty()) {
            return spi;
        }
        List<StructuredBodyJsonSerializer> combined = new ArrayList<>(customSerializers.size() + spi.size());
        List<StructuredBodyJsonSerializer> sortedCustom = new ArrayList<>(customSerializers);
        sortedCustom.sort(BY_ORDER);
        combined.addAll(sortedCustom);
        combined.addAll(spi);
        return combined;
    }

    private static List<StructuredBodyJsonSerializer> getDiscoveredSerializers() {
        List<StructuredBodyJsonSerializer> result = discoveredSerializers;
        if (result != null) {
            return result;
        }
        synchronized (StructuredBodyJsonConverter.class) {
            if (discoveredSerializers == null) {
                Map<Class<?>, StructuredBodyJsonSerializer> unique = new LinkedHashMap<>();
                try {
                    Map<String, StructuredBodyJsonSerializer> resolved =
                            new ResourcePathTypeResolver(StructuredBodyJsonSerializer.RESOURCE_PATH)
                                    .resolveAll();
                    for (StructuredBodyJsonSerializer serializer : resolved.values()) {
                        unique.putIfAbsent(serializer.getClass(), serializer);
                    }
                } catch (RuntimeException e) {
                    logger.debug("Failed to resolve StructuredBodyJsonSerializer instances from {}",
                            StructuredBodyJsonSerializer.RESOURCE_PATH, e);
                }
                try {
                    for (StructuredBodyJsonSerializer serializer : ServiceLoader.load(StructuredBodyJsonSerializer.class)) {
                        unique.putIfAbsent(serializer.getClass(), serializer);
                    }
                } catch (RuntimeException e) {
                    logger.debug("Failed to load StructuredBodyJsonSerializer instances via ServiceLoader", e);
                }
                List<StructuredBodyJsonSerializer> loaded = new ArrayList<>(unique.values());
                loaded.sort(BY_ORDER);
                discoveredSerializers = List.copyOf(loaded);
            }
            return discoveredSerializers;
        }
    }
}
