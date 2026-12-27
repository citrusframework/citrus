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
                            jsonSchema,
                            List.of(),
                            invocation,
                            functionSyntax(function.getKey(), jsonSchema),
                            functionExample(function.getKey(), jsonSchema)));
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
                            jsonSchema,
                            List.of(),
                            null,
                            matcherSyntax(matcher.getKey(), jsonSchema),
                            matcherExample(matcher.getKey(), jsonSchema)));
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

    private static List<String> propertyNames(JsonNode jsonSchema) {
        List<String> names = new ArrayList<>();
        JsonNode properties = jsonSchema.path("properties");
        if (properties.isObject()) {
            properties.properties().forEach(entry -> names.add(entry.getKey()));
        }
        return names;
    }

    private static String syntaxArguments(JsonNode jsonSchema) {
        JsonNode properties = jsonSchema.path("properties");
        return propertyNames(jsonSchema).stream()
                .map(name -> "array".equals(properties.path(name).path("type").asString(""))
                        ? "value1, value2, ..." : name)
                .collect(Collectors.joining(", "));
    }

    private static String functionSyntax(String name, JsonNode jsonSchema) {
        return switch (name) {
            case "jsonPatch" -> "citrus:jsonPatch(source, operation, path, value, ...)";
            default -> "citrus:" + name + "(" + syntaxArguments(jsonSchema) + ")";
        };
    }

    private static String matcherSyntax(String name, JsonNode jsonSchema) {
        return switch (name) {
            case "assertThat" -> "@assertThat(expression)@ or @assertThat(value, expression)@";
            case "assertj" -> "@assertj(expression)@ or @assertj(value, expression)@";
            case "allOf" -> "@allOf(matcher1, matcher2, ...)@";
            case "anyOf" -> "@anyOf(matcher1, matcher2, ...)@";
            case "not" -> "@not(matcher)@";
            case "isWeekday" -> "@isWeekday(weekday)@ or @isWeekday(weekday('dateFormat'))@";
            default -> "@" + name + "(" + syntaxArguments(jsonSchema) + ")@";
        };
    }

    private static String functionExample(String name, JsonNode jsonSchema) {
        return switch (name) {
            case "changeDate" -> "citrus:changeDate('01.01.2025', '+1d', 'dd.MM.yyyy')";
            case "jsonPatch" -> "citrus:jsonPatch('{\"name\":\"old\"}', 'replace', '$.name', 'new')";
            case "jsonPath" -> "citrus:jsonPath('{\"name\":\"value\"}', '$.name')";
            case "xpath" -> "citrus:xpath('<root><item>value</item></root>', '/root/item')";
            case "average", "maximum", "minimum", "sum" -> "citrus:" + name + "('1', '2')";
            case "message" -> "citrus:message(myRequest.body())";
            case "resolveServiceUrl" -> "citrus:resolveServiceUrl('myService', '8080', 'true')";
            default -> "citrus:" + name + "(" + exampleArguments(jsonSchema) + ")";
        };
    }

    private static String matcherExample(String name, JsonNode jsonSchema) {
        return switch (name) {
            case "assertThat" -> "@assertThat(startsWith('OK'))@ or @assertThat('OK', 'startsWith(OK)')@";
            case "assertj" -> "@assertj(asInt().isBetween(1, 10))@ or @assertj('7', 'asInt().isBetween(1, 10)')@";
            case "allOf" -> "@allOf(startsWith('hello'), endsWith('world'))@";
            case "anyOf" -> "@anyOf(equalsIgnoreCase('ok'), equalsIgnoreCase('success'))@";
            case "not" -> "@not(contains('error'))@";
            case "dateRange" -> "@dateRange('01.01.2025', '31.12.2025', 'dd.MM.yyyy', false)@";
            case "hasLength" -> "@hasLength(6)@";
            case "isWeekday" -> "@isWeekday(MONDAY('dd.MM.yyyy'))@";
            case "matchesXml" -> "@matchesXml('<root/>')@";
            default -> "@" + name + "(" + exampleArguments(jsonSchema) + ")@";
        };
    }

    private static String exampleArguments(JsonNode jsonSchema) {
        JsonNode properties = jsonSchema.path("properties");
        List<String> arguments = new ArrayList<>();
        for (String name : propertyNames(jsonSchema)) {
            JsonNode property = properties.path(name);
            if ("array".equals(property.path("type").asString(""))) {
                arguments.add("'value1', 'value2'");
            } else {
                arguments.add(exampleValue(name, property));
            }
        }
        return String.join(", ", arguments);
    }

    private static String exampleValue(String name, JsonNode property) {
        return switch (name) {
            case "offset" -> "'+1d'";
            case "dateFormat" -> "'dd.MM.yyyy'";
            case "charset" -> "'UTF-8'";
            case "propertyName" -> "'property.name'";
            case "defaultValue" -> "'default'";
            case "expression" -> "'expression'";
            case "source" -> "'source'";
            case "searchString" -> "'search'";
            case "regex" -> "'regex'";
            case "replacement" -> "'replacement'";
            case "filePath" -> "'classpath:file.txt'";
            case "timeZone" -> "'UTC'";
            case "username" -> "'user'";
            case "password" -> "'secret'";
            case "realm" -> "'realm'";
            case "noncekey" -> "'nonce'";
            case "method" -> "'GET'";
            case "uri" -> "'/path'";
            case "opaque" -> "'opaque'";
            case "algorithm" -> "'md5'";
            case "serviceName" -> "'myService'";
            case "servicePort" -> "8080";
            case "namespace" -> "'default'";
            case "secure" -> "true";
            case "base64", "useCharset", "paddingOn", "excludeMin", "excludeMax" -> "false";
            case "length" -> "10";
            case "beginIndex" -> "0";
            case "endIndex" -> "1";
            case "notationMethod" -> "'MIXED'";
            case "minNumberOfLetters" -> "10";
            case "decimalPlaces" -> "2";
            case "minValue" -> "0";
            case "maxValue" -> "100";
            case "multiple" -> "1";
            case "formatPattern" -> "'#.##'";
            case "operation" -> "'add'";
            case "path" -> "'$.path'";
            default -> switch (property.path("type").asString("string")) {
                case "boolean" -> "false";
                case "integer", "number" -> "1";
                default -> "'sample'";
            };
        };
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
        @JsonInclude(JsonInclude.Include.NON_NULL) JsonNode invocation,
        String syntax,
        String example
    ){
        public CatalogEntry(String kind, String version, String name, String group,
                            String module, String title, String description,
                            JsonNode propertiesSchema, List<TestVariableEntry> testVariables) {
            this(kind, version, name, group, module, title, description, propertiesSchema, testVariables, null, null, null);
        }

        public CatalogEntry(String kind, String version, String name, String group,
                            String module, String title, String description,
                            JsonNode propertiesSchema) {
            this(kind, version, name, group, module, title, description, propertiesSchema, List.of(), null, null, null);
        }

        public CatalogEntry(String kind, String version, String name, String group,
                            String module, String title, String description,
                            JsonNode propertiesSchema, List<TestVariableEntry> testVariables,
                            JsonNode invocation) {
            this(kind, version, name, group, module, title, description, propertiesSchema, testVariables, invocation, null, null);
        }
    }
}
