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

package org.citrusframework.camel.actions.infra;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.citrusframework.TestResource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A Camel infra service started by a test action, exposed to the test report.
 * <p>
 * Infra services are plain objects that are started reflectively, so the state of the service is read
 * reflectively on every call: services that wrap a container (a {@code ContainerService} interface or a
 * {@code getContainer} method) are reported as containers with the container logs as output, all other
 * services are reported as integrations with their service properties as output. The output is captured
 * before the service is shut down, because the output of a removed container cannot be read any more.
 * No method ever throws.
 */
public class CamelInfraResource implements TestResource {

    /** Suffix of the test context variable that holds the resource of a started Camel infra service. */
    public static final String CONTEXT_VARIABLE_SUFFIX = ":citrus-resource";

    private static final Logger logger = LoggerFactory.getLogger(CamelInfraResource.class);

    private static final String RUNNING_STATUS = "running";
    private static final String STOPPED_BY_TEST_STATUS = "stopped by the test";
    private static final String STOPPED_STATUS = "stopped";
    private static final String UNKNOWN_STATUS = "unknown";

    private static final String CAUSED_BY_PREFIX = "Caused by:";

    private static final String REDACTED = "<redacted>";

    /** Credential pairs embedded in property values, for example {@code password=secret}. */
    private static final Pattern CREDENTIAL_PATTERN = Pattern.compile(
            "(?i)(password|secret|token|credential|api[-_.]?key)\\s*[=:]\\s*[^;,\\s]+");

    /** User info of a URL, for example {@code tcp://user:secret@host:port}. */
    private static final Pattern URL_USER_INFO_PATTERN = Pattern.compile("(://[^/:@\\s]+):[^@\\s]+@");

    private final String name;
    private final Object serviceInstance;
    private final Map<String, Object> serviceProperties;

    private volatile boolean stoppedByTest;
    private volatile String capturedOutput;
    private volatile Object container;

    public CamelInfraResource(String name, Object serviceInstance) {
        this(name, serviceInstance, Map.of());
    }

    public CamelInfraResource(String name, Object serviceInstance, Map<String, Object> serviceProperties) {
        this.name = name;
        this.serviceInstance = serviceInstance;
        this.serviceProperties = serviceProperties == null ? Map.of() : new LinkedHashMap<>(serviceProperties);
    }

    boolean wrapsInstance(Object instance) {
        return instance != null && serviceInstance == instance;
    }

    public void captureBeforeStop() {
        capturedOutput = read(this::output, null);
    }

    public void markStoppedByTest() {
        stoppedByTest = true;
    }

    @Override
    public Kind getKind() {
        return read(() -> wrapsContainerService() || container() != null ? Kind.CONTAINER : Kind.INTEGRATION, Kind.INTEGRATION);
    }

    @Override
    public String getName() {
        return read(() -> name, null);
    }

    @Override
    public String getId() {
        return read(() -> {
            Object containerInstance = container();
            return asString(invokeNoArg(containerInstance != null ? containerInstance : serviceInstance, "getContainerId"));
        }, null);
    }

    @Override
    public String getStatus() {
        return read(() -> {
            Object containerInstance = container();
            if (containerInstance != null) {
                return statusOf(containerInstance, STOPPED_STATUS);
            }
            if (serviceInstance == null) {
                return stoppedByTest ? STOPPED_BY_TEST_STATUS : UNKNOWN_STATUS;
            }
            return statusOf(serviceInstance, RUNNING_STATUS);
        }, UNKNOWN_STATUS);
    }

    @Override
    public String getError() {
        return read(() -> extractLastCausedBy(output()), null);
    }

    @Override
    public String getOutputTail(int lines) {
        return read(() -> String.join("\n", tail(output(), lines)), "");
    }

    @Override
    public String getOutput() {
        return read(this::output, "");
    }

    /**
     * Reads the status via the {@code isRunning} probe of the service or container. A running target is
     * always reported as running, even when it was marked as stopped: a failed shutdown must not report a
     * service that still runs as stopped. A target without a probe falls back to the given default status,
     * or to the stopped-by-test status when it was marked.
     */
    private String statusOf(Object target, String defaultStatus) {
        if (!hasMethod(target, "isRunning")) {
            return stoppedByTest ? STOPPED_BY_TEST_STATUS : defaultStatus;
        }
        Boolean running = asBoolean(invokeNoArg(target, "isRunning"));
        if (running == null) {
            return stoppedByTest ? STOPPED_BY_TEST_STATUS : UNKNOWN_STATUS;
        }
        if (running) {
            return RUNNING_STATUS;
        }
        return stoppedByTest ? STOPPED_BY_TEST_STATUS : STOPPED_STATUS;
    }

    private String output() {
        String captured = capturedOutput;
        if (captured != null) {
            return captured;
        }
        Object containerInstance = container();
        if (containerInstance != null) {
            String logs = asString(invokeNoArg(containerInstance, "getLogs"));
            if (logs != null) {
                return logs;
            }
        }
        String logs = asString(invokeNoArg(serviceInstance, "getLogs"));
        return logs != null ? logs : renderServiceProperties();
    }

    private String renderServiceProperties() {
        return serviceProperties.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(entry -> "%s=%s".formatted(entry.getKey(), renderValue(entry.getKey(), entry.getValue())))
                .collect(Collectors.joining("\n"));
    }

    /**
     * Renders a property value. Values of sensitive keys are redacted as a whole, nested maps are rendered
     * recursively with each entry masked by its own key, and embedded credentials in plain values are
     * redacted, so no credential of the service ends up in the report.
     */
    private static String renderValue(String key, Object value) {
        if (isSensitive(key)) {
            return REDACTED;
        }
        if (value instanceof Map<?, ?> map) {
            return map.entrySet().stream()
                    .map(entry -> "%s=%s".formatted(entry.getKey(), renderValue(String.valueOf(entry.getKey()), entry.getValue())))
                    .sorted()
                    .collect(Collectors.joining(", ", "{", "}"));
        }
        if (value instanceof Collection<?> collection) {
            return collection.stream()
                    .map(item -> item instanceof Map<?, ?> map ? renderValue(key, map) : redactSecrets(String.valueOf(item)))
                    .collect(Collectors.joining(", ", "[", "]"));
        }
        return value == null ? "" : redactSecrets(String.valueOf(value));
    }

    private static boolean isSensitive(String key) {
        String normalized = key.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        return normalized.contains("password") || normalized.contains("secret") || normalized.contains("token")
                || normalized.contains("credential") || normalized.contains("apikey") || normalized.contains("jaas");
    }

    /**
     * Redacts credential patterns embedded in a property value, such as {@code password=...} pairs and
     * URL user info.
     */
    private static String redactSecrets(String value) {
        String redacted = CREDENTIAL_PATTERN.matcher(value).replaceAll("$1=" + REDACTED);
        return URL_USER_INFO_PATTERN.matcher(redacted).replaceAll("$1:" + REDACTED + "@");
    }

    private Object container() {
        Object resolved = container;
        if (resolved != null) {
            return resolved;
        }
        if (serviceInstance == null) {
            return null;
        }
        Object candidate = invokeNoArg(serviceInstance, "getContainer");
        if (candidate != null && hasContainerMethods(candidate)) {
            container = candidate;
            return candidate;
        }
        if (hasMethod(serviceInstance, "getContainerId")) {
            container = serviceInstance;
            return serviceInstance;
        }
        return null;
    }

    private boolean wrapsContainerService() {
        if (serviceInstance == null) {
            return false;
        }
        for (Class<?> type = serviceInstance.getClass(); type != null; type = type.getSuperclass()) {
            if (hasContainerServiceInterface(type)) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasContainerServiceInterface(Class<?> type) {
        for (Class<?> iface : type.getInterfaces()) {
            if (iface.getName().contains("ContainerService") || hasContainerServiceInterface(iface)) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasContainerMethods(Object target) {
        return hasMethod(target, "getContainerId") || hasMethod(target, "getLogs");
    }

    private static boolean hasMethod(Object target, String method) {
        if (target == null) {
            return false;
        }
        try {
            target.getClass().getMethod(method);
            return true;
        } catch (NoSuchMethodException | RuntimeException e) {
            return false;
        }
    }

    private Object invokeNoArg(Object target, String method) {
        if (target == null) {
            return null;
        }
        try {
            Method m = target.getClass().getMethod(method);
            return m.invoke(target);
        } catch (ReflectiveOperationException | RuntimeException e) {
            logger.debug("Failed to read '{}' of Camel infra service '{}'", method, name, e);
            return null;
        }
    }

    private static String asString(Object v) {
        return v instanceof String s ? s : null;
    }

    private static Boolean asBoolean(Object v) {
        return v instanceof Boolean b ? b : null;
    }

    private static String extractLastCausedBy(String output) {
        if (output == null || output.isBlank()) {
            return null;
        }
        String last = null;
        for (String line : output.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.startsWith(CAUSED_BY_PREFIX)) {
                last = trimmed;
            }
        }
        return last == null ? null : last.substring(CAUSED_BY_PREFIX.length()).trim();
    }

    private static List<String> tail(String output, int lines) {
        if (output == null || output.isBlank()) {
            return List.of();
        }
        String[] all = output.split("\\R");
        int start = Math.max(0, all.length - Math.max(lines, 0));
        List<String> result = new ArrayList<>();
        for (int i = start; i < all.length; i++) {
            result.add(all[i]);
        }
        return result;
    }

    private <T> T read(Supplier<T> value, T fallback) {
        try {
            return value.get();
        } catch (RuntimeException e) {
            logger.debug("Failed to read the state of Camel infra service '{}'", name, e);
            return fallback;
        }
    }
}
