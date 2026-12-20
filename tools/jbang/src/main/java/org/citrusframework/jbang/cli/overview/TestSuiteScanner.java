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

package org.citrusframework.jbang.cli.overview;

import java.io.IOException;
import java.io.StringReader;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

import org.citrusframework.jbang.cli.overview.TestSuiteOverview.EndpointSummary;
import org.citrusframework.jbang.cli.overview.TestSuiteOverview.ExternalDependencySummary;
import org.citrusframework.jbang.cli.util.CodeAnalyzer;
import org.citrusframework.jbang.cli.util.YamlCodeAnalyzer;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

/**
 * Scans a directory for Citrus test sources and aggregates an overview of the test suite.
 */
public class TestSuiteScanner {

    private static final Set<String> SUPPORTED_EXTENSIONS = Set.of("xml", "yaml", "yml", "groovy", "java");
    private static final Set<String> SKIPPED_DIRECTORIES = Set.of(".git", ".svn", ".hg", ".idea", "target", "build", "node_modules");

    private static final Set<String> KNOWN_ENDPOINT_GROUPS = Set.of(
            "http", "soap", "jms", "kafka", "ftp", "sftp", "scp", "websocket", "grpc", "mail", "ssh",
            "graphql", "jmx", "rmi", "docker", "direct", "camel", "channel", "vertx", "kubernetes", "k8s",
            "playwright", "selenium", "file", "activemq", "smtp", "ws", "wss", "https", "mqtt");

    private static final Set<String> ENDPOINT_SUBTYPES = Set.of(
            "client", "server", "asynchronous", "synchronous", "inOut", "inOnly", "api", "browser");

    private static final List<String> DSL_ORDER = List.of("YAML", "XML", "Groovy", "Java");

    private static final Pattern JAVA_GROOVY_METHOD = Pattern.compile("(?<![\\w$])([A-Za-z_$][\\w$]*)\\s*\\(");
    private static final Pattern ENDPOINT_URI_CALL = Pattern.compile("\\.endpoint\\s*\\(\\s*[\"']([^\"']+)[\"']");
    private static final Pattern CREATE_ENDPOINT_TYPE = Pattern.compile(
            "createEndpoint\\s*\\([^)]*\\)[\\s\\S]{0,300}?\\.type\\s*\\(\\s*[\"']([^\"']+)[\"']");
    private static final Pattern CREATE_ENDPOINT_URI = Pattern.compile(
            "createEndpoint\\s*\\(\\s*[\"']([^\"']+)[\"']");
    private static final Pattern BUILDER_ENDPOINT = Pattern.compile(
            "(?<![\\w$])(http|soap|jms|kafka|ftp|sftp|scp|websocket|grpc|mail|ssh|graphql|jmx|rmi|docker|direct|camel|channel|vertx|kubernetes|k8s|file|activemq)\\s*\\(\\s*\\)\\s*\\.\\s*"
                    + "(client|server|asynchronous|synchronous|inOut|inOnly)\\s*\\(\\s*(?:[\"']([^\"']+)[\"'])?");
    private static final Pattern VALIDATION_BUILDER = Pattern.compile(
            "validation\\s*\\(\\s*\\)\\s*\\.\\s*(json|xml|yaml|plaintext|binary|jsonPath|xpath|groovyText|groovyJson|groovyXml)\\s*\\(");
    private static final Pattern JSON_PATH_CALL = Pattern.compile("\\.jsonPath\\s*\\(");
    private static final Pattern XPATH_CALL = Pattern.compile("\\.xpath\\s*\\(");
    private static final Pattern MESSAGE_TYPE_CALL = Pattern.compile("MessageType\\s*\\.\\s*(JSON|XML|YAML|PLAINTEXT|BINARY)");
    private static final Pattern JDBC_URL = Pattern.compile("jdbc:[a-zA-Z0-9]+:[^\\s\"']+");
    private static final Pattern CONTAINER_CLASS = Pattern.compile("new\\s+([A-Za-z0-9_]+Container)\\s*(?:<[^>]*>)?\\s*\\(");
    private static final Pattern TESTCONTAINERS_BUILDER = Pattern.compile("testcontainers\\s*\\(\\s*\\)");
    private static final Pattern CAMEL_CLI_RUN = Pattern.compile(
            "camel\\s*\\(\\s*\\)\\s*\\.\\s*(?:cli|jbang)\\s*\\(\\s*\\)\\s*\\.\\s*run\\s*\\(");
    private static final Pattern CAMEL_INFRA_RUN = Pattern.compile(
            "camel\\s*\\(\\s*\\)\\s*\\.\\s*infra\\s*\\(\\s*\\)\\s*\\.\\s*run\\s*\\(");
    private static final Pattern CONTAINER_IMAGE = Pattern.compile(
            "testcontainers\\s*\\(\\s*\\)[\\s\\S]{0,250}?\\.(?:image|containerName)\\s*\\(\\s*[\"']([^\"']+)[\"']");
    private static final Pattern CONTAINER_IMAGE_IN_BLOCK = Pattern.compile(
            "\\.(?:image|containerName)\\s*\\(\\s*[\"']([^\"']+)[\"']");

    private final ActionCatalog actionCatalog = new ActionCatalog();

    public TestSuiteOverview scan(Path directory, boolean recursive) throws IOException {
        Path root = directory.toAbsolutePath().normalize();
        if (!Files.exists(root)) {
            throw new IllegalArgumentException("Directory does not exist: " + directory);
        }

        List<Path> files;
        List<String> warnings = new ArrayList<>();
        files = findCandidateFiles(root, recursive, warnings);
        CountingMetrics aggregate = new CountingMetrics();

        for (Path file : files) {
            try {
                FileMetrics metrics = scanFile(file);
                if (metrics == null) {
                    continue;
                }
                if (metrics.warning != null) {
                    warnings.add(metrics.warning);
                    continue;
                }
                aggregate.totalTestFiles++;
                aggregate.dslCounts.merge(metrics.dsl, 1, Integer::sum);
                metrics.actions.forEach((name, count) -> aggregate.actions.merge(name, count, Integer::sum));
                metrics.validations.forEach((name, count) -> aggregate.validations.merge(name, count, Integer::sum));
                metrics.endpoints.forEach((key, endpoint) -> {
                    String endpointKey = endpoint.name() + "|" + endpoint.protocol();
                    aggregate.endpoints.computeIfAbsent(endpointKey,
                            ignored -> new EndpointAccumulator(endpoint.name(), endpoint.protocol())).count++;
                    aggregate.protocols.merge(endpoint.protocol(), 1, Integer::sum);
                });
                aggregate.testcontainers += metrics.testcontainers;
                aggregate.testcontainerDetails.addAll(metrics.testcontainerDetails);
                aggregate.mockServers += metrics.mockServers;
                aggregate.mockServerDetails.addAll(metrics.mockServerDetails);
                aggregate.dbConnections += metrics.dbConnections;
                aggregate.dbDetails.addAll(metrics.dbDetails);
            } catch (Exception e) {
                warnings.add("Skipped %s: %s".formatted(file, message(e)));
            }
        }

        Map<String, Integer> dslCounts = orderedDslCounts(aggregate.dslCounts);
        List<EndpointSummary> endpoints = aggregate.endpoints.values().stream()
                .map(e -> new EndpointSummary(e.name, e.count, e.protocol))
                .sorted(Comparator.comparingInt(EndpointSummary::count).reversed()
                        .thenComparing(EndpointSummary::name, String.CASE_INSENSITIVE_ORDER))
                .toList();

        List<ExternalDependencySummary> external = new ArrayList<>();
        if (aggregate.testcontainers > 0) {
            external.add(new ExternalDependencySummary("Testcontainers", aggregate.testcontainers,
                    aggregate.testcontainerDetails.stream().sorted(String.CASE_INSENSITIVE_ORDER).toList()));
        }
        if (aggregate.mockServers > 0) {
            external.add(new ExternalDependencySummary("Mock servers", aggregate.mockServers,
                    aggregate.mockServerDetails.stream().sorted(String.CASE_INSENSITIVE_ORDER).toList()));
        }
        if (aggregate.dbConnections > 0) {
            external.add(new ExternalDependencySummary("Database connections", aggregate.dbConnections,
                    aggregate.dbDetails.stream().sorted(String.CASE_INSENSITIVE_ORDER).toList()));
        }

        return new TestSuiteOverview(
                root.toString(),
                aggregate.totalTestFiles,
                dslCounts,
                endpoints,
                sortCounts(aggregate.validations),
                sortCounts(aggregate.actions),
                sortCounts(aggregate.protocols),
                external,
                warnings);
    }

    private List<Path> findCandidateFiles(Path root, boolean recursive, List<String> warnings) throws IOException {
        if (Files.isRegularFile(root)) {
            return isSupported(root) ? List.of(root) : List.of();
        }

        if (!Files.isDirectory(root)) {
            throw new IllegalArgumentException("Not a directory: " + root);
        }

        List<Path> files = new ArrayList<>();
        if (recursive) {
            Files.walkFileTree(root, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                    if (!dir.equals(root)) {
                        Path name = dir.getFileName();
                        if (name != null && (SKIPPED_DIRECTORIES.contains(name.toString())
                                || name.toString().startsWith("."))) {
                            return FileVisitResult.SKIP_SUBTREE;
                        }
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                    if (attrs.isRegularFile() && isSupported(file)) {
                        files.add(file);
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(Path file, IOException exception) {
                    warnings.add("Skipped %s: %s".formatted(file, message(exception)));
                    return FileVisitResult.CONTINUE;
                }
            });
            files.sort(Comparator.comparing(Path::toString));
        } else {
            try (Stream<Path> stream = Files.list(root)) {
                stream.filter(Files::isRegularFile)
                        .filter(this::isSupported)
                        .sorted(Comparator.comparing(Path::toString))
                        .forEach(files::add);
            }
        }
        return files;
    }

    private boolean isSupported(Path path) {
        return SUPPORTED_EXTENSIONS.contains(extension(path));
    }

    private String extension(Path path) {
        String name = path.getFileName().toString();
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private FileMetrics scanFile(Path file) throws IOException {
        String content = Files.readString(file);
        String extension = extension(file);
        return switch (extension) {
            case "yaml", "yml" -> scanYaml(file, content);
            case "xml" -> scanXml(file, content);
            case "java" -> scanJava(file, content);
            case "groovy" -> scanGroovy(file, content);
            default -> null;
        };
    }

    private FileMetrics scanYaml(Path file, String content) {
        Object parsed;
        try {
            parsed = new Yaml(new SafeConstructor(new LoaderOptions())).load(sanitizeYaml(content));
        } catch (Exception e) {
            return warningMetrics(file, "Unparseable YAML test file", e);
        }

        if (!(parsed instanceof Map<?, ?> root) || !isCitrusYaml(root)) {
            return null;
        }

        FileMetrics metrics = new FileMetrics("YAML");
        Object endpoints = root.get("endpoints");
        if (endpoints != null) {
            processYamlEndpointDeclarations(endpoints, metrics);
        }
        if (root.containsKey("actions") && !hasYamlSuiteKeys(root) && !root.containsKey("test-suite")) {
            processYamlTest(root, metrics);
        }
        if (root.get("test-suite") instanceof Map<?, ?> suite) {
            processYamlSuite(suite, metrics);
        } else if (hasYamlSuiteKeys(root)) {
            processYamlSuite(root, metrics);
        }
        return metrics.finish();
    }

    private boolean isCitrusYaml(Map<?, ?> root) {
        return root.containsKey("actions")
                || root.containsKey("test-suite")
                || hasYamlSuiteKeys(root);
    }

    private boolean hasYamlSuiteKeys(Map<?, ?> root) {
        return root.containsKey("tests")
                || root.containsKey("beforeAll") || root.containsKey("before-all")
                || root.containsKey("afterAll") || root.containsKey("after-all")
                || root.containsKey("beforeEach") || root.containsKey("before-each")
                || root.containsKey("afterEach") || root.containsKey("after-each");
    }

    /**
     * Citrus validation matchers use the reserved YAML indicator {@code @}, for example {@code @ignore@}.
     * Quote bare scalar values starting with {@code @} so SnakeYAML accepts Citrus test sources.
     */
    private String sanitizeYaml(String content) {
        StringBuilder result = new StringBuilder(content.length() + 16);
        for (String line : content.split("\n", -1)) {
            String sanitized = sanitizeYamlLine(line);
            result.append(sanitized);
            result.append('\n');
        }
        if (!content.endsWith("\n")) {
            result.setLength(result.length() - 1);
        }
        return result.toString();
    }

    private String sanitizeYamlLine(String line) {
        String trimmed = line.stripLeading();
        int indent = line.length() - trimmed.length();
        if (trimmed.isEmpty() || trimmed.startsWith("#")) {
            return line;
        }
        String prefix = line.substring(0, indent);
        if (trimmed.startsWith("- ")) {
            String remainder = trimmed.substring(2);
            String strippedRemainder = remainder.stripLeading();
            int extraSpaces = remainder.length() - strippedRemainder.length();
            if (strippedRemainder.startsWith("@")) {
                return prefix + "- " + " ".repeat(extraSpaces)
                        + "\"" + escapeYaml(strippedRemainder.stripTrailing()) + "\"";
            }
            String sanitized = sanitizeYamlKeyValue(strippedRemainder);
            return prefix + "- " + " ".repeat(extraSpaces) + sanitized;
        }
        return prefix + sanitizeYamlKeyValue(trimmed);
    }

    private String sanitizeYamlKeyValue(String content) {
        int colon = content.indexOf(':');
        if (colon <= 0) {
            return content;
        }
        String afterColon = content.substring(colon + 1);
        String value = afterColon.strip();
        if (value.startsWith("@")) {
            return content.substring(0, colon + 1) + " \"" + escapeYaml(value) + "\"";
        }
        return content;
    }

    private String escapeYaml(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private void processYamlSuite(Map<?, ?> suite, FileMetrics metrics) {
        for (String hook : List.of("beforeAll", "before-all", "afterAll", "after-all",
                "beforeEach", "before-each", "afterEach", "after-each")) {
            Object value = suite.get(hook);
            if (value instanceof List<?> list) {
                processYamlActionList(list, metrics);
            }
        }
        Object tests = suite.get("tests");
        if (tests instanceof List<?> list) {
            for (Object test : list) {
                if (test instanceof Map<?, ?> testMap) {
                    processYamlTest(testMap, metrics);
                }
            }
        }
        if (suite.get("suites") instanceof List<?> nested) {
            for (Object nestedSuite : nested) {
                if (nestedSuite instanceof Map<?, ?> nestedMap) {
                    processYamlSuite(nestedMap, metrics);
                }
            }
        }
    }

    private void processYamlTest(Map<?, ?> test, FileMetrics metrics) {
        for (String key : List.of("before", "actions", "after", "finally")) {
            if (test.get(key) instanceof List<?> list) {
                processYamlActionList(list, metrics);
            }
        }
        if (test.get("test-suite") instanceof Map<?, ?> suite) {
            processYamlSuite(suite, metrics);
        }
    }

    private void processYamlActionList(List<?> actions, FileMetrics metrics) {
        for (Object item : actions) {
            if (item instanceof Map<?, ?> map) {
                processYamlActionSpec(map, metrics);
            }
        }
    }

    private void processYamlActionSpec(Map<?, ?> spec, FileMetrics metrics) {
        for (Map.Entry<?, ?> entry : spec.entrySet()) {
            String token = String.valueOf(entry.getKey());
            if (token.startsWith("$") || token.equals("then") || token.equals("when")) {
                if (entry.getValue() instanceof List<?> nested) {
                    processYamlActionList(nested, metrics);
                }
                continue;
            }
            processYamlActionEntry(token, entry.getValue(), metrics);
        }
    }

    private void processYamlActionEntry(String token, Object value, FileMetrics metrics) {
        String groupCanonical = actionCatalog.lookup(token);
        if (groupCanonical != null && actionCatalog.isGroup(groupCanonical) && value instanceof Map<?, ?> groupBody) {
            List<Map.Entry<?, ?>> childActions = new ArrayList<>();
            for (Map.Entry<?, ?> child : groupBody.entrySet()) {
                if (actionCatalog.lookup(token + ":" + child.getKey()) != null) {
                    childActions.add(child);
                }
            }
            if (!childActions.isEmpty()) {
                processYamlGroupEndpoint(groupCanonical, groupBody, metrics);
                for (Map.Entry<?, ?> child : childActions) {
                    String childPath = token + ":" + child.getKey();
                    ResolvedAction action = resolveYamlAction(childPath, child.getValue());
                    recordAction(action.canonical(), action.label(), metrics, action.body(), null);
                    if (child.getValue() instanceof Map<?, ?> body) {
                        processYamlActionPayload(action.canonical(), body, metrics);
                        processNestedYamlActionLists(body, metrics);
                    } else if (child.getValue() instanceof List<?> list) {
                        processYamlActionList(list, metrics);
                    }
                }
                return;
            }
        }

        ResolvedAction action = resolveYamlAction(token, value);
        recordAction(action.canonical(), action.label(), metrics, action.body(), null);
        if (value instanceof Map<?, ?> body) {
            processYamlActionPayload(action.canonical(), body, metrics);
            processNestedYamlActionLists(body, metrics);
        } else if (value instanceof List<?> list) {
            processYamlActionList(list, metrics);
        }
    }

    private ResolvedAction resolveYamlAction(String token, Object value) {
        String path = token;
        Object current = value;
        String canonical = actionCatalog.lookup(path);
        while (current instanceof Map<?, ?> map && map.size() == 1) {
            Map.Entry<?, ?> child = map.entrySet().iterator().next();
            String candidate = path + ":" + child.getKey();
            String candidateCanonical = actionCatalog.lookup(candidate);
            if (candidateCanonical == null) {
                break;
            }
            path = candidate;
            current = child.getValue();
            canonical = candidateCanonical;
        }
        String label = canonical != null ? actionCatalog.display(canonical) : kebab(token);
        return new ResolvedAction(canonical != null ? canonical : path, label, current);
    }

    private void processYamlActionPayload(String canonical, Map<?, ?> body, FileMetrics metrics) {
        processYamlEmbeddedContent(body, metrics);

        String lower = canonical.toLowerCase(Locale.ROOT);
        if (isSendOrReceiveAction(canonical)) {
            Object endpoint = body.get("endpoint");
            if (endpoint == null) {
                endpoint = body.get("destination");
            }
            if (endpoint == null) {
                endpoint = body.get("uri");
            }
            if (endpoint instanceof String value) {
                processEndpointReference(value, canonical, metrics);
            }
        }

        if (lower.equals("createendpoint")) {
            String type = stringValue(body.get("type"));
            String name = firstNonBlank(stringValue(body.get("name")), stringValue(body.get("endpointName")),
                    stringValue(body.get("id")));
            if (type == null) {
                for (Map.Entry<?, ?> e : body.entrySet()) {
                    String key = String.valueOf(e.getKey());
                    if (!key.equals("name") && !key.equals("endpointName") && !key.equals("id")
                            && e.getValue() instanceof Map<?, ?> nested) {
                        type = key;
                        if (name == null) {
                            name = nestedName(nested);
                        }
                        break;
                    }
                }
            }
            String uri = stringValue(body.get("uri"));
            if (type != null) {
                addEndpointDeclaration(type, null, name, metrics);
            } else if (uri != null) {
                processEndpointDeclarationUri(uri, name, metrics);
            }
        }
    }

    private void processYamlGroupEndpoint(String group, Map<?, ?> body, FileMetrics metrics) {
        for (String subtype : List.of("client", "server")) {
            Object value = body.get(subtype);
            if (value instanceof String endpoint) {
                processGroupEndpointReference(group, subtype, endpoint, metrics);
            }
        }
    }

    private void processGroupEndpointReference(String group, String subtype, String rawValue, FileMetrics metrics) {
        String value = rawValue.trim();
        if (value.isEmpty()) {
            return;
        }
        if (metrics.namedEndpoints.containsKey(value)) {
            return;
        }
        String scheme = scheme(value);
        if (scheme != null && KNOWN_ENDPOINT_GROUPS.contains(scheme)) {
            String action = group + (subtype.equals("server") ? ":receiveRequest" : ":sendRequest");
            processEndpointReference(value, action, metrics);
            return;
        }
        String key = "group:" + group.toLowerCase(Locale.ROOT) + ":" + subtype + ":" + value;
        metrics.endpoints.putIfAbsent(key, new EndpointUse(endpointDisplayName(group, subtype), endpointProtocol(group)));
        metrics.namedEndpoints.putIfAbsent(value, key);
    }

    private void processYamlEmbeddedContent(Object node, FileMetrics metrics) {
        if (node instanceof Map<?, ?> map) {
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                String key = String.valueOf(entry.getKey());
                Object value = entry.getValue();
                if (key.equals("message")) {
                    if (value instanceof Map<?, ?> message) {
                        processYamlMessage(message, metrics);
                    } else if (value instanceof List<?> messages) {
                        for (Object message : messages) {
                            if (message instanceof Map<?, ?> messageMap) {
                                processYamlMessage(messageMap, metrics);
                            }
                        }
                    }
                } else if (key.equals("validate")) {
                    processYamlValidation(value, null, false, metrics);
                } else if (!(value instanceof List<?>) && !key.equals("actions") && !key.equals("finally")
                        && !key.equals("then") && !key.equals("otherwise")) {
                    processYamlEmbeddedContent(value, metrics);
                } else if (value instanceof Map<?, ?>) {
                    processYamlEmbeddedContent(value, metrics);
                }
            }
        } else if (node instanceof List<?> list) {
            for (Object item : list) {
                processYamlEmbeddedContent(item, metrics);
            }
        }
    }

    private boolean isSendOrReceiveAction(String canonical) {
        String last = canonical.contains(":") ? canonical.substring(canonical.lastIndexOf(':') + 1) : canonical;
        String lower = last.toLowerCase(Locale.ROOT);
        return lower.contains("send") || lower.contains("receive");
    }

    private void processNestedYamlActionLists(Object node, FileMetrics metrics) {
        if (node instanceof Map<?, ?> map) {
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                String key = String.valueOf(entry.getKey());
                Object value = entry.getValue();
                if (value instanceof List<?> list && (key.equals("actions") || key.equals("finally")
                        || key.equals("then") || key.equals("otherwise"))) {
                    processYamlActionList(list, metrics);
                } else if (!key.equals("validate") && !key.equals("message")) {
                    processNestedYamlActionLists(value, metrics);
                }
            }
        } else if (node instanceof List<?> list) {
            for (Object item : list) {
                processNestedYamlActionLists(item, metrics);
            }
        }
    }

    private void processYamlMessage(Map<?, ?> message, FileMetrics metrics) {
        String type = normalizeType(stringValue(message.get("type")));
        boolean typeRecorded = false;
        if (type != null) {
            metrics.validations.merge(validationLabelForType(type), 1, Integer::sum);
            typeRecorded = true;
        }

        Object validator = message.get("validator");
        if (validator != null) {
            recordValidatorValue(validator, metrics);
        }
        Object validators = message.get("validators");
        if (validators != null) {
            if (validators instanceof List<?> list) {
                list.forEach(v -> recordValidatorValue(v, metrics));
            } else {
                recordValidatorValue(validators, metrics);
            }
        }

        Object validate = message.get("validate");
        if (validate != null) {
            processYamlValidation(validate, type, typeRecorded, metrics);
        }
    }

    private void processYamlValidation(Object validate, String messageType, boolean typeRecorded, FileMetrics metrics) {
        if (validate instanceof List<?> list) {
            for (Object item : list) {
                processYamlValidation(item, messageType, typeRecorded, metrics);
            }
        } else if (validate instanceof Map<?, ?> map) {
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                String key = String.valueOf(entry.getKey());
                String normalized = key.toLowerCase(Locale.ROOT).replace("-", "").replace("_", "");
                switch (normalized) {
                    case "jsonpath" -> metrics.validations.merge("JSON Path validation", 1, Integer::sum);
                    case "xpath" -> metrics.validations.merge("XPath validation", 1, Integer::sum);
                    case "script" -> metrics.validations.merge("Script validation", 1, Integer::sum);
                    case "header", "headers" -> metrics.validations.merge("Header validation", 1, Integer::sum);
                    case "path" -> {
                        if (!typeRecorded) {
                            String path = stringValue(entry.getValue());
                            if (path == null) {
                                path = stringValue(map.get("expression"));
                            }
                            metrics.validations.merge(path != null && path.startsWith("$")
                                    ? "JSON validation" : "XML validation", 1, Integer::sum);
                        }
                    }
                    default -> {
                        if (entry.getValue() instanceof Map<?, ?> nested && normalized.equals("validate")) {
                            processYamlValidation(nested, messageType, typeRecorded, metrics);
                        } else if (entry.getValue() instanceof Map<?, ?> nested && normalized.startsWith("validate")) {
                            processYamlValidation(nested, messageType, typeRecorded, metrics);
                        }
                    }
                }
            }
        } else if (validate instanceof String && !typeRecorded) {
            metrics.validations.merge(messageType != null ? validationLabelForType(messageType) : "Plaintext validation", 1, Integer::sum);
        }
    }

    private void recordValidatorValue(Object value, FileMetrics metrics) {
        if (value instanceof String text) {
            for (String part : text.split(",")) {
                String label = validationLabelForValidator(part.trim());
                if (label != null) {
                    metrics.validations.merge(label, 1, Integer::sum);
                }
            }
        } else if (value instanceof Map<?, ?> map) {
            processYamlValidation(map, null, false, metrics);
        }
    }

    private void processYamlEndpointDeclarations(Object endpoints, FileMetrics metrics) {
        if (endpoints instanceof List<?> list) {
            for (Object item : list) {
                processYamlEndpointDeclaration(item, metrics);
            }
        } else {
            processYamlEndpointDeclaration(endpoints, metrics);
        }
    }

    private void processYamlEndpointDeclaration(Object node, FileMetrics metrics) {
        if (node instanceof List<?> list) {
            list.forEach(item -> processYamlEndpointDeclaration(item, metrics));
            return;
        }
        if (!(node instanceof Map<?, ?> map)) {
            return;
        }

        String type = stringValue(map.get("type"));
        if (type != null) {
            addEndpointDeclaration(type, stringValue(map.get("subtype")), firstNonBlank(
                    stringValue(map.get("name")), stringValue(map.get("id"))), metrics);
            return;
        }

        for (Map.Entry<?, ?> entry : map.entrySet()) {
            String key = String.valueOf(entry.getKey());
            if (key.equals("endpoint")) {
                processYamlEndpointDeclaration(entry.getValue(), metrics);
                continue;
            }
            if (!KNOWN_ENDPOINT_GROUPS.contains(key.toLowerCase(Locale.ROOT))) {
                continue;
            }
            String group = key;
            Object value = entry.getValue();
            if (value instanceof List<?> list) {
                for (Object item : list) {
                    if (item instanceof Map<?, ?> itemMap) {
                        addEndpointDeclaration(group, findSubtype(itemMap), nestedName(itemMap), metrics);
                    } else {
                        addEndpointDeclaration(group, null, null, metrics);
                    }
                }
            } else if (value instanceof Map<?, ?> valueMap) {
                String subtype = findSubtype(valueMap);
                addEndpointDeclaration(group, subtype, nestedName(valueMap), metrics);
            } else {
                addEndpointDeclaration(group, null, null, metrics);
            }
        }
    }

    private String findSubtype(Map<?, ?> map) {
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            String key = String.valueOf(entry.getKey());
            if (ENDPOINT_SUBTYPES.contains(key)) {
                return key;
            }
        }
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (entry.getValue() instanceof Map<?, ?> nested) {
                String subtype = findSubtype(nested);
                if (subtype != null) {
                    return subtype;
                }
            }
        }
        return null;
    }

    private String nestedName(Map<?, ?> map) {
        for (String key : List.of("name", "id", "endpointName")) {
            String value = stringValue(map.get(key));
            if (value != null) {
                return value;
            }
        }
        for (Object value : map.values()) {
            if (value instanceof Map<?, ?> nested) {
                String name = nestedName(nested);
                if (name != null) {
                    return name;
                }
            }
        }
        return null;
    }

    private void addEndpointDeclaration(String type, String subtype, String name, FileMetrics metrics) {
        if (type == null || type.isBlank()) {
            return;
        }
        String groupType = type.contains(":") ? type.substring(0, type.indexOf(':')) : type;
        if (groupType.contains("://")) {
            processEndpointReference(type, "receive", metrics);
            return;
        }
        String normalizedSubtype = subtype;
        if (normalizedSubtype == null && type.contains("-")) {
            String[] parts = type.split("-", 2);
            groupType = parts[0];
            normalizedSubtype = parts[1];
        }
        String display = endpointDisplayName(groupType, normalizedSubtype);
        String protocol = endpointProtocol(groupType);
        String key = name != null
                ? "decl:" + groupType + ":" + normalizedSubtype + ":" + name
                : "decl:" + groupType + ":" + normalizedSubtype + ":seq" + metrics.declarationSequence++;
        metrics.endpoints.putIfAbsent(key, new EndpointUse(display, protocol));
        if (name != null) {
            metrics.namedEndpoints.put(name, key);
        }
    }

    private void processEndpointDeclarationUri(String uri, String name, FileMetrics metrics) {
        String scheme = scheme(uri);
        if (scheme == null) {
            return;
        }
        String display = endpointDisplayForScheme(scheme, "client");
        String protocol = endpointProtocol(scheme);
        metrics.endpoints.putIfAbsent("uri:" + uri, new EndpointUse(display, protocol));
        if (name != null) {
            metrics.namedEndpoints.put(name, "uri:" + uri);
        }
    }

    private void processEndpointReference(String rawValue, String actionCanonical, FileMetrics metrics) {
        String value = rawValue.trim();
        if (value.isEmpty()) {
            return;
        }
        String scheme = scheme(value);
        if (scheme != null && KNOWN_ENDPOINT_GROUPS.contains(scheme)) {
            String display;
            String lowerAction = actionCanonical.toLowerCase(Locale.ROOT);
            boolean serverAction = lowerAction.endsWith("receiverequest");
            String subtype = serverAction ? "server" : "client";
            if (scheme.equals("kafka") || scheme.equals("jms") || scheme.equals("activemq")
                    || scheme.equals("camel") || scheme.equals("direct") || scheme.equals("channel")
                    || scheme.equals("vertx")) {
                display = endpointDisplayName(scheme, null);
            } else {
                display = endpointDisplayForScheme(scheme, subtype);
            }
            String protocol = endpointProtocol(scheme);
            metrics.endpoints.putIfAbsent("uri:" + value, new EndpointUse(display, protocol));
            return;
        }

        String existing = metrics.namedEndpoints.get(value);
        if (existing != null) {
            return;
        }
        metrics.endpoints.putIfAbsent("custom:" + value, new EndpointUse("Custom endpoints", "Other"));
    }

    private String scheme(String value) {
        int colon = value.indexOf(':');
        if (colon <= 0) {
            return null;
        }
        String scheme = value.substring(0, colon).toLowerCase(Locale.ROOT);
        if (scheme.contains("/") || scheme.contains("$") || scheme.contains("{")) {
            return null;
        }
        return scheme;
    }

    private String endpointDisplayForScheme(String scheme, String subtype) {
        String lower = scheme.toLowerCase(Locale.ROOT);
        if (lower.equals("http") || lower.equals("https")) {
            return "HTTP " + subtype + "s";
        }
        if (lower.equals("ws") || lower.equals("wss") || lower.equals("websocket")) {
            return "WebSocket " + subtype + "s";
        }
        if (lower.equals("soap")) {
            return "SOAP " + subtype + "s";
        }
        if (lower.equals("activemq")) {
            return "JMS endpoints";
        }
        if (lower.equals("ws") || lower.equals("wss")) {
            return "WebSocket clients";
        }
        if (lower.equals("http")) {
            return "HTTP clients";
        }
        if (lower.equals("kafka") || lower.equals("jms") || lower.equals("camel") || lower.equals("direct")
                || lower.equals("channel") || lower.equals("vertx") || lower.equals("ftp") || lower.equals("sftp")
                || lower.equals("scp") || lower.equals("grpc") || lower.equals("mail") || lower.equals("ssh")
                || lower.equals("graphql") || lower.equals("jmx") || lower.equals("rmi") || lower.equals("docker")
                || lower.equals("file")) {
            if (ENDPOINT_SUBTYPES.contains(subtype)) {
                return endpointDisplayName(lower, subtype);
            }
        }
        return displayGroupName(lower) + " " + subtype + "s";
    }

    private String endpointDisplayName(String group, String subtype) {
        String lowerGroup = group.toLowerCase(Locale.ROOT);
        if (lowerGroup.equals("activemq")) {
            lowerGroup = "jms";
        }
        if (subtype != null) {
            String lowerSubtype = subtype.toLowerCase(Locale.ROOT);
            if (lowerSubtype.equals("client")) {
                return displayGroupName(lowerGroup) + " clients";
            }
            if (lowerSubtype.equals("server")) {
                return displayGroupName(lowerGroup) + " servers";
            }
        }
        return displayGroupName(lowerGroup) + " endpoints";
    }

    private String displayGroupName(String group) {
        return switch (group.toLowerCase(Locale.ROOT)) {
            case "http" -> "HTTP";
            case "soap" -> "SOAP";
            case "jms", "activemq" -> "JMS";
            case "kafka" -> "Kafka";
            case "ftp" -> "FTP";
            case "sftp" -> "SFTP";
            case "scp" -> "SCP";
            case "ssh" -> "SSH";
            case "websocket", "ws", "wss" -> "WebSocket";
            case "grpc" -> "gRPC";
            case "graphql" -> "GraphQL";
            case "jmx" -> "JMX";
            case "rmi" -> "RMI";
            case "mail", "smtp" -> "Mail";
            case "docker" -> "Docker";
            case "direct" -> "Direct";
            case "camel" -> "Camel";
            case "channel" -> "Channel";
            case "vertx" -> "Vert.x";
            case "kubernetes" -> "Kubernetes";
            case "k8s" -> "K8s";
            case "playwright" -> "Playwright";
            case "selenium" -> "Selenium";
            case "file" -> "File";
            default -> Character.toUpperCase(group.charAt(0)) + group.substring(1);
        };
    }

    private String endpointProtocol(String group) {
        return switch (group.toLowerCase(Locale.ROOT)) {
            case "http", "https" -> "HTTP/HTTPS";
            case "soap" -> "SOAP/WS";
            case "kafka" -> "Kafka";
            case "jms", "activemq" -> "JMS (ActiveMQ)";
            case "websocket", "ws", "wss" -> "WebSocket";
            case "grpc" -> "gRPC";
            case "ftp" -> "FTP";
            case "sftp" -> "SFTP";
            case "scp" -> "SCP";
            case "ssh" -> "SSH";
            case "graphql" -> "GraphQL";
            case "jmx" -> "JMX";
            case "rmi" -> "RMI";
            case "mail", "smtp" -> "Mail";
            case "docker" -> "Docker";
            case "direct" -> "Direct";
            case "camel" -> "Camel";
            case "channel" -> "Channel";
            case "vertx" -> "Vert.x";
            case "kubernetes" -> "Kubernetes";
            case "k8s" -> "K8s";
            case "playwright" -> "Playwright";
            case "selenium" -> "Selenium";
            case "file" -> "File";
            default -> displayGroupName(group);
        };
    }

    private FileMetrics scanXml(Path file, String content) {
        Document document;
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            setFeature(factory, "http://apache.org/xml/features/disallow-doctype-decl", true);
            setFeature(factory, "http://xml.org/sax/features/external-general-entities", false);
            setFeature(factory, "http://xml.org/sax/features/external-parameter-entities", false);
            setFeature(factory, "http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            DocumentBuilder builder = factory.newDocumentBuilder();
            builder.setEntityResolver((publicId, systemId) -> new InputSource(new StringReader("")));
            builder.setErrorHandler(new org.xml.sax.ErrorHandler() {
                @Override
                public void warning(org.xml.sax.SAXParseException exception) throws org.xml.sax.SAXException {
                    throw exception;
                }

                @Override
                public void error(org.xml.sax.SAXParseException exception) throws org.xml.sax.SAXException {
                    throw exception;
                }

                @Override
                public void fatalError(org.xml.sax.SAXParseException exception) throws org.xml.sax.SAXException {
                    throw exception;
                }
            });
            document = builder.parse(new InputSource(new StringReader(content)));
        } catch (Exception e) {
            return warningMetrics(file, "Unparseable XML test file", e);
        }

        Element rootElement = document.getDocumentElement();
        if (rootElement == null || !isCitrusXml(rootElement)) {
            return null;
        }

        FileMetrics metrics = new FileMetrics("XML");
        List<Element> allElements = allElements(document);
        for (Element element : allElements) {
            String tag = tagName(element);
            if (tag.equals("endpoints")) {
                for (Element child : childElements(element)) {
                    processXmlEndpointDeclaration(child, metrics);
                }
            }
        }
        for (Element element : allElements) {
            String tag = tagName(element);
            if (tag.equals("actions") || tag.equals("before-all") || tag.equals("after-all")
                    || tag.equals("before-each") || tag.equals("after-each") || tag.equals("before")
                    || tag.equals("after") || tag.equals("finally")) {
                for (Element child : childElements(element)) {
                    processXmlAction(child, "", metrics);
                }
            }
        }
        return metrics.finish();
    }

    private void setFeature(DocumentBuilderFactory factory, String feature, boolean value) {
        try {
            factory.setFeature(feature, value);
        } catch (Exception ignored) {
            // feature not supported by parser implementation
        }
    }

    private boolean isCitrusXml(Element root) {
        String tag = tagName(root);
        if (!tag.equals("test") && !tag.equals("test-suite")) {
            return false;
        }
        String namespace = root.getNamespaceURI();
        return (namespace != null && namespace.contains("citrusframework"))
                || !childElements(root, "actions").isEmpty()
                || !childElements(root, "tests").isEmpty()
                || !childElements(root, "before-all").isEmpty()
                || !childElements(root, "endpoints").isEmpty();
    }

    private void processXmlEndpointDeclaration(Element element, FileMetrics metrics) {
        String tag = tagName(element);
        if (tag.equals("endpoint")) {
            String type = attribute(element, "type");
            String uri = attribute(element, "uri");
            String name = firstNonBlank(attribute(element, "name"), attribute(element, "id"));
            if (type != null) {
                String subtype = attribute(element, "subtype");
                addEndpointDeclaration(type, subtype, name, metrics);
            } else if (uri != null) {
                processEndpointDeclarationUri(uri, name, metrics);
            }
            return;
        }

        String group = tag;
        if (!KNOWN_ENDPOINT_GROUPS.contains(group.toLowerCase(Locale.ROOT))) {
            return;
        }
        String subtype = attribute(element, "type");
        if (subtype != null && subtype.contains("-")) {
            subtype = subtype.substring(subtype.indexOf('-') + 1);
        }
        if (subtype == null) {
            for (Element child : childElements(element)) {
                String childTag = tagName(child);
                if (ENDPOINT_SUBTYPES.contains(childTag)) {
                    subtype = childTag;
                    break;
                }
            }
        }
        String name = firstNonBlank(attribute(element, "name"), attribute(element, "id"));
        if (name == null) {
            for (Element child : childElements(element)) {
                if (ENDPOINT_SUBTYPES.contains(tagName(child))) {
                    name = firstNonBlank(attribute(child, "name"), attribute(child, "id"));
                    if (name != null) {
                        break;
                    }
                }
            }
        }
        addEndpointDeclaration(group, subtype, name, metrics);
    }

    private void processXmlAction(Element element, String parentPath, FileMetrics metrics) {
        String tag = tagName(element);
        String path = parentPath.isEmpty() ? tag : parentPath + ":" + tag;
        String canonical = actionCatalog.lookup(path);
        if (canonical != null && actionCatalog.isGroup(canonical)) {
            processXmlGroupEndpoint(canonical, element, metrics);
            boolean descended = false;
            for (Element child : childElements(element)) {
                String candidate = path + ":" + tagName(child);
                if (actionCatalog.lookup(candidate) != null) {
                    processXmlAction(child, path, metrics);
                    descended = true;
                }
            }
            if (descended) {
                return;
            }
        }

        String display = canonical != null ? actionCatalog.display(canonical) : kebab(path);
        recordAction(canonical != null ? canonical : path, display, metrics, element, element);

        String actionName = canonical != null ? canonical : path;
        String lower = actionName.toLowerCase(Locale.ROOT);
        if (isSendOrReceiveAction(actionName)) {
            String endpoint = firstNonBlank(attribute(element, "endpoint"), attribute(element, "uri"));
            if (endpoint == null) {
                Element endpointElement = firstDescendant(element, "endpoint");
                if (endpointElement != null) {
                    endpoint = firstNonBlank(attribute(endpointElement, "uri"), attribute(endpointElement, "ref"));
                }
            }
            if (endpoint != null) {
                processEndpointReference(endpoint, actionName, metrics);
            }
        }
        if (lower.contains(":")) {
            String group = actionName.substring(0, actionName.indexOf(':'));
            if (KNOWN_ENDPOINT_GROUPS.contains(group.toLowerCase(Locale.ROOT))) {
                processXmlGroupEndpoint(group, element, metrics);
            }
        }
        if (lower.equals("createendpoint")) {
            String type = attribute(element, "type");
            String name = firstNonBlank(attribute(element, "name"), attribute(element, "endpoint-name"),
                    attribute(element, "endpointName"));
            if (type == null) {
                for (Element child : childElements(element)) {
                    String childTag = tagName(child);
                    if (!childTag.equals("properties")) {
                        type = childTag;
                        if (name == null) {
                            name = firstNonBlank(attribute(child, "name"), attribute(child, "id"));
                        }
                        break;
                    }
                }
            }
            String uri = attribute(element, "uri");
            if (type != null) {
                addEndpointDeclaration(type, null, name, metrics);
            } else if (uri != null) {
                processEndpointDeclarationUri(uri, name, metrics);
            }
        }
        for (Element message : ownedMessages(element)) {
            processXmlMessage(message, metrics);
        }
    }

    private void processXmlGroupEndpoint(String group, Element element, FileMetrics metrics) {
        String groupName = group.contains(":") ? group.substring(0, group.indexOf(':')) : group;
        if (!KNOWN_ENDPOINT_GROUPS.contains(groupName.toLowerCase(Locale.ROOT))) {
            return;
        }
        for (String subtype : List.of("client", "server")) {
            String endpoint = attribute(element, subtype);
            if (endpoint != null) {
                processGroupEndpointReference(groupName, subtype, endpoint, metrics);
            }
        }
    }

    private List<Element> ownedMessages(Element element) {
        List<Element> messages = new ArrayList<>();
        for (Element child : childElements(element)) {
            String tag = tagName(child);
            if (tag.equals("actions")) {
                continue;
            }
            if (tag.equals("message")) {
                messages.add(child);
            } else {
                messages.addAll(ownedMessages(child));
            }
        }
        return messages;
    }

    private void processXmlMessage(Element message, FileMetrics metrics) {
        String type = normalizeType(attribute(message, "type"));
        boolean typeRecorded = false;
        if (type != null) {
            metrics.validations.merge(validationLabelForType(type), 1, Integer::sum);
            typeRecorded = true;
        }
        String validator = attribute(message, "validator");
        if (validator != null) {
            recordValidatorValue(validator, metrics);
        }
        for (Element child : childElements(message)) {
            String tag = tagName(child);
            if (tag.equals("validator")) {
                recordValidatorValue(firstNonBlank(attribute(child, "name"), child.getTextContent()), metrics);
            } else if (tag.equals("validators")) {
                for (Element validatorChild : childElements(child)) {
                    recordValidatorValue(firstNonBlank(attribute(validatorChild, "name"),
                            attribute(validatorChild, "type"), validatorChild.getTextContent()), metrics);
                }
            }
        }

        for (Element validate : descendants(message, "validate")) {
            String path = attribute(validate, "path");
            if (path != null && !typeRecorded) {
                metrics.validations.merge(path.startsWith("$") ? "JSON validation" : "XML validation", 1, Integer::sum);
            }
            for (Element child : childElements(validate)) {
                String tag = tagName(child);
                switch (tag) {
                    case "json-path", "jsonpath" ->
                            metrics.validations.merge("JSON Path validation", 1, Integer::sum);
                    case "xpath" -> metrics.validations.merge("XPath validation", 1, Integer::sum);
                    case "script" -> metrics.validations.merge("Script validation", 1, Integer::sum);
                    case "header" -> metrics.validations.merge("Header validation", 1, Integer::sum);
                    default -> {
                        if (tag.startsWith("json") && tag.contains("path")) {
                            metrics.validations.merge("JSON Path validation", 1, Integer::sum);
                        }
                    }
                }
            }
            if (attribute(validate, "jsonPath") != null || attribute(validate, "json-path") != null) {
                metrics.validations.merge("JSON Path validation", 1, Integer::sum);
            }
            if (attribute(validate, "xpath") != null) {
                metrics.validations.merge("XPath validation", 1, Integer::sum);
            }
        }
    }

    private FileMetrics scanJava(Path file, String content) {
        if (!isCitrusJava(content)) {
            return null;
        }
        return scanCode(file, content, "Java");
    }

    private FileMetrics scanGroovy(Path file, String content) {
        if (!isCitrusGroovy(file.getFileName().toString(), content)) {
            return null;
        }
        return scanCode(file, content, "Groovy");
    }

    private boolean isCitrusJava(String content) {
        return content.contains("@CitrusTest")
                || content.contains("@CitrusResource")
                || content.contains("TestActionSupport")
                || content.contains("CitrusSupport");
    }

    private boolean isCitrusGroovy(String fileName, String content) {
        String lowerName = fileName.toLowerCase(Locale.ROOT);
        return lowerName.contains("citrus")
                || content.contains("actions {")
                || content.contains("actions{")
                || content.contains("import org.citrusframework")
                || content.contains("$(send(")
                || content.contains("$(receive(")
                || content.contains("$(echo(")
                || content.contains("$(print(");
    }

    private FileMetrics scanCode(Path file, String content, String dsl) {
        String withoutComments = stripComments(content);
        String actionCode = maskStrings(withoutComments);
        FileMetrics metrics = new FileMetrics(dsl);

        List<int[]> testcontainersRanges = new ArrayList<>();
        Matcher rangeMatcher = TESTCONTAINERS_BUILDER.matcher(withoutComments);
        while (rangeMatcher.find()) {
            testcontainersRanges.add(new int[] { rangeMatcher.start(),
                    Math.min(withoutComments.length(), findStatementEnd(withoutComments, rangeMatcher.start())) });
        }

        Matcher methodMatcher = JAVA_GROOVY_METHOD.matcher(actionCode);
        while (methodMatcher.find()) {
            String method = methodMatcher.group(1);
            if (!isActionCall(actionCode, methodMatcher.start(1), method)) {
                continue;
            }
            if ((method.equals("start") || method.equals("stop"))
                    && isInside(methodMatcher.start(), testcontainersRanges)) {
                continue;
            }
            String canonical = actionCatalog.lookup(method);
            if (canonical != null && !actionCatalog.isGroup(canonical)) {
                String label = actionCatalog.display(canonical);
                metrics.actions.merge(label, 1, Integer::sum);
                switch (label.toLowerCase(Locale.ROOT)) {
                    case "sql" -> {
                        metrics.dbConnections++;
                        metrics.dbDetails.add("SQL");
                    }
                    case "plsql" -> {
                        metrics.dbConnections++;
                        metrics.dbDetails.add("PL/SQL");
                    }
                    default -> {
                    }
                }
            } else if (method.equals("sql") || method.equals("plsql")) {
                metrics.actions.merge(method, 1, Integer::sum);
                metrics.dbConnections++;
                metrics.dbDetails.add(method.equals("plsql") ? "PL/SQL" : "SQL");
            } else if (method.equals("createVariables")) {
                metrics.actions.merge("create-variable", 1, Integer::sum);
            }
        }

        Matcher camelCli = CAMEL_CLI_RUN.matcher(actionCode);
        while (camelCli.find()) {
            metrics.actions.merge("camel:cli:run", 1, Integer::sum);
        }
        Matcher camelInfra = CAMEL_INFRA_RUN.matcher(actionCode);
        while (camelInfra.find()) {
            metrics.actions.merge("camel:infra:run", 1, Integer::sum);
        }

        scanTestcontainersCode(withoutComments, metrics);

        Matcher builderMatcher = BUILDER_ENDPOINT.matcher(withoutComments);
        while (builderMatcher.find()) {
            String group = builderMatcher.group(1);
            String subtype = builderMatcher.group(2);
            String name = builderMatcher.group(3);
            String identity = "builder:" + group.toLowerCase(Locale.ROOT) + ":" + subtype.toLowerCase(Locale.ROOT)
                    + ":" + (name != null ? name : "seq" + metrics.declarationSequence++);
            metrics.endpoints.putIfAbsent(identity, new EndpointUse(endpointDisplayName(group, subtype), endpointProtocol(group)));
            if (name != null) {
                metrics.namedEndpoints.put(name, identity);
            }
        }

        Matcher endpointCall = ENDPOINT_URI_CALL.matcher(withoutComments);
        while (endpointCall.find()) {
            processEndpointReference(endpointCall.group(1), "", metrics);
        }

        Matcher createEndpoint = CREATE_ENDPOINT_TYPE.matcher(withoutComments);
        while (createEndpoint.find()) {
            addEndpointDeclaration(createEndpoint.group(1), null, null, metrics);
        }
        Matcher createEndpointUri = CREATE_ENDPOINT_URI.matcher(withoutComments);
        while (createEndpointUri.find()) {
            processEndpointDeclarationUri(createEndpointUri.group(1), null, metrics);
        }

        scanCodeValidations(withoutComments, metrics);
        scanCodeJdbc(withoutComments, metrics);

        if (containsMockServer(withoutComments) && metrics.mockServers == 0) {
            metrics.mockServers++;
            metrics.mockServerDetails.add("MockServer");
        }
        return metrics.finish();
    }

    private boolean isActionCall(String code, int start, String method) {
        int before = start - 1;
        while (before >= 0 && Character.isWhitespace(code.charAt(before))) {
            before--;
        }
        if (before >= 0 && code.charAt(before) == '.') {
            if (!(method.equals("send") || method.equals("receive"))) {
                return false;
            }
        }

        int lineStart = code.lastIndexOf('\n', start - 1) + 1;
        String linePrefix = code.substring(lineStart, start).stripTrailing();
        if (linePrefix.matches("(?s).*\\b(?:void|boolean|byte|short|int|long|float|double|char|String"
                + "|[A-Z][\\w$<>?,.\\[\\]]*)$")) {
            return false;
        }
        return true;
    }

    private boolean isInside(int index, List<int[]> ranges) {
        for (int[] range : ranges) {
            if (index >= range[0] && index < range[1]) {
                return true;
            }
        }
        return false;
    }

    private String maskStrings(String code) {
        StringBuilder result = new StringBuilder(code.length());
        boolean inString = false;
        char quote = 0;
        boolean escaped = false;
        for (int i = 0; i < code.length(); i++) {
            char c = code.charAt(i);
            if (inString) {
                result.append(c == '\n' ? '\n' : ' ');
                if (escaped) {
                    escaped = false;
                } else if (c == '\\') {
                    escaped = true;
                } else if (c == quote) {
                    inString = false;
                }
            } else if (c == '"' || c == '\'') {
                inString = true;
                quote = c;
                result.append(c);
            } else {
                result.append(c);
            }
        }
        return result.toString();
    }

    private void scanTestcontainersCode(String code, FileMetrics metrics) {
        Matcher containerClass = CONTAINER_CLASS.matcher(code);
        while (containerClass.find()) {
            String className = containerClass.group(1);
            metrics.testcontainers++;
            metrics.testcontainerDetails.add(containerDetailFromClass(className));
        }

        Matcher builder = TESTCONTAINERS_BUILDER.matcher(code);
        while (builder.find()) {
            int start = builder.start();
            int end = findStatementEnd(code, start);
            String block = code.substring(start, Math.min(code.length(), end));
            if (block.contains(".stop(") && !block.contains(".start(")) {
                continue;
            }
            if (block.contains(".start(")) {
                String detail = containerDetailFromBlock(block);
                metrics.testcontainers++;
                metrics.testcontainerDetails.add(detail);
            }
        }
        if (metrics.testcontainers == 0 && (code.contains("org.testcontainers") || code.contains("@Container"))) {
            Matcher image = CONTAINER_IMAGE.matcher(code);
            metrics.testcontainers++;
            if (image.find()) {
                metrics.testcontainerDetails.add(image.group(1));
            } else {
                metrics.testcontainerDetails.add("Container");
            }
        }
    }

    private int findStatementEnd(String code, int start) {
        int parens = 0;
        int index = start;
        while (index < code.length()) {
            char c = code.charAt(index);
            if (c == '(') {
                parens++;
            } else if (c == ')') {
                parens--;
            } else if (c == ';' && parens <= 0) {
                return index + 1;
            }
            index++;
        }
        return code.length();
    }

    private String containerDetailFromClass(String className) {
        String lower = className.toLowerCase(Locale.ROOT);
        if (lower.contains("postgres")) return "PostgreSQL";
        if (lower.contains("kafka")) return "Kafka";
        if (lower.contains("mongodb") || lower.contains("mongo")) return "MongoDB";
        if (lower.contains("localstack")) return "LocalStack";
        if (lower.contains("redpanda")) return "Redpanda";
        if (lower.contains("activemq")) return "ActiveMQ";
        if (lower.contains("mysql")) return "MySQL";
        if (lower.contains("mariadb")) return "MariaDB";
        if (lower.contains("oracle")) return "Oracle";
        if (lower.contains("mssql") || lower.contains("sqlserver")) return "SQL Server";
        if (lower.contains("generic")) return "Custom container";
        return className;
    }

    private String containerDetailFromBlock(String block) {
        String lower = block.toLowerCase(Locale.ROOT);
        if (lower.contains("postgres")) return "PostgreSQL";
        if (lower.contains("kafka")) return "Kafka";
        if (lower.contains("mongodb") || lower.contains("mongo")) return "MongoDB";
        if (lower.contains("localstack")) return "LocalStack";
        if (lower.contains("redpanda")) return "Redpanda";
        if (lower.contains("activemq")) return "ActiveMQ";
        if (lower.contains("mysql")) return "MySQL";
        if (lower.contains("mariadb")) return "MariaDB";
        if (lower.contains("oracle")) return "Oracle";
        if (lower.contains("mssql") || lower.contains("sqlserver")) return "SQL Server";
        if (lower.contains("compose")) return "Docker Compose";
        Matcher image = CONTAINER_IMAGE_IN_BLOCK.matcher(block);
        if (image.find()) {
            return image.group(1);
        }
        return "Custom container";
    }

    private void scanCodeValidations(String code, FileMetrics metrics) {
        String remaining = code;
        Matcher validationMatcher = VALIDATION_BUILDER.matcher(code);
        StringBuilder masked = new StringBuilder(code);
        while (validationMatcher.find()) {
            String type = validationMatcher.group(1);
            String label = validationLabelForType(normalizeType(type));
            if (label != null) {
                metrics.validations.merge(label, 1, Integer::sum);
            }
            for (int i = validationMatcher.start(); i < validationMatcher.end(); i++) {
                masked.setCharAt(i, ' ');
            }
        }
        remaining = masked.toString();

        Matcher jsonPath = JSON_PATH_CALL.matcher(remaining);
        while (jsonPath.find()) {
            metrics.validations.merge("JSON Path validation", 1, Integer::sum);
        }
        Matcher xpath = XPATH_CALL.matcher(remaining);
        while (xpath.find()) {
            metrics.validations.merge("XPath validation", 1, Integer::sum);
        }
        Matcher messageType = MESSAGE_TYPE_CALL.matcher(remaining);
        while (messageType.find()) {
            String label = validationLabelForType(normalizeType(messageType.group(1)));
            if (label != null) {
                metrics.validations.merge(label, 1, Integer::sum);
            }
        }
    }

    private void scanCodeJdbc(String code, FileMetrics metrics) {
        Matcher jdbc = JDBC_URL.matcher(code);
        while (jdbc.find()) {
            metrics.dbDetails.add(redactJdbcUrl(jdbc.group()));
            if (metrics.dbConnections == 0) {
                metrics.dbConnections++;
            }
        }
    }

    private String redactJdbcUrl(String url) {
        String sanitized = url;
        int query = sanitized.indexOf('?');
        if (query >= 0) {
            sanitized = sanitized.substring(0, query);
        }
        int parameters = sanitized.indexOf(';');
        if (parameters >= 0) {
            sanitized = sanitized.substring(0, parameters);
        }
        int scheme = sanitized.indexOf("//");
        if (scheme >= 0) {
            int hostStart = scheme + 2;
            int at = sanitized.indexOf('@', hostStart);
            int slash = sanitized.indexOf('/', hostStart);
            if (at >= 0 && (slash < 0 || at < slash)) {
                sanitized = sanitized.substring(0, hostStart) + sanitized.substring(at + 1);
            }
        }
        return sanitized;
    }

    private boolean containsMockServer(String code) {
        return code.contains("MockServer") || code.contains("MockWebServer")
                || code.contains("WireMock") || code.contains("wiremock");
    }

    private void recordAction(String canonical, String label, FileMetrics metrics, Object body, Object xmlElement) {
        metrics.actions.merge(label, 1, Integer::sum);
        String lower = canonical.toLowerCase(Locale.ROOT);
        if (lower.startsWith("testcontainers:")) {
            String image = null;
            if (xmlElement instanceof Element element) {
                image = attribute(element, "image");
                if (image == null) {
                    Element imageElement = firstDescendant(element, "image");
                    if (imageElement != null) {
                        image = imageElement.getTextContent();
                    }
                }
            }
            if (body instanceof Map<?, ?> map) {
                recordTestcontainers(testcontainersDetail(canonical, map, image), metrics);
            } else if (xmlElement instanceof Element element) {
                recordTestcontainers(testcontainersDetail(canonical, Map.of(), image), metrics);
            }
        }
        if (lower.equals("sql") || lower.equals("plsql")) {
            metrics.dbConnections++;
            metrics.dbDetails.add(lower.equals("plsql") ? "PL/SQL" : "SQL");
        }
    }

    private String testcontainersDetail(String canonical, Map<?, ?> body) {
        return testcontainersDetail(canonical, body, null);
    }

    private String testcontainersDetail(String canonical, Map<?, ?> body, String fallbackImage) {
        String lower = canonical.toLowerCase(Locale.ROOT);
        if (lower.contains("postgresql")) return "PostgreSQL";
        if (lower.contains("kafka")) return "Kafka";
        if (lower.contains("mongodb")) return "MongoDB";
        if (lower.contains("localstack")) return "LocalStack";
        if (lower.contains("redpanda")) return "Redpanda";
        if (lower.contains("floci")) return "Floci";
        if (lower.contains("compose")) return "Docker Compose";
        if (lower.contains("activemq")) return "ActiveMQ";
        String image = firstNonBlank(stringValue(body.get("image")), stringValue(body.get("imageName")),
                stringValue(body.get("containerName")), fallbackImage);
        if (image != null) {
            return image;
        }
        return "Custom container";
    }

    private void recordTestcontainers(String detail, FileMetrics metrics) {
        String lower = detail == null ? "" : detail.toLowerCase(Locale.ROOT);
        if (lower.equals("docker compose") || lower.equals("compose")) {
            metrics.testcontainers++;
            metrics.testcontainerDetails.add("Docker Compose");
            return;
        }
        if (detail == null || detail.isBlank()) {
            detail = "Custom container";
        }
        metrics.testcontainers++;
        metrics.testcontainerDetails.add(detail);
    }

    private String validationLabelForType(String type) {
        if (type == null) {
            return null;
        }
        return switch (type.toLowerCase(Locale.ROOT).replace("-", "").replace("_", "")) {
            case "json" -> "JSON validation";
            case "jsonpath" -> "JSON Path validation";
            case "xml" -> "XML validation";
            case "xhtml" -> "XHTML validation";
            case "yaml", "yml" -> "YAML validation";
            case "plaintext", "text" -> "Plaintext validation";
            case "binary" -> "Binary validation";
            case "xpath" -> "XPath validation";
            case "header" -> "Header validation";
            case "groovytext" -> "Groovy text validation";
            case "groovyjson" -> "Groovy JSON validation";
            case "groovyxml" -> "Groovy XML validation";
            default -> capitalize(type) + " validation";
        };
    }

    private String validationLabelForValidator(String validator) {
        if (validator == null || validator.isBlank()) {
            return null;
        }
        String normalized = validator.toLowerCase(Locale.ROOT).replace("-", "").replace("_", "").replace(" ", "");
        return switch (normalized) {
            case "json", "jsonmessagevalidator" -> "JSON validation";
            case "xml", "xmlmessagevalidator" -> "XML validation";
            case "plaintext", "text", "plaintextmessagevalidator" -> "Plaintext validation";
            case "jsonpath", "jsonpathmessagevalidator" -> "JSON Path validation";
            case "xpath", "xpathmessagevalidator" -> "XPath validation";
            case "yaml", "yamlmessagevalidator" -> "YAML validation";
            case "binary", "binarymessagevalidator" -> "Binary validation";
            case "xhtml" -> "XHTML validation";
            case "header" -> "Header validation";
            default -> validationLabelForType(normalizeType(validator));
        };
    }

    private String normalizeType(String raw) {
        if (raw == null) {
            return null;
        }
        String normalized = raw.trim();
        int colon = normalized.lastIndexOf(':');
        if (colon >= 0 && colon < normalized.length() - 1) {
            normalized = normalized.substring(colon + 1);
        }
        int dot = normalized.lastIndexOf('.');
        if (dot >= 0 && dot < normalized.length() - 1) {
            normalized = normalized.substring(dot + 1);
        }
        return normalized.isBlank() ? null : normalized;
    }

    private String stringValue(Object value) {
        if (value == null) {
            return null;
        }
        String string = String.valueOf(value).trim();
        return string.isEmpty() ? null : string;
    }

    private String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
    }

    private String capitalize(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        return Character.toUpperCase(value.charAt(0)) + value.substring(1);
    }

    private String kebab(String value) {
        String result = value.replaceAll("([a-z0-9])([A-Z])", "$1-$2").replace('_', '-').toLowerCase(Locale.ROOT);
        return result;
    }

    private String stripComments(String code) {
        StringBuilder result = new StringBuilder(code.length());
        boolean inString = false;
        boolean inChar = false;
        boolean escaped = false;
        char stringQuote = 0;
        for (int i = 0; i < code.length(); i++) {
            char c = code.charAt(i);
            char next = i + 1 < code.length() ? code.charAt(i + 1) : 0;
            if (inString || inChar) {
                result.append(c);
                if (escaped) {
                    escaped = false;
                } else if (c == '\\') {
                    escaped = true;
                } else if ((inString && c == stringQuote) || (inChar && c == '\'')) {
                    inString = false;
                    inChar = false;
                }
                continue;
            }
            if (c == '"' || c == '\'') {
                inString = true;
                stringQuote = c;
                result.append(c);
                continue;
            }
            if (c == '/' && next == '/') {
                while (i < code.length() && code.charAt(i) != '\n') {
                    i++;
                }
                if (i < code.length()) {
                    result.append('\n');
                }
                continue;
            }
            if (c == '/' && next == '*') {
                i += 2;
                while (i + 1 < code.length() && !(code.charAt(i) == '*' && code.charAt(i + 1) == '/')) {
                    if (code.charAt(i) == '\n') {
                        result.append('\n');
                    }
                    i++;
                }
                i++;
                continue;
            }
            result.append(c);
        }
        return result.toString();
    }

    private List<Element> allElements(Document document) {
        List<Element> elements = new ArrayList<>();
        NodeList nodes = document.getElementsByTagName("*");
        for (int i = 0; i < nodes.getLength(); i++) {
            Node node = nodes.item(i);
            if (node instanceof Element element) {
                elements.add(element);
            }
        }
        return elements;
    }

    private List<Element> childElements(Element element) {
        return childElements(element, null);
    }

    private List<Element> childElements(Element element, String name) {
        List<Element> children = new ArrayList<>();
        NodeList nodes = element.getChildNodes();
        for (int i = 0; i < nodes.getLength(); i++) {
            Node node = nodes.item(i);
            if (node instanceof Element child && (name == null || tagName(child).equals(name))) {
                children.add(child);
            }
        }
        return children;
    }

    private List<Element> descendants(Element element, String name) {
        List<Element> result = new ArrayList<>();
        NodeList nodes = element.getElementsByTagName("*");
        for (int i = 0; i < nodes.getLength(); i++) {
            Node node = nodes.item(i);
            if (node instanceof Element child && tagName(child).equals(name)) {
                result.add(child);
            }
        }
        return result;
    }

    private Element firstDescendant(Element element, String name) {
        List<Element> found = descendants(element, name);
        return found.isEmpty() ? null : found.getFirst();
    }

    private String tagName(Element element) {
        String local = element.getLocalName();
        if (local == null) {
            local = element.getNodeName();
            int colon = local.indexOf(':');
            if (colon >= 0) {
                local = local.substring(colon + 1);
            }
        }
        return local;
    }

    private String attribute(Element element, String name) {
        String value = element.getAttribute(name);
        return value == null || value.isBlank() ? null : value;
    }

    private FileMetrics warningMetrics(Path file, String reason, Exception e) {
        FileMetrics metrics = new FileMetrics("Unknown");
        metrics.warning = "Skipped %s (%s: %s)".formatted(file, reason, message(e));
        return metrics;
    }

    private String message(Exception e) {
        return e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
    }

    private Map<String, Integer> sortCounts(Map<String, Integer> counts) {
        Map<String, Integer> sorted = new LinkedHashMap<>();
        counts.entrySet().stream()
                .sorted(Comparator.<Map.Entry<String, Integer>>comparingInt(e -> e.getValue()).reversed()
                        .thenComparing(Map.Entry::getKey, String.CASE_INSENSITIVE_ORDER))
                .forEach(e -> sorted.put(e.getKey(), e.getValue()));
        return sorted;
    }

    private Map<String, Integer> orderedDslCounts(Map<String, Integer> counts) {
        Map<String, Integer> sorted = new LinkedHashMap<>();
        List<Map.Entry<String, Integer>> entries = new ArrayList<>(counts.entrySet());
        entries.sort(Comparator.<Map.Entry<String, Integer>>comparingInt(e -> e.getValue()).reversed()
                .thenComparingInt(e -> {
                    int index = DSL_ORDER.indexOf(e.getKey());
                    return index < 0 ? Integer.MAX_VALUE : index;
                }));
        entries.forEach(e -> sorted.put(e.getKey(), e.getValue()));
        return sorted;
    }

    private record ResolvedAction(String canonical, String label, Object body) {
    }

    private record EndpointUse(String name, String protocol) {
    }

    private static final class EndpointAccumulator {
        private final String name;
        private final String protocol;
        private int count;

        private EndpointAccumulator(String name, String protocol) {
            this.name = name;
            this.protocol = protocol;
        }
    }

    private static final class CountingMetrics {
        private int totalTestFiles;
        private final Map<String, Integer> dslCounts = new LinkedHashMap<>();
        private final Map<String, Integer> actions = new LinkedHashMap<>();
        private final Map<String, Integer> validations = new LinkedHashMap<>();
        private final Map<String, EndpointAccumulator> endpoints = new LinkedHashMap<>();
        private final Map<String, Integer> protocols = new LinkedHashMap<>();
        private int testcontainers;
        private final Set<String> testcontainerDetails = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        private int mockServers;
        private final Set<String> mockServerDetails = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        private int dbConnections;
        private final Set<String> dbDetails = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
    }

    private final class FileMetrics {
        private final String dsl;
        private final Map<String, Integer> actions = new LinkedHashMap<>();
        private final Map<String, Integer> validations = new LinkedHashMap<>();
        private final Map<String, EndpointUse> endpoints = new LinkedHashMap<>();
        private final Map<String, String> namedEndpoints = new LinkedHashMap<>();
        private int declarationSequence;
        private int testcontainers;
        private final Set<String> testcontainerDetails = new LinkedHashSet<>();
        private int mockServers;
        private final Set<String> mockServerDetails = new LinkedHashSet<>();
        private int dbConnections;
        private final Set<String> dbDetails = new LinkedHashSet<>();
        private String warning;

        private FileMetrics(String dsl) {
            this.dsl = dsl;
        }

        private FileMetrics finish() {
            for (EndpointUse endpoint : endpoints.values()) {
                String lower = endpoint.name().toLowerCase(Locale.ROOT);
                if (lower.endsWith(" servers")) {
                    mockServers++;
                    mockServerDetails.add(endpoint.protocol());
                }
            }
            return this;
        }
    }

    /**
     * Resolves action token paths against the Citrus component catalog.
     */
    private final class ActionCatalog {
        private final Map<String, String> canonicalByNormalized = new LinkedHashMap<>();
        private final Set<String> groups = new LinkedHashSet<>();

        private ActionCatalog() {
            CodeAnalyzer catalog = new YamlCodeAnalyzer();
            Map<String, CodeAnalyzer.ComponentDefinition> actions = catalog.getKnownTestActions();
            Map<String, CodeAnalyzer.ComponentDefinition> containers = catalog.getKnownTestContainers();
            actions.forEach((key, def) -> register(key, key, def.kind() != null && def.kind().endsWith("Group")));
            containers.forEach((key, def) -> register(key, key, false));
        }

        private void register(String lookupKey, String canonical, boolean group) {
            canonicalByNormalized.putIfAbsent(normalizePath(lookupKey), canonical);
            if (group) {
                groups.add(canonical);
            }
            if (lookupKey.equals("camel:cli") || lookupKey.startsWith("camel:cli:")) {
                String alias = lookupKey.replaceFirst("^camel:cli", "camel:jbang");
                canonicalByNormalized.putIfAbsent(normalizePath(alias), canonical);
                if (group) {
                    groups.add(canonical);
                }
            }
        }

        private String lookup(String path) {
            return canonicalByNormalized.get(normalizePath(path));
        }

        private boolean isGroup(String canonical) {
            return groups.contains(canonical);
        }

        private String display(String canonical) {
            if (canonical.contains(":")) {
                return canonical;
            }
            return switch (canonical) {
                case "createVariables" -> "create-variable";
                case "createEndpoint" -> "create-endpoint";
                case "applyTemplate" -> "apply-template";
                case "waitFor" -> "wait-for";
                case "stopTime" -> "stop-time";
                case "stopTimer" -> "stop-timer";
                case "purgeChannels" -> "purge-channels";
                case "purgeQueues" -> "purge-queues";
                case "expectTimeout" -> "expect-timeout";
                case "repeatOnError" -> "repeat-on-error";
                case "doFinally" -> "do-finally";
                default -> kebab(canonical);
            };
        }

        private String normalizePath(String path) {
            StringBuilder result = new StringBuilder();
            for (String token : path.split(":")) {
                if (!result.isEmpty()) {
                    result.append(':');
                }
                result.append(token.replace("-", "").replace("_", "").toLowerCase(Locale.ROOT));
            }
            return result.toString();
        }
    }
}
