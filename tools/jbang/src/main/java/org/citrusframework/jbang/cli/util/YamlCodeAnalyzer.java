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

import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.citrusframework.util.StringUtils;

public class YamlCodeAnalyzer implements CodeAnalyzer {

    private static final Pattern DEPS_MODELINE_PATTERN = Pattern.compile("^#\\s*deps:\\s*(.+)\\s*$", Pattern.MULTILINE);
    private static final Pattern MODULES_MODELINE_PATTERN = Pattern.compile("^#\\s*modules:\\s*(.+)\\s*$", Pattern.MULTILINE);

    private static final String MULTILINE_ENDPOINT_REGEX = "endpoint:\\s*[|>]-?\\+?\\s*\n";

    private static final Pattern CAMEL_ENDPOINT_PATTERN = Pattern.compile("^\\s+endpoint:\\s+\"?'?camel:([^\\s:?]+)\"?'?.*$", Pattern.MULTILINE);

    // Only match service: when it appears as a child of run: (i.e. in a camel infra run block)
    private static final Pattern CAMEL_INFRA_SERVICE_PATTERN = Pattern.compile(
            "\\brun:.*\\n(?:[ \\t]+[\\w-]+:.*\\n)*?[ \\t]+service:\\s*\"?'?([a-zA-Z][a-zA-Z0-9._-]*)\"?'?");

    private static final Pattern POSTGRESQL_CONTAINER_PATTERN = Pattern.compile("^[ \\t]+postgresql:(?=\\s|$)", Pattern.MULTILINE);

    private static final Pattern CREATE_ENDPOINT_TYPE_PATTERN = Pattern.compile("createEndpoint:[^-]*?type:\\s*\"?'?([a-zA-Z][a-zA-Z0-9]*)\"?'?", Pattern.DOTALL);
    private static final Pattern CREATE_ENDPOINT_URI_PATTERN = Pattern.compile("createEndpoint:[^-]*?uri:\\s*\"?'?([a-zA-Z][a-zA-Z0-9]*):", Pattern.DOTALL);

    // Fully qualified class names as type: value, such as the bean definitions under configuration: beans:
    private static final Pattern BEAN_TYPE_PATTERN = Pattern.compile(
            "^[ \\t]*(?:-[ \\t]+)?type:[ \\t]*[\"']?([a-zA-Z_$][\\w$]*(?:\\.[a-zA-Z_$][\\w$]*)+)[\"']?[ \\t]*(?:#.*)?$", Pattern.MULTILINE);

    private static final Pattern ENDPOINTS_SECTION_PATTERN = Pattern.compile("^endpoints:", Pattern.MULTILINE);
    private static final Pattern TOP_LEVEL_KEY_PATTERN = Pattern.compile("^[a-zA-Z]", Pattern.MULTILINE);

    @Override
    public Set<String> scanModules(String code) {
        Set<String> items = new HashSet<>();

        Matcher matcher = MODULES_MODELINE_PATTERN.matcher(code);
        while (matcher.find()) {
            String modules = matcher.group(1);
            if (modules.contains(",")) {
                for (String module : modules.split(",")) {
                    items.add(module.trim().startsWith(MODULE_PREFIX) ? module.trim() : MODULE_PREFIX + module.trim());
                }
            } else {
                items.add(modules.startsWith(MODULE_PREFIX) ? modules : MODULE_PREFIX + modules);
            }
        }

        return items;
    }

    @Override
    public Set<String> scanDependencies(String code) {
        Set<String> items = new HashSet<>();

        Matcher matcher = DEPS_MODELINE_PATTERN.matcher(code);
        while (matcher.find()) {
            String dependencies = matcher.group(1);
            if (dependencies.contains(",")) {
                for (String dependency : dependencies.split(",")) {
                    items.add(dependency.trim());
                }
            } else {
                items.add(dependencies.trim());
            }
        }

        // Special handling of Camel endpoint URIs
        items.addAll(resolveCamelEndpointDependencies(code));

        // Special handling of Camel infra services
        items.addAll(resolveCamelInfraServiceDependencies(code));

        // Special handling of bean types, a deps modeline naming the same artifact wins
        BeanTypeDependencies.addIfAbsent(items, resolveBeanTypeDependencies(code));

        // Special handling of database containers, a deps modeline naming the same driver wins
        BeanTypeDependencies.addIfAbsent(items, resolveJdbcDriverDependencies(code));

        return items;
    }

    @Override
    public Set<String> scanTestActions(String code, Set<String> modules) {
        Map<String, ComponentDefinition> components = getKnownTestActions();

        Set<String> items = new HashSet<>();
        Set<Map.Entry<String, ComponentDefinition>> testGroups = components.entrySet()
                .stream()
                .filter(entry -> "testAction".equals(entry.getValue().kind()))
                .collect(Collectors.toSet());
        for (Map.Entry<String, ComponentDefinition> entry : testGroups) {
            String[] tokens = entry.getKey().split(":");

            boolean allMatch = true;
            for (int i = 0; i < tokens.length && allMatch; i++) {
                if (i == 0) {
                    allMatch = code.contains("- %s:".formatted(tokens[i]));
                } else {
                    allMatch = code.contains("%s:".formatted(tokens[i]));

                    if (!allMatch) {
                        // check for potential token alias
                        Optional<String> tokenAlias = getTestActionAliasFor(entry.getKey(), tokens[i]);
                        if (tokenAlias.isPresent()) {
                            allMatch = code.contains("%s:".formatted(tokenAlias.get()));
                        }
                    }
                }
            }

            if (allMatch) {
                ComponentDefinition component = entry.getValue();
                items.add(entry.getKey());
                if (StringUtils.hasText(component.module())) {
                    modules.add(component.module());
                } else if (component.group() != null) {
                    ComponentDefinition parentComponent = components.get(component.group());
                    if (parentComponent != null && parentComponent.module() != null) {
                        modules.add(parentComponent.module());
                    }
                }

                if (entry.getKey().contains(":jbang:") || entry.getKey().contains(":cli:")) {
                    // add jbang connector as it often is a provided scope dependency
                    modules.add("citrus-jbang-connector");
                }
            }
        }

        return items;
    }

    @Override
    public Set<String> scanTestContainers(String code, Set<String> modules) {
        Map<String, ComponentDefinition> actions = getKnownTestActions();
        Map<String, ComponentDefinition> components = getKnownTestContainers();

        Set<String> items = new HashSet<>();
        for (Map.Entry<String, ComponentDefinition> entry : components.entrySet()) {
            ComponentDefinition component = components.get(entry.getKey());
            String name = resolveName(entry.getKey(), component.group(), actions);

            if (code.contains("- %s:".formatted(name))) {
                items.add(name);
                if (StringUtils.hasText(component.module())) {
                    modules.add(component.module());
                }
            }
        }

        return items;
    }

    @Override
    public Set<String> extractCamelEndpointComponents(String code) {
        Set<String> names = new HashSet<>();
        Matcher matcher = CAMEL_ENDPOINT_PATTERN.matcher(code.replaceAll(MULTILINE_ENDPOINT_REGEX, "endpoint: "));
        while (matcher.find()) {
            names.add(matcher.group(1));
        }
        return names;
    }

    @Override
    public Set<String> extractCamelInfraServiceNames(String code) {
        Set<String> names = new HashSet<>();
        Matcher matcher = CAMEL_INFRA_SERVICE_PATTERN.matcher(code);
        while (matcher.find()) {
            names.add(matcher.group(1));
        }
        return names;
    }

    @Override
    public Set<String> extractBeanTypes(String code) {
        Set<String> types = new HashSet<>();
        Matcher matcher = BEAN_TYPE_PATTERN.matcher(code);
        while (matcher.find()) {
            types.add(matcher.group(1));
        }
        return types;
    }

    @Override
    public boolean usesPostgreSQLContainer(String code) {
        return code.contains("testcontainers:") && POSTGRESQL_CONTAINER_PATTERN.matcher(code).find();
    }

    @Override
    public Set<String> scanEndpoints(String code, Set<String> modules) {
        Map<String, ComponentDefinition> components = getKnownEndpoints();

        Set<String> items = new HashSet<>();

        Matcher endpointsSectionMatcher = ENDPOINTS_SECTION_PATTERN.matcher(code);
        if (endpointsSectionMatcher.find()) {
            String afterEndpointsKey = code.substring(endpointsSectionMatcher.end());
            Matcher nextKeyMatcher = TOP_LEVEL_KEY_PATTERN.matcher(afterEndpointsKey);
            String endpointDefs = nextKeyMatcher.find()
                    ? afterEndpointsKey.substring(0, nextKeyMatcher.start())
                    : afterEndpointsKey;

            for (Map.Entry<String, ComponentDefinition> entry : components.entrySet()) {
                ComponentDefinition component = components.get(entry.getKey());
                String name = Optional.ofNullable(component.group()).orElse(entry.getKey());

                if (endpointDefs.contains("- %s:".formatted(name))) {
                    items.add(name);
                    if (StringUtils.hasText(component.module())) {
                        modules.add(component.module());
                    }
                }
            }
        }

        String sanitized = code.replaceAll(MULTILINE_ENDPOINT_REGEX, "endpoint: ")
                .replaceAll("endpoint:\\s+", "endpoint: ");
        for (Map.Entry<String, ComponentDefinition> entry : components.entrySet()) {
            ComponentDefinition component = components.get(entry.getKey());
            String name = Optional.ofNullable(component.group()).orElse(entry.getKey());

            if (sanitized.contains("endpoint: %s".formatted(name))
                    || sanitized.contains("endpoint: '%s".formatted(name))
                    || sanitized.contains("endpoint: \"%s".formatted(name))) {
                items.add(name);
                if (StringUtils.hasText(component.module())) {
                    modules.add(component.module());
                }
            }
        }

        scanCreateEndpointActions(code, components, items, modules);

        return items;
    }

    private void scanCreateEndpointActions(String code, Map<String, ComponentDefinition> components,
                                           Set<String> items, Set<String> modules) {
        if (!code.contains("createEndpoint:")) {
            return;
        }

        Set<String> endpointGroups = resolveEndpointGroups(components);
        for (String group : endpointGroups) {
            if (code.contains("createEndpoint:") && code.contains("%s:".formatted(group))) {
                addEndpointModule(group, components, items, modules);
            }
        }

        Matcher typeMatcher = CREATE_ENDPOINT_TYPE_PATTERN.matcher(code);
        while (typeMatcher.find()) {
            String type = typeMatcher.group(1);
            if (endpointGroups.contains(type)) {
                addEndpointModule(type, components, items, modules);
            }
        }

        Matcher uriMatcher = CREATE_ENDPOINT_URI_PATTERN.matcher(code);
        while (uriMatcher.find()) {
            String uriPrefix = uriMatcher.group(1);
            if (endpointGroups.contains(uriPrefix)) {
                addEndpointModule(uriPrefix, components, items, modules);
            }
        }
    }
}
