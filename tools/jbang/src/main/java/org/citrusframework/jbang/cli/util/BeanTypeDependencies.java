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

package org.citrusframework.jbang.cli.util;

import java.io.IOException;
import java.io.InputStream;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Collectors;

import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.util.StringUtils;

/**
 * Maps the type of a bean that a test declares to the Maven artifact that provides the class,
 * such as the client library of a JMS broker for a connection factory bean.
 * The mapping and the artifact versions come from a resource that the build fills in.
 * Each mapping may also name other artifacts that provide the same classes (another groupId or an "all" bundle),
 * so a test that already names one of them does not get the inferred artifact as a second copy.
 */
public final class BeanTypeDependencies {

    static final String RESOURCE_PATH = "/META-INF/citrus-jbang/bean-type-dependencies.properties";

    private static final String MAVEN_PREFIX = "mvn:";

    private static final Map<String, Client> CLIENTS_BY_TYPE_PREFIX = load();

    private BeanTypeDependencies() {
        // prevent instantiation of utility class
    }

    /**
     * Resolves the Maven artifact for the given bean type by its class name prefix.
     * @return the artifact coordinates (groupId:artifactId:version) or empty when the type is not known.
     */
    public static Optional<String> resolve(String beanType) {
        if (!StringUtils.hasText(beanType)) {
            return Optional.empty();
        }

        return CLIENTS_BY_TYPE_PREFIX.entrySet().stream()
                .filter(entry -> beanType.startsWith(entry.getKey()))
                .map(entry -> entry.getValue().coordinates())
                .findFirst();
    }

    /**
     * Resolves the Maven artifacts of all given bean types, skipping types that are not known.
     */
    public static Set<String> resolveAll(Collection<String> beanTypes) {
        return beanTypes.stream()
                .map(BeanTypeDependencies::resolve)
                .flatMap(Optional::stream)
                .collect(Collectors.toCollection(HashSet::new));
    }

    /**
     * Adds each of the inferred dependencies unless the given dependencies already name its artifact.
     * So a dependency that the user names, with any version, wins over an inferred one.
     */
    public static void addIfAbsent(Set<String> dependencies, Collection<String> inferred) {
        for (String dependency : inferred) {
            if (!isDeclared(dependency, dependencies)) {
                dependencies.add(dependency);
            }
        }
    }

    /**
     * Checks whether the declared dependencies already name the artifact of the given dependency, with any version.
     * For a known client, any artifact that provides the same classes counts.
     */
    public static boolean isDeclared(String dependency, Collection<String> declared) {
        Set<String> accepted = acceptedArtifacts(groupArtifact(dependency));
        return declared.stream()
                .map(BeanTypeDependencies::groupArtifact)
                .anyMatch(accepted::contains);
    }

    private static Set<String> acceptedArtifacts(String artifact) {
        return CLIENTS_BY_TYPE_PREFIX.values().stream()
                .map(Client::artifacts)
                .filter(artifacts -> artifacts.contains(artifact))
                .findFirst()
                .orElse(Set.of(artifact));
    }

    /**
     * Extracts groupId:artifactId of the given Maven coordinates, ignoring an optional "mvn:" prefix.
     */
    public static String groupArtifact(String coordinates) {
        String gav = coordinates.trim();
        if (gav.startsWith(MAVEN_PREFIX)) {
            gav = gav.substring(MAVEN_PREFIX.length());
        }

        String[] parts = gav.split(":");
        if (parts.length < 2) {
            return gav;
        }

        return parts[0] + ":" + parts[1];
    }

    /**
     * Reads entries of the form {@code <class name prefix>=<groupId:artifactId:version>[, <groupId:artifactId> ...]}.
     */
    private static Map<String, Client> load() {
        try (InputStream in = BeanTypeDependencies.class.getResourceAsStream(RESOURCE_PATH)) {
            if (in == null) {
                return Collections.emptyMap();
            }

            Properties properties = new Properties();
            properties.load(in);

            Map<String, Client> clients = new HashMap<>();
            for (String prefix : properties.stringPropertyNames()) {
                String[] values = properties.getProperty(prefix).split(",");
                String coordinates = values[0].trim();

                Set<String> artifacts = new LinkedHashSet<>();
                for (String value : values) {
                    artifacts.add(groupArtifact(value));
                }
                clients.put(prefix, new Client(coordinates, Collections.unmodifiableSet(artifacts)));
            }
            return Collections.unmodifiableMap(clients);
        } catch (IOException e) {
            throw new CitrusRuntimeException("Failed to load bean type dependencies from %s".formatted(RESOURCE_PATH), e);
        }
    }

    /**
     * Client artifact to add, and all artifacts (groupId:artifactId) that provide the same classes, including its own.
     */
    private record Client(String coordinates, Set<String> artifacts) {
    }
}
