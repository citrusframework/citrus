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
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import org.citrusframework.CitrusVersion;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.jbang.cli.CitrusJBangMain;
import org.citrusframework.jbang.cli.JsonSupport;
import org.citrusframework.spi.Resource;
import org.citrusframework.util.ClassLoaderHelper;
import org.citrusframework.util.FileUtils;
import org.citrusframework.util.StringUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;

public interface CodeAnalyzer {

    String MODULE_PREFIX = "citrus-";

    /**
     * Inspects the given source code and provides detailed information about it as a result.
     */
    default ScanResult scan(Resource sourceFile) throws IOException {
        return scan(FileUtils.getFileName(sourceFile.location()), FileUtils.readToString(sourceFile));
    }

    /**
     * Inspects the given source code and provides detailed information about it as a result.
     */
    default ScanResult scan(Path sourceFile) throws IOException {
        String code = Files.readString(sourceFile);
        return scan(sourceFile.getFileName().toString(), code);
    }

    /**
     * Inspects the given source code and provides detailed information about it as a result.
     */
    default ScanResult scan(String fileName, String code) throws IOException {
        Set<String> modules = scanModules(code);
        Set<String> dependencies = scanDependencies(code);
        Set<String> actions = scanTestActions(code, modules);
        Set<String> containers = scanTestContainers(code, modules);
        Set<String> endpoints = scanEndpoints(code, modules);
        Set<String> functions = scanFunctions(code, modules);
        Set<String> validationMatcher = scanValidationMatcher(code, modules);

        return new ScanResult(fileName,
                modules.toArray(String[]::new),
                dependencies.toArray(String[]::new),
                actions.toArray(String[]::new),
                containers.toArray(String[]::new),
                endpoints.toArray(String[]::new),
                functions.toArray(String[]::new),
                validationMatcher.toArray(String[]::new)
        );
    }

    Set<String> scanModules(String code);

    Set<String> scanDependencies(String code);

    Set<String> scanTestActions(String code, Set<String> modules);

    Set<String> scanTestContainers(String code, Set<String> modules);

    Set<String> scanEndpoints(String code, Set<String> modules);

    default Set<String> scanFunctions(String code, Set<String> modules) {
        Map<String, ComponentDefinition> components = getKnownFunctions();

        Set<String> items = new HashSet<>();
        for (Map.Entry<String, ComponentDefinition> entry : components.entrySet()) {
            ComponentDefinition component = components.get(entry.getKey());
            String name = entry.getKey();

            if (code.contains("%s:%s(".formatted(component.group(), name))) {
                items.add("%s:%s".formatted(component.group(), name));
                if (StringUtils.hasText(component.module())) {
                    modules.add(component.module());
                }
            }
        }

        return items;
    }

    default Set<String> scanValidationMatcher(String code, Set<String> modules) {
        Map<String, ComponentDefinition> components = getKnownValidationMatcher();

        Set<String> items = new HashSet<>();
        for (Map.Entry<String, ComponentDefinition> entry : components.entrySet()) {
            ComponentDefinition component = components.get(entry.getKey());
            String name = entry.getKey();

            if (component.group().equals("citrus")) {
                if (code.contains("@%s(".formatted(name)) || code.contains("@%s@".formatted(name))) {
                    items.add(name);
                    if (StringUtils.hasText(component.module())) {
                        modules.add(component.module());
                    }
                    continue;
                }
            }

            if (code.contains("@%s:%s(".formatted(component.group(), name)) || code.contains("@%s:%s@".formatted(component.group(), name))) {
                items.add(name);
                if (StringUtils.hasText(component.module())) {
                    modules.add(component.module());
                }
            }
        }

        return items;
    }

    default Map<String, ComponentDefinition> getKnownTestActions() {
        return getComponentDefinitions("test-actions");
    }

    default Map<String, ComponentDefinition> getKnownTestContainers() {
        return getComponentDefinitions("test-containers");
    }

    default Map<String, ComponentDefinition> getKnownEndpoints() {
        return getComponentDefinitions("endpoints");
    }

    default Map<String, ComponentDefinition> getKnownFunctions() {
        return getComponentDefinitions("functions");
    }

    default Map<String, ComponentDefinition> getKnownValidationMatcher() {
        return getComponentDefinitions("validation-matcher");
    }

    default Map<String, ComponentDefinition> getKnownInfraServices() {
        return getComponentDefinitions("infra-services");
    }

    default Map<String, ComponentDefinition> getComponentDefinitions(String kind) {
        try {
            Map<String, ComponentDefinition> components = new HashMap<>();
            String catalogPath = "citrus-catalog/citrus/%s/citrus-catalog-aggregate-%s.json"
                    .formatted(catalogVersion(), kind);
            JsonNode raw = JsonSupport.json().readTree(ClassLoaderHelper.getClassLoader().getResourceAsStream(catalogPath));
            raw.propertyNames().forEach(
                    name -> components.put(name, JsonSupport.json().convertValue(raw.get(name), ComponentDefinition.class)));
            return components;
        } catch (JacksonException e) {
            throw new CitrusRuntimeException("Failed to read component aggregate schema definitions of kind '%s'".formatted(kind), e);
        }
    }

    /**
     * Provides the Citrus version used to locate catalog resources.
     */
    default String citrusVersion() {
        return CitrusVersion.version();
    }

    /**
     * Resolves the catalog version, failing fast when no version is available.
     */
    default String catalogVersion() {
        String version = citrusVersion();
        if (!StringUtils.hasText(version)) {
            throw new CitrusRuntimeException(
                    "Unable to resolve Citrus version for catalog lookup. Ensure META-INF/citrus.version is on the classpath.");
        }
        return version;
    }

    /**
     * Specialized implementations add logic to extract Camel endpoint component names used in the code.
     */
    default Set<String> extractCamelEndpointComponents(String code) {
        return Collections.emptySet();
    }

    default Set<String> resolveCamelEndpointDependencies(String code) {
        Set<String> dependencies = new HashSet<>();
        String camelVersion = CitrusJBangMain.Settings.getCamelVersion();
        Set<String> components = extractCamelEndpointComponents(code);
        for (String componentName : components) {
            dependencies.add("org.apache.camel:camel-%s:%s".formatted(componentName, camelVersion));
        }
        return dependencies;
    }

    /**
     * Specialized implementations add logic to extract Camel infra service names used in the code.
     */
    default Set<String> extractCamelInfraServiceNames(String code) {
        return Collections.emptySet();
    }

    default Set<String> resolveCamelInfraServiceDependencies(String code) {
        Set<String> dependencies = new HashSet<>();
        Set<String> serviceNames = extractCamelInfraServiceNames(code);
        Map<String, ComponentDefinition> catalog = getKnownInfraServices();
        String camelVersion = CitrusJBangMain.Settings.getCamelVersion();

        for (String serviceName : serviceNames) {
            String baseName = serviceName.contains(".") ? serviceName.substring(0, serviceName.indexOf(".")) : serviceName;
            Stream.of(
                    Optional.ofNullable(catalog.get(serviceName)),
                    Optional.ofNullable(catalog.get(baseName)),
                    catalog.entrySet().stream()
                            .filter(e -> e.getKey().startsWith(baseName + "."))
                            .map(Map.Entry::getValue)
                            .findFirst()
            )
            .filter(Optional::isPresent)
            .map(Optional::get)
            .findFirst()
            .ifPresentOrElse(
                    entry -> dependencies.add("%s:%s".formatted(entry.module(), camelVersion)),
                    () -> dependencies.add("org.apache.camel:camel-test-infra-%s:%s".formatted(baseName, camelVersion))
            );
        }

        return dependencies;
    }

    /**
     * Specialized implementations add logic to extract the class names of beans that the code declares.
     */
    default Set<String> extractBeanTypes(String code) {
        return Collections.emptySet();
    }

    /**
     * Resolves the Maven artifacts that provide known bean types, such as the client of a JMS connection factory.
     */
    default Set<String> resolveBeanTypeDependencies(String code) {
        return BeanTypeDependencies.resolveAll(extractBeanTypes(code));
    }

    /**
     * Specialized implementations add logic to detect a PostgreSQL Testcontainers container in the code.
     */
    default boolean usesPostgreSQLContainer(String code) {
        return false;
    }

    /**
     * Resolves the JDBC drivers of the database containers used in the code.
     * The container needs the driver to run an init script and to provide its data source.
     */
    default Set<String> resolveJdbcDriverDependencies(String code) {
        return usesPostgreSQLContainer(code)
                ? BeanTypeDependencies.resolveAll(Set.of("org.postgresql.Driver"))
                : Collections.emptySet();
    }

    default Set<String> resolveEndpointGroups(Map<String, ComponentDefinition> components) {
        Set<String> groups = new HashSet<>();
        for (ComponentDefinition component : components.values()) {
            String group = Optional.ofNullable(component.group()).orElse(component.name());
            if (group != null) {
                groups.add(group);
            }
        }
        return groups;
    }

    default void addEndpointModule(String group, Map<String, ComponentDefinition> components,
                                   Set<String> items, Set<String> modules) {
        items.add(group);
        for (ComponentDefinition component : components.values()) {
            String componentGroup = Optional.ofNullable(component.group()).orElse(component.name());
            if (group.equals(componentGroup) && StringUtils.hasText(component.module())) {
                modules.add(component.module());
                break;
            }
        }
    }

    default String resolveName(String name, String group, Map<String, ComponentDefinition> components) {
        if (group == null) {
            return name;
        }

        if (components.containsKey(group)) {
            return resolveName(group, components.get(group).group(), components);
        }

        return group;
    }

    /**
     * Retrieve potential alias for given action key and token.
     * At the moment the only alias that exists is the Camel JBang/CLI test action.
     * @return optional alias for given token or empty.
     */
    default Optional<String> getTestActionAliasFor(String key, String token) {
        if (key.startsWith("camel:") && token.equals("cli")) {
            // jbang is an alias for cli in Camel test actions
            return Optional.of("jbang");
        }
        return Optional.empty();
    }

    /**
     * Analyze result contains detailed information about the inspected test code,
     * such as required modules and used endpoints.
     */
    record ScanResult(String name, String[] modules, String[] dependencies, String[] actions,
                      String[] containers, String[] endpoints, String[] functions, String[] validationMatcher) {
    }

    /**
     * Citrus component definition provides information about the component.
     * Components may be one of test actions, containers, endpoints, functions or validation matcher.
     * Only functions and validation matchers provide the expression syntax and example.
     */
    record ComponentDefinition(String kind, String version, String name, String group, String module,
                               String title, String description, JsonNode propertiesSchema,
                               String syntax, String example) {
    }
}
