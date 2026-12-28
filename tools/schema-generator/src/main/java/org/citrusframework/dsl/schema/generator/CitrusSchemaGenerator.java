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

package org.citrusframework.dsl.schema.generator;

import java.io.IOException;
import java.net.URLConnection;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fasterxml.classmate.AnnotationConfiguration;
import com.fasterxml.classmate.AnnotationInclusion;
import com.github.victools.jsonschema.generator.Option;
import com.github.victools.jsonschema.generator.OptionPreset;
import com.github.victools.jsonschema.generator.SchemaGenerator;
import com.github.victools.jsonschema.generator.SchemaGeneratorConfig;
import com.github.victools.jsonschema.generator.SchemaGeneratorConfigBuilder;
import com.github.victools.jsonschema.generator.SchemaVersion;
import com.github.victools.jsonschema.generator.TypeContext;
import org.citrusframework.api.agent.CitrusAgentConfiguration;
import org.citrusframework.dsl.schema.Catalog;
import org.citrusframework.dsl.schema.Test;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.spi.Resources;
import org.citrusframework.util.FileUtils;
import org.citrusframework.util.StringUtils;
import org.citrusframework.yaml.container.Template;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

/**
 * Generates the full Citrus test case DSL schema based on annotated YAML model classes.
 */
public class CitrusSchemaGenerator {

    private static final String DEFINITIONS = "definitions";
    private static final String REQUIRED = "required";
    private static final String PROPERTIES = "properties";
    private static final String ANY_OF = "anyOf";
    private static final String ONE_OF = "oneOf";
    private static final String ALL_OF = "allOf";
    private static final String ITEMS = "items";
    private static final String TYPE = "type";
    private static final String ADDITIONAL_PROPERTIES = "additionalProperties";
    private static final String NAME = "name";
    private static final String VALUE = "value";
    private static final String TESTS = "tests";
    private static final String TEST_SUITE = "test-suite";
    private static final String REF = "$ref";
    private static final String DEFINITION_REF_PREFIX = "#/definitions/";
    private static final String TEST_ACTIONS_DEFINITION = "TestActions";
    private static final String GENERIC_TEST_ACTION_DEFINITION_PREFIX = "TestActionBuilder_";

    public static void main(String[] args) {
        // Parallel Maven builds run this generator several times in one JVM, each with its own class loader.
        // Cached jar connections are shared between those class loaders, so the first one to be closed
        // would break the reads of the others with "Stream closed".
        URLConnection.setDefaultUseCaches("jar", false);

        try {
            Path outputDir = Path.of(args.length > 0 ? args[0] : "target/generated-resources/citrus-catalog");
            if (!outputDir.toFile().exists() && !outputDir.toFile().mkdirs()) {
                throw new RuntimeException("Failed to create output directory: " + outputDir);
            }

            String version = args.length > 1 ? args[1] : "5.3.0-SNAPSHOT";
            if (!StringUtils.hasText(version)) {
                throw new CitrusRuntimeException(
                        "Unable to resolve Citrus version for catalog generation. Ensure META-INF/citrus.version is on the classpath.");
            }
            String catalogIndex = FileUtils.readToString(Resources.fromClasspath("templates/catalog-index.json")).replaceAll("@version@", version);
            writeFile(outputDir, "index.json", catalogIndex);

            Path workingDir = outputDir.resolve("citrus");
            Path versionWorkingDir = workingDir.resolve(version);
            if (!workingDir.toFile().exists() && !workingDir.toFile().mkdirs()) {
                throw new RuntimeException("Failed to create output directory: " + workingDir);
            }
            if (!versionWorkingDir.toFile().exists() && !versionWorkingDir.toFile().mkdirs()) {
                throw new RuntimeException("Failed to create output directory: " + versionWorkingDir);
            }

            JsonNode agentConfiguration = generateSchema(CitrusAgentConfiguration.class, Option.INLINE_ALL_SCHEMAS);
            writeFile(versionWorkingDir, "citrus-agent-configuration.json", agentConfiguration.toString());

            String index = FileUtils.readToString(Resources.fromClasspath("templates/index.json")).replaceAll("@version@", version);
            writeFile(versionWorkingDir, "index.json", index);

            Catalog catalog = new Catalog();
            JsonNode jsonSchema = generateSchema(Test.class, catalog, new CitrusModule());
            allowMultiTestRoot(jsonSchema);
            allowNameValueMapShorthand(jsonSchema);
            writeFile(versionWorkingDir, "citrus-testcase.json", jsonSchema.toString());

            JsonNode templateSchema = generateSchema(Template.class, new Catalog(), Option.DEFINITIONS_FOR_ALL_OBJECTS);
            allowNameValueMapShorthand(templateSchema);
            writeFile(versionWorkingDir, "citrus-template.json", templateSchema.toString());

            String xsdSchema = FileUtils.readToString(Resources.fromClasspath("org/citrusframework/schema/xml/testcase/citrus-testcase.xsd"));
            writeFile(versionWorkingDir, "citrus-testcase.xsd", xsdSchema);

            String actionCatalog = JsonSupport.json().writeValueAsString(catalog.getTestActionCatalog());
            writeFile(versionWorkingDir, "citrus-catalog-aggregate-test-actions.json", actionCatalog);

            String containerCatalog = JsonSupport.json().writeValueAsString(catalog.getTestContainerCatalog());
            writeFile(versionWorkingDir, "citrus-catalog-aggregate-test-containers.json", containerCatalog);

            String endpointCatalog = JsonSupport.json().writeValueAsString(catalog.getEndpointCatalog());
            writeFile(versionWorkingDir, "citrus-catalog-aggregate-endpoints.json", endpointCatalog);

            String functionsCatalog = JsonSupport.json().writeValueAsString(catalog.getFunctionsCatalog());
            writeFile(versionWorkingDir, "citrus-catalog-aggregate-functions.json", functionsCatalog);

            String validationMatcherCatalog = JsonSupport.json().writeValueAsString(catalog.getValidationMatcherCatalog());
            writeFile(versionWorkingDir, "citrus-catalog-aggregate-validation-matcher.json", validationMatcherCatalog);

            String validatorCatalog = JsonSupport.json().writeValueAsString(catalog.getValidatorCatalog());
            writeFile(versionWorkingDir, "citrus-catalog-aggregate-validators.json", validatorCatalog);

            String infraServiceCatalog = JsonSupport.json().writeValueAsString(catalog.getInfraServiceCatalog());
            writeFile(versionWorkingDir, "citrus-catalog-aggregate-infra-services.json", infraServiceCatalog);
        } catch (IOException e) {
            throw new RuntimeException("Failed to generate Citrus DSL schema", e);
        }
    }

    public static JsonNode generateSchema(Class<?> type, Option... options) {
        return generateSchema(type, null, new CitrusModule(), options);
    }

    public static JsonNode generateSchema(Class<?> type, CitrusModule module, Option... options) {
        return generateSchema(type, null, module, options);
    }

    public static JsonNode generateSchema(Class<?> type, Catalog catalog, Option... options) {
        return generateSchema(type, catalog, new CitrusModule(), options);
    }

    public static JsonNode generateSchema(Class<?> type, Catalog catalog, CitrusModule module, Option... options) {
        SchemaGeneratorConfigBuilder configBuilder = new SchemaGeneratorConfigBuilder(SchemaVersion.DRAFT_7, OptionPreset.PLAIN_JSON)
                .with(module)
                .with(
                    Option.GETTER_METHODS,
                    Option.MAP_VALUES_AS_ADDITIONAL_PROPERTIES,
                    Option.PLAIN_DEFINITION_KEYS,
                    Option.FORBIDDEN_ADDITIONAL_PROPERTIES_BY_DEFAULT
                );

        for (Option option : options) {
            configBuilder.with(option);
        }

        SchemaGeneratorConfig config = configBuilder.build();
        AnnotationConfiguration.StdConfiguration annotationConfig = new AnnotationConfiguration.StdConfiguration(AnnotationInclusion.INCLUDE_AND_INHERIT_IF_INHERITED);
        TypeContext typeContext = new CitrusModule.TypeContextWrapper(annotationConfig, config)
                .withCatalog(catalog);
        SchemaGenerator generator = new SchemaGenerator(config, typeContext);
        JsonNode jsonSchema = generator.generateSchema(type);
        useStrictTestActions(jsonSchema);
        addDefinitionDescriptions(jsonSchema, module);
        stripRedundantArrayItemMetadata(jsonSchema);
        sortPropertiesByPosition(jsonSchema);
        return jsonSchema;
    }

    /**
     * Nested YAML actions use the runtime TestActions supplier type, which Victools represents as an open generic
     * TestActionBuilder schema. When the schema holds the aggregate TestActions definition, point those references to
     * it instead so nested actions have the same known action names and additionalProperties=false constraint as
     * top-level actions. Schemas without definitions (e.g. inlined catalog schemas) are left untouched.
     */
    private static void useStrictTestActions(JsonNode jsonSchema) {
        if (!(jsonSchema.path(DEFINITIONS) instanceof ObjectNode definitions) || !definitions.has(TEST_ACTIONS_DEFINITION)) {
            return;
        }

        List<String> genericDefinitions = new ArrayList<>();
        definitions.properties().forEach(entry -> {
            if (entry.getKey().startsWith(GENERIC_TEST_ACTION_DEFINITION_PREFIX)) {
                genericDefinitions.add(entry.getKey());
            }
        });

        Set<String> genericReferences = new HashSet<>();
        genericDefinitions.forEach(name -> genericReferences.add(DEFINITION_REF_PREFIX + name));

        replaceGenericTestActionReferences(jsonSchema, genericReferences);
        definitions.remove(genericDefinitions);

        List<String> remaining = new ArrayList<>();
        collectGenericTestActionReferences(jsonSchema, remaining);
        if (!remaining.isEmpty()) {
            throw new IllegalStateException("Unresolved generic test action references in schema: " + remaining);
        }
    }

    private static void replaceGenericTestActionReferences(JsonNode node, Set<String> genericReferences) {
        if (node instanceof ObjectNode objectNode) {
            if (genericReferences.contains(objectNode.path(REF).asString(""))) {
                objectNode.put(REF, DEFINITION_REF_PREFIX + TEST_ACTIONS_DEFINITION);
            }
            objectNode.properties().forEach(entry -> replaceGenericTestActionReferences(entry.getValue(), genericReferences));
        } else if (node.isArray()) {
            node.forEach(item -> replaceGenericTestActionReferences(item, genericReferences));
        }
    }

    private static void collectGenericTestActionReferences(JsonNode node, List<String> found) {
        if (node instanceof ObjectNode objectNode) {
            String ref = objectNode.path(REF).asString("");
            if (ref.startsWith(DEFINITION_REF_PREFIX + GENERIC_TEST_ACTION_DEFINITION_PREFIX)) {
                found.add(ref);
            }
            objectNode.properties().forEach(entry -> collectGenericTestActionReferences(entry.getValue(), found));
        } else if (node.isArray()) {
            node.forEach(item -> collectGenericTestActionReferences(item, found));
        }
    }

    private static final String TITLE = "title";
    private static final String DESCRIPTION = "description";

    /**
     * Adds descriptions from {@code @SchemaType} annotations to definition entries. This runs as
     * a post-processing step so it only affects definitions (not inlined catalog schemas), avoiding
     * unwanted allOf wrappers that a type-level description resolver would create.
     */
    private static void addDefinitionDescriptions(JsonNode jsonSchema, CitrusModule module) {
        if (!(jsonSchema.path(DEFINITIONS) instanceof ObjectNode definitions)) {
            return;
        }

        for (var entry : module.getDefinitionTypes().entrySet()) {
            String defName = entry.getKey();
            JsonNode defNode = definitions.get(defName);
            if (defNode instanceof ObjectNode defObj && !defObj.has(DESCRIPTION)) {
                for (Class<?> type : entry.getValue()) {
                    String desc = CitrusModule.resolveTypeDescription(type);
                    if (desc != null) {
                        defObj.put(DESCRIPTION, desc);
                        break;
                    }
                }
            }
        }
    }

    /**
     * Array items inherit their parent's title and description from the schema generator. When
     * the items metadata is identical to the parent array it adds noise without information —
     * strip it so the schema stays clean. The invocation position only applies to the array itself.
     */
    private static void stripRedundantArrayItemMetadata(JsonNode node) {
        if (node instanceof ObjectNode objectNode) {
            if ("array".equals(objectNode.path(TYPE).asString("")) && objectNode.has(ITEMS)) {
                JsonNode items = objectNode.get(ITEMS);
                if (items instanceof ObjectNode itemsNode) {
                    stripIfRedundant(objectNode, itemsNode, TITLE);
                    stripIfRedundant(objectNode, itemsNode, DESCRIPTION);
                    itemsNode.remove(POSITION);
                }
            }
            objectNode.properties().forEach(entry -> stripRedundantArrayItemMetadata(entry.getValue()));
        } else if (node.isArray()) {
            node.forEach(CitrusSchemaGenerator::stripRedundantArrayItemMetadata);
        }
    }

    private static final String POSITION = "x-position";

    /**
     * Orders schema properties by their annotated invocation position. Properties without a
     * position keep their generated order after positioned properties.
     */
    private static void sortPropertiesByPosition(JsonNode node) {
        if (node instanceof ObjectNode objectNode) {
            if (objectNode.path(PROPERTIES) instanceof ObjectNode properties) {
                List<Map.Entry<String, JsonNode>> entries = new ArrayList<>();
                properties.properties().forEach(entries::add);
                entries.sort(Comparator.comparingInt(entry -> entry.getValue().has(POSITION)
                        ? entry.getValue().get(POSITION).asInt()
                        : Integer.MAX_VALUE));
                ObjectNode sorted = JsonNodeFactory.instance.objectNode();
                entries.forEach(entry -> sorted.set(entry.getKey(), entry.getValue()));
                objectNode.set(PROPERTIES, sorted);
            }
            objectNode.properties().forEach(entry -> sortPropertiesByPosition(entry.getValue()));
        } else if (node.isArray()) {
            node.forEach(CitrusSchemaGenerator::sortPropertiesByPosition);
        }
    }

    private static void stripIfRedundant(ObjectNode parent, ObjectNode items, String key) {
        String parentValue = parent.path(key).asString("");
        String itemsValue = items.path(key).asString("");
        if (!parentValue.isEmpty() && parentValue.equals(itemsValue)) {
            items.remove(key);
        }
    }

    /**
     * The test file root accepts a single test (requires name) and a multi-test file (requires test-suite). The
     * multi-test form wraps its shared hooks and tests in the test-suite root object. Each form permits only its
     * own root properties, while sharing the definitions for name, description and test actions.
     */
    static void allowMultiTestRoot(JsonNode jsonSchema) {
        if (!(jsonSchema instanceof ObjectNode root) || !(root.path(REQUIRED) instanceof ArrayNode required)) {
            return;
        }

        for (int i = required.size() - 1; i >= 0; i--) {
            if (NAME.equals(required.get(i).asString(""))) {
                required.remove(i);
            }
        }

        if (required.isEmpty()) {
            root.remove(REQUIRED);
        }

        ArrayNode anyOf = root.putArray(ANY_OF);
        addRootVariant(anyOf, TEST_SUITE, NAME, "description", "author", "status", "variables", "endpoints", "configuration", "actions", "finally");
        addRootVariant(anyOf, NAME, TEST_SUITE);

        ObjectNode definitions = root.path(DEFINITIONS) instanceof ObjectNode node ? node : null;
        ObjectNode testSuite = resolveEntries(root.path(PROPERTIES).path(TEST_SUITE), definitions);
        if (testSuite == null) {
            throw new IllegalStateException("Missing test-suite schema in generated test case schema");
        }

        ((ObjectNode) testSuite.path(PROPERTIES).path(TESTS)).put("minItems", 1);
    }

    /**
     * Name/value lists (e.g. variables, message headers, environment entries) also accept the map
     * shorthand: a mapping of name to value instead of an array of {name, value} entries. Rewrites
     * every array schema whose entries hold string name and value properties into a oneOf of the
     * array form and the map form.
     */
    static void allowNameValueMapShorthand(JsonNode jsonSchema) {
        ObjectNode definitions = jsonSchema.path(DEFINITIONS) instanceof ObjectNode node ? node : null;

        List<ObjectNode> arrayNodes = new ArrayList<>();
        collectArrayNodes(jsonSchema, arrayNodes);

        Set<ObjectNode> rewritten = Collections.newSetFromMap(new IdentityHashMap<>());
        for (ObjectNode arrayNode : arrayNodes) {
            if (!rewritten.add(arrayNode)) {
                continue;
            }

            ObjectNode entries = resolveEntries(arrayNode.path(ITEMS), definitions);
            if (entries == null || !isNameValueEntries(entries, definitions)) {
                continue;
            }

            ArrayNode oneOf = arrayNode.putArray(ONE_OF);
            ObjectNode arrayBranch = oneOf.addObject();
            arrayBranch.put(TYPE, "array");
            arrayBranch.set(ITEMS, arrayNode.get(ITEMS));
            arrayNode.remove(TYPE);
            arrayNode.remove(ITEMS);

            ObjectNode mapBranch = oneOf.addObject();
            mapBranch.put(TYPE, "object");
            ObjectNode additionalProperties = mapBranch.putObject(ADDITIONAL_PROPERTIES);
            ArrayNode valueTypes = additionalProperties.putArray(ONE_OF);
            for (String valueType : List.of("string", "number", "boolean")) {
                valueTypes.addObject().put(TYPE, valueType);
            }
        }
    }

    private static void collectArrayNodes(JsonNode node, List<ObjectNode> arrayNodes) {
        if (node instanceof ObjectNode objectNode) {
            if ("array".equals(objectNode.path(TYPE).asString(""))) {
                arrayNodes.add(objectNode);
            }
            objectNode.properties().forEach(entry -> collectArrayNodes(entry.getValue(), arrayNodes));
        } else if (node.isArray()) {
            node.forEach(item -> collectArrayNodes(item, arrayNodes));
        }
    }

    /**
     * Resolves the entry schema of a list. Entries are either inline objects, a direct
     * definition reference or an allOf combination of a definition reference with metadata.
     */
    private static ObjectNode resolveEntries(JsonNode items, ObjectNode definitions) {
        if (!(items instanceof ObjectNode entries)) {
            return null;
        }

        if (entries.has(REF)) {
            return resolveReference(entries, definitions);
        }

        if (entries.path(ALL_OF).isArray()) {
            for (JsonNode part : entries.path(ALL_OF)) {
                if (part.has(REF)) {
                    return resolveReference((ObjectNode) part, definitions);
                }
            }
        }

        return entries;
    }

    private static ObjectNode resolveReference(ObjectNode reference, ObjectNode definitions) {
        String ref = reference.path(REF).asString("");
        if (definitions == null || !ref.startsWith(DEFINITION_REF_PREFIX)) {
            return null;
        }

        return definitions.path(ref.substring(DEFINITION_REF_PREFIX.length())) instanceof ObjectNode target ? target : null;
    }

    /**
     * The map shorthand applies to lists whose entries hold writable name and value string
     * properties, matching the loader-side CitrusYamlConstructor rewrite.
     */
    private static boolean isNameValueEntries(ObjectNode entries, ObjectNode definitions) {
        return isStringProperty(entries, NAME, definitions) && isStringProperty(entries, VALUE, definitions);
    }

    private static boolean isStringProperty(ObjectNode entries, String property, ObjectNode definitions) {
        JsonNode propertyNode = entries.path(PROPERTIES).path(property);
        if (propertyNode.isObject() && "string".equals(propertyNode.path(TYPE).asString(""))) {
            return true;
        }

        if (propertyNode.has(REF) && definitions != null) {
            ObjectNode target = resolveReference((ObjectNode) propertyNode, definitions);
            return target != null && "string".equals(target.path(TYPE).asString(""));
        }

        return false;
    }

    private static void addRootVariant(ArrayNode variants, String required, String... forbiddenProperties) {
        ObjectNode variant = variants.addObject();
        variant.putArray(REQUIRED).add(required);
        ObjectNode properties = variant.putObject(PROPERTIES);
        for (String property : forbiddenProperties) {
            properties.put(property, false);
        }
    }

    private static void writeFile(Path dir, String name, String content) throws IOException {
        Path outputFile = dir.resolve(name);
        Files.writeString(outputFile, content,
                StandardOpenOption.CREATE,
                StandardOpenOption.TRUNCATE_EXISTING);
    }
}
