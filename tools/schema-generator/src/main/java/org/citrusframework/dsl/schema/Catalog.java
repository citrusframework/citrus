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

package org.citrusframework.dsl.schema;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.github.victools.jsonschema.generator.Option;
import org.apache.camel.catalog.DefaultCamelCatalog;
import org.citrusframework.CitrusVersion;
import org.citrusframework.camel.actions.infra.InfraService;
import org.citrusframework.camel.actions.infra.InfraServiceUtils;
import org.citrusframework.dsl.schema.generator.CitrusModule;
import org.citrusframework.dsl.schema.generator.CitrusSchemaGenerator;
import org.citrusframework.endpoint.EndpointBuilder;
import org.citrusframework.base.functions.DefaultFunctionLibrary;
import org.citrusframework.functions.Function;
import org.citrusframework.validation.MessageValidator;
import org.citrusframework.functions.ParameterizedFunction;
import org.citrusframework.util.StringUtils;
import org.citrusframework.base.validation.matcher.DefaultValidationMatcherLibrary;
import org.citrusframework.validation.matcher.ParameterizedValidationMatcher;
import org.citrusframework.validation.matcher.ValidationMatcher;
import org.citrusframework.api.yaml.SchemaProperty;
import org.citrusframework.api.yaml.SchemaType;
import org.citrusframework.api.yaml.TestVariable;
import tools.jackson.databind.JsonNode;

import static org.citrusframework.api.yaml.SchemaProperty.Kind.ACTION;
import static org.citrusframework.api.yaml.SchemaProperty.Kind.CONTAINER;
import static org.citrusframework.api.yaml.SchemaProperty.Kind.ACTION_GROUP;
import static org.citrusframework.api.yaml.SchemaProperty.Kind.PROPERTY;

public class Catalog {

    private final Map<String, CatalogItem> collectedItems = new LinkedHashMap<>();

    public void add(CatalogItem item) {
        String name = Optional.ofNullable(item.schema.group())
                .filter(group -> !group.isBlank())
                .map(group -> "%s:%s".formatted(group, item.name))
                .orElse(item.name);
        collectedItems.put(name, item);
    }

    public Map<String, CatalogEntry> getTestActionCatalog() {
        return collectedItems.entrySet()
                .stream()
                .filter(entry -> entry.getValue().schema.kind() == ACTION || entry.getValue().schema.kind() == ACTION_GROUP)
                .sorted(Map.Entry.comparingByKey())
                .map(entry -> {
                    CatalogItem item = entry.getValue();
                    CitrusModule module = new CitrusModule();
                    if (item.schema.kind() == ACTION_GROUP) {
                        module.withIgnoreFilter(schema -> schema.kind() != PROPERTY);
                    }

                    JsonNode jsonSchema = CitrusSchemaGenerator.generateSchema(item.type, module, Option.INLINE_ALL_SCHEMAS);
                    List<TestVariableEntry> testVariables = extractTestVariables(item.type);
                    return new CatalogEntry(item.schema.kind().getCatalogKind(),
                            CitrusVersion.version(),
                            entry.getKey(),
                            item.schema.group(),
                            item.schema.module(),
                            Optional.ofNullable(item.schema.title())
                                    .filter(title -> !title.isEmpty())
                                    .orElse(StringUtils.convertFirstCharToUpperCase(item.name)),
                            item.schema.description(),
                            jsonSchema,
                            testVariables);
                })
                .collect(Collectors.toMap(
                        item -> item.name,
                        item -> item,
                        (prev, next) -> prev, LinkedHashMap::new));
    }

    public Map<String, CatalogEntry> getTestContainerCatalog() {
        return collectedItems.entrySet()
                .stream()
                .filter(entry -> entry.getValue().schema.kind() == CONTAINER)
                .sorted(Map.Entry.comparingByKey())
                .map(entry -> {
                    CatalogItem item = entry.getValue();
                    JsonNode jsonSchema = CitrusSchemaGenerator.generateSchema(item.type, Option.INLINE_ALL_SCHEMAS);
                    return new CatalogEntry(item.schema.kind().getCatalogKind(),
                            CitrusVersion.version(),
                            entry.getKey(),
                            item.schema.group(),
                            item.schema.module(),
                            Optional.ofNullable(item.schema.title())
                                    .filter(title -> !title.isEmpty())
                                    .orElse(StringUtils.convertFirstCharToUpperCase(item.name)),
                            item.schema.description(),
                            jsonSchema);
                })
                .collect(Collectors.toMap(
                        item -> item.name,
                        item -> item,
                        (prev, next) -> prev, LinkedHashMap::new));
    }

    public Map<String, CatalogEntry> getEndpointCatalog() {
        Map<String, CatalogEntry> catalog = new LinkedHashMap<>();

        Map<String, EndpointBuilder<?>> endpointGroupBuilders = EndpointBuilder.lookup()
                .entrySet()
                .stream()
                .filter(entry -> !entry.getKey().contains("."))
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));

        for (Map.Entry<String, EndpointBuilder<?>> builder : endpointGroupBuilders.entrySet()) {
            String group = builder.getKey();

            SchemaType schemaType = builder.getValue().getClass().getAnnotation(SchemaType.class);
            String module = Optional.ofNullable(schemaType).map(SchemaType::module).filter(moduleName -> !moduleName.isBlank()).orElse("citrus-base");
            String description = Optional.ofNullable(schemaType).map(SchemaType::description).filter(text -> !text.isBlank()).orElse(null);

            catalog.put(group,
                    new CatalogEntry(SchemaProperty.Kind.ENDPOINT_GROUP.getCatalogKind(),
                            CitrusVersion.version(),
                            group,
                            null,
                            module,
                            StringUtils.convertFirstCharToUpperCase(group),
                            description,
                            null,
                            null));
        }

        Map<String, EndpointBuilder<?>> endpointBuilders = EndpointBuilder.lookup()
                .entrySet()
                .stream()
                .filter(entry -> entry.getKey().contains("."))
                .filter(entry -> !entry.getKey().endsWith(".async") && !entry.getKey().endsWith(".sync"))
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));

        for (Map.Entry<String, EndpointBuilder<?>> builder : endpointBuilders.entrySet()) {
            JsonNode jsonSchema = CitrusSchemaGenerator.generateSchema(builder.getValue().getClass(), Option.INLINE_ALL_SCHEMAS);
            String[] tokens = builder.getKey().split("\\.", 2);
            String group = tokens[0];
            String name = tokens[1];

            SchemaType schemaType = builder.getValue().getClass().getAnnotation(SchemaType.class);
            String module = Optional.ofNullable(schemaType).map(SchemaType::module).filter(moduleName -> !moduleName.isBlank()).orElse("citrus-base");
            String description = Optional.ofNullable(schemaType).map(SchemaType::description).filter(text -> !text.isBlank()).orElse(null);

            List<TestVariableEntry> testVariables = extractTestVariables(builder.getValue().getClass());

            catalog.put(builder.getKey().replaceAll("\\.", "-"),
                    new CatalogEntry(SchemaProperty.Kind.ENDPOINT.getCatalogKind(),
                            CitrusVersion.version(),
                            "%s-%s".formatted(group, name),
                            group,
                            module,
                            "%s%s".formatted(StringUtils.convertFirstCharToUpperCase(group), StringUtils.convertFirstCharToUpperCase(name)),
                            description,
                            jsonSchema,
                            testVariables));
        }

        return catalog;
    }

    public Map<String, CatalogEntry> getFunctionsCatalog() {
        Map<String, CatalogEntry> catalog = new LinkedHashMap<>();

        Map<String, Function> functions = new DefaultFunctionLibrary().getMembers();
        for (Map.Entry<String, Function> function : functions.entrySet()) {
            JsonNode jsonSchema;
            JsonNode invocation = null;
            if (function.getValue() instanceof ParameterizedFunction<?> parameterizedFunction) {
                Class<?> parameters = parameterizedFunction.getParameters().getClass();
                jsonSchema = CitrusSchemaGenerator.generateSchema(parameters, Option.INLINE_ALL_SCHEMAS);
                invocation = InvocationSchema.from(parameters);
            } else {
                jsonSchema = CitrusSchemaGenerator.generateSchema(function.getValue().getClass(), Option.INLINE_ALL_SCHEMAS);
            }

            SchemaType schemaType = function.getValue().getClass().getAnnotation(SchemaType.class);
            String module = Optional.ofNullable(schemaType).map(SchemaType::module).filter(moduleName -> !moduleName.isBlank()).orElse("citrus-base");
            String description = Optional.ofNullable(schemaType).map(SchemaType::description).filter(text -> !text.isBlank()).orElse(null);

            catalog.put(function.getKey(),
                    new CatalogEntry(SchemaProperty.Kind.FUNCTION.getCatalogKind(),
                            CitrusVersion.version(),
                            function.getKey(),
                            "citrus",
                            module,
                            StringUtils.convertFirstCharToUpperCase(function.getKey()),
                            description,
                            jsonSchema, List.of(), invocation));
        }

        return catalog;
    }

    public Map<String, CatalogEntry> getValidationMatcherCatalog() {
        Map<String, CatalogEntry> catalog = new LinkedHashMap<>();

        Map<String, ValidationMatcher> matchers = new DefaultValidationMatcherLibrary().getMembers();
        for (Map.Entry<String, ValidationMatcher> matcher : matchers.entrySet()) {
            JsonNode jsonSchema;
            if (matcher.getValue() instanceof ParameterizedValidationMatcher<?> parameterizedMatcher) {
                jsonSchema = CitrusSchemaGenerator.generateSchema(parameterizedMatcher.getParameters().getClass(), Option.INLINE_ALL_SCHEMAS);
            } else {
                jsonSchema = CitrusSchemaGenerator.generateSchema(matcher.getValue().getClass(), Option.INLINE_ALL_SCHEMAS);
            }

            SchemaType schemaType = matcher.getValue().getClass().getAnnotation(SchemaType.class);
            String module = Optional.ofNullable(schemaType).map(SchemaType::module).filter(moduleName -> !moduleName.isBlank()).orElse("citrus-base");
            String description = Optional.ofNullable(schemaType).map(SchemaType::description).filter(text -> !text.isBlank()).orElse(null);

            catalog.put(matcher.getKey(),
                    new CatalogEntry(SchemaProperty.Kind.VALIDATION_MATCHER.getCatalogKind(),
                            CitrusVersion.version(),
                            matcher.getKey(),
                            "citrus",
                            module,
                            StringUtils.convertFirstCharToUpperCase(matcher.getKey()),
                            description,
                            jsonSchema));
        }

        return catalog;
    }

    public Map<String, CatalogEntry> getValidatorCatalog() {
        Map<String, CatalogEntry> catalog = new LinkedHashMap<>();

        Map<String, MessageValidator<?>> validators = MessageValidator.lookup();
        for (Map.Entry<String, MessageValidator<?>> validator : validators.entrySet()) {
            SchemaType schemaType = validator.getValue().getClass().getAnnotation(SchemaType.class);
            String name = Optional.ofNullable(schemaType).map(SchemaType::name).filter(n -> !n.isBlank()).orElse(validator.getKey());
            String module = Optional.ofNullable(schemaType).map(SchemaType::module).filter(moduleName -> !moduleName.isBlank()).orElse("citrus-base");
            String description = Optional.ofNullable(schemaType).map(SchemaType::description).filter(text -> !text.isBlank()).orElse(null);

            String title = validator.getKey();
            if (title.startsWith("default")) {
                title = title.substring("default".length());
            }

            catalog.put(name,
                    new CatalogEntry(SchemaProperty.Kind.VALIDATOR.getCatalogKind(),
                            CitrusVersion.version(),
                            name,
                            null,
                            module,
                            title,
                            description,
                            null));
        }

        return catalog;
    }

    public Map<String, CatalogEntry> getInfraServiceCatalog() {
        Map<String, CatalogEntry> catalog = new LinkedHashMap<>();
        try {
            List<InfraService> services = InfraServiceUtils.getInfraServiceMetadata(new DefaultCamelCatalog())
                    .stream()
                    .sorted(Comparator.comparing(InfraService::artifactId))
                    .toList();
            for (InfraService service : services) {
                String module = "%s:%s".formatted(service.groupId(), service.artifactId());
                for (String alias : service.alias()) {
                    if (service.aliasImplementation() != null && !service.aliasImplementation().isEmpty()) {
                        for (String impl : service.aliasImplementation()) {
                            CatalogEntry entry = new CatalogEntry(SchemaProperty.Kind.INFRA_SERVICE.getCatalogKind(),
                                    service.version(),
                                    "%s.%s".formatted(alias, impl),
                                    "camel-test-infra",
                                    module,
                                    "%s %s".formatted(StringUtils.convertFirstCharToUpperCase(alias),
                                                      StringUtils.convertFirstCharToUpperCase(impl)),
                                    service.description(),
                                    null);

                            catalog.put("%s.%s".formatted(alias, impl), entry);
                        }
                    } else {
                        CatalogEntry entry = new CatalogEntry(SchemaProperty.Kind.INFRA_SERVICE.getCatalogKind(),
                                service.version(),
                                alias,
                                "camel-test-infra",
                                module,
                                StringUtils.convertFirstCharToUpperCase(alias),
                                service.description(),
                                null);

                        catalog.put(alias, entry);
                    }
                }
            }
        } catch (IOException e) {
            System.err.println("Failed to load infra service metadata: " + e.getMessage());
        }
        return catalog;
    }

    private static List<TestVariableEntry> extractTestVariables(Class<?> type) {
        SchemaType schemaType = type.getAnnotation(SchemaType.class);
        if (schemaType == null || schemaType.testVariables().length == 0) {
            return List.of();
        }

        List<TestVariableEntry> result = new ArrayList<>();
        for (Class<? extends TestVariable> enumClass : schemaType.testVariables()) {
            TestVariable[] constants = enumClass.getEnumConstants();
            if (constants != null) {
                for (TestVariable variable : constants) {
                    result.add(new TestVariableEntry(variable.variableName(), variable.description()));
                }
            }
        }
        return result;
    }

    public record CatalogItem (
        String name,
        Class<?> type,
        SchemaProperty schema
    ){}

    public record TestVariableEntry(
        String name,
        String description
    ){}

    public record CatalogEntry (
        String kind,
        String version,
        String name,
        String group,
        String module,
        String title,
        String description,
        JsonNode propertiesSchema,
        List<TestVariableEntry> testVariables,
        @JsonInclude(JsonInclude.Include.NON_NULL) JsonNode invocation
    ){
        public CatalogEntry(String kind, String version, String name, String group,
                            String module, String title, String description,
                            JsonNode propertiesSchema, List<TestVariableEntry> testVariables) {
            this(kind, version, name, group, module, title, description, propertiesSchema, testVariables, null);
        }

        public CatalogEntry(String kind, String version, String name, String group,
                            String module, String title, String description,
                            JsonNode propertiesSchema) {
            this(kind, version, name, group, module, title, description, propertiesSchema, List.of());
        }
    }
}
