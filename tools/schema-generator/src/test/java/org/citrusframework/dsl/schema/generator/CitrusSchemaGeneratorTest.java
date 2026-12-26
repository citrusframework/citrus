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
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.networknt.schema.Error;
import com.networknt.schema.InputFormat;
import org.apache.camel.catalog.DefaultCamelCatalog;
import org.citrusframework.CitrusVersion;
import org.citrusframework.context.TestContext;
import org.citrusframework.context.TestContextFactory;
import org.citrusframework.json.schema.SimpleJsonSchema;
import org.citrusframework.spi.Resources;
import org.citrusframework.util.FileUtils;
import org.citrusframework.yaml.actions.YamlTestActionBuilder;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import static org.citrusframework.dsl.schema.generator.TestFileSupport.deleteRecursively;

public class CitrusSchemaGeneratorTest {

    private static final String KNOWN_ACTION = "{\"echo\":{\"message\":\"Hello Citrus\"}}";
    private static final String UNKNOWN_ACTION = "{\"assert-log\":{\"message\":\"Unknown\"}}";
    private static final Path CATALOG_DIR = Path.of("target/schema/citrus", CitrusVersion.version());

    /** Test cases that nest the action placeholder inside each kind of action container. */
    private static final List<String> NESTED_ACTION_CONTAINERS = List.of(
            "{\"name\":\"Parallel\",\"actions\":[{\"parallel\":{\"actions\":[%s]}}]}",
            "{\"name\":\"Sequential\",\"actions\":[{\"sequential\":{\"actions\":[%s]}}]}",
            "{\"name\":\"Assert\",\"actions\":[{\"assert\":{\"when\":[%s]}}]}",
            "{\"name\":\"Catch\",\"actions\":[{\"catch\":{\"when\":[%s]}}]}",
            "{\"name\":\"Async\",\"actions\":[{\"async\":{\"actions\":[%s]}}]}",
            "{\"name\":\"Conditional\",\"actions\":[{\"conditional\":{\"when\":\"true\",\"actions\":[%s]}}]}",
            "{\"name\":\"Iterate\",\"actions\":[{\"iterate\":{\"condition\":\"i lt 2\",\"actions\":[%s]}}]}",
            "{\"name\":\"Repeat\",\"actions\":[{\"repeat\":{\"until\":\"i gt 2\",\"actions\":[%s]}}]}",
            "{\"name\":\"RepeatOnError\",\"actions\":[{\"repeatOnError\":{\"until\":\"i gt 2\",\"actions\":[%s]}}]}",
            "{\"name\":\"Timer\",\"actions\":[{\"timer\":{\"actions\":[%s]}}]}",
            "{\"name\":\"DoFinally\",\"actions\":[{\"doFinally\":{\"actions\":[%s]}}]}",
            "{\"name\":\"Finally\",\"actions\":[{\"echo\":{\"message\":\"Hello\"}}],\"finally\":[%s]}"
    );

    private final TestContext context = TestContextFactory.newInstance().getObject();
    private SimpleJsonSchema testCaseSchema;

    @BeforeEach
    public void setup() throws IOException {
        context.setVariable("citrus.version", CitrusVersion.version());
        context.setVariable("camel.version", new DefaultCamelCatalog().getCatalogVersion());

        deleteRecursively(Path.of("target/schema"));
        CitrusSchemaGenerator.main(new String[]{"target/schema", CitrusVersion.version()});

        testCaseSchema = new SimpleJsonSchema(Resources.create(CATALOG_DIR.resolve("citrus-testcase.json").toString()));
        testCaseSchema.initialize();
    }

    @Test
    public void verifyOnlyVersionedCatalogCopies() {
        Assertions.assertFalse(Files.exists(Path.of("target/schema/citrus/index.json")),
                "Unversioned catalog index must not be generated");
        Assertions.assertFalse(Files.exists(Path.of("target/schema/citrus/citrus-testcase.json")),
                "Unversioned catalog files must not be generated");
        Assertions.assertTrue(Files.exists(CATALOG_DIR.resolve("citrus-testcase.json")));
    }

    @Test
    public void verifyCatalogIndexEntriesExist() throws IOException {
        JsonNode index = JsonSupport.json().readTree(
                FileUtils.readToString(Resources.create("target/schema/index.json")));

        for (JsonNode definition : index.path("definitions")) {
            Path target = Path.of("target/schema").resolve(definition.path("fileName").asString());
            Assertions.assertTrue(Files.exists(target),
                    "Catalog index entry does not resolve: " + target);
        }
    }

    @Test
    public void verifyIndexJson() throws IOException {
        verifyGeneratedFile("index.json");
    }

    @Test
    public void verifyAgentConfigurationJson() throws IOException {
        verifyGeneratedFile("citrus-agent-configuration.json");
    }

    @Test
    public void verifyAggregateEndpointsJson() throws IOException {
        verifyGeneratedFile("citrus-catalog-aggregate-endpoints.json");
    }

    @Test
    public void verifyEndpointDescriptions() throws IOException {
        verifyCatalogDescriptions("citrus-catalog-aggregate-endpoints.json");
    }

    @Test
    public void verifyAggregateFunctionsJson() throws IOException {
        verifyGeneratedFile("citrus-catalog-aggregate-functions.json");
    }

    @Test
    public void verifyFunctionDescriptions() throws IOException {
        verifyCatalogDescriptions("citrus-catalog-aggregate-functions.json");
    }

    @Test
    public void verifyAggregateInfraServicesJson() throws IOException {
        verifyGeneratedFile("citrus-catalog-aggregate-infra-services.json");
    }

    @Test
    public void verifyInfraServiceDescriptions() throws IOException {
        verifyCatalogDescriptions("citrus-catalog-aggregate-infra-services.json");
    }

    @Test
    public void verifyAggregateTestActionsJson() throws IOException {
        verifyGeneratedFile("citrus-catalog-aggregate-test-actions.json");
    }

    @Test
    public void verifyTestActionDescriptions() throws IOException {
        verifyCatalogDescriptions("citrus-catalog-aggregate-test-actions.json");
    }

    @Test
    public void verifyDockerRequiredProperties() throws IOException {
        JsonNode catalog = JsonSupport.json().readTree(FileUtils.readToString(
                Resources.create(CATALOG_DIR.resolve("citrus-catalog-aggregate-test-actions.json").toString())));

        assertRequiredProperties(catalog, "docker:create", "image");
        assertRequiredProperties(catalog, "docker:inspect", "container");
        assertRequiredProperties(catalog, "docker:inspectImage", "image");
        assertRequiredProperties(catalog, "docker:pullImage", "image");
        assertRequiredProperties(catalog, "docker:remove", "container");
        assertRequiredProperties(catalog, "docker:removeImage", "image");
        assertRequiredProperties(catalog, "docker:start", "container");
        assertRequiredProperties(catalog, "docker:stop", "container");
        assertRequiredProperties(catalog, "docker:wait", "container");
    }

    @Test
    public void verifyAggregateTestContainersJson() throws IOException {
        verifyGeneratedFile("citrus-catalog-aggregate-test-containers.json");
    }

    @Test
    public void verifyTestContainerDescriptions() throws IOException {
        verifyCatalogDescriptions("citrus-catalog-aggregate-test-containers.json");
    }

    @Test
    public void verifyAggregateValidatorsJson() throws IOException {
        verifyGeneratedFile("citrus-catalog-aggregate-validators.json");
    }

    @Test
    public void verifyValidatorDescriptions() throws IOException {
        verifyCatalogDescriptions("citrus-catalog-aggregate-validators.json");
    }

    @Test
    public void verifyAggregateValidationMatcherJson() throws IOException {
        verifyGeneratedFile("citrus-catalog-aggregate-validation-matcher.json");
    }

    @Test
    public void verifyValidationMatcherDescriptions() throws IOException {
        verifyCatalogDescriptions("citrus-catalog-aggregate-validation-matcher.json");
    }

    @Test
    public void verifyFunctionAndMatcherArgumentOrderAndSyntax() throws IOException {
        JsonNode functions = readCatalog("citrus-catalog-aggregate-functions.json");
        assertCatalogMetadata(functions);
        assertProperties(functions.path("changeDate"), "value", "offset", "dateFormat");
        assertCatalogEntry(functions.path("changeDate"),
                "citrus:changeDate(value, offset, dateFormat)",
                "citrus:changeDate('01.01.2025', '+1d', 'dd.MM.yyyy')");
        assertProperties(functions.path("randomString"), "length", "notationMethod", "includeNumbers", "minNumberOfLetters");
        assertProperties(functions.path("randomNumberGenerator"), "decimalPlaces", "minValue", "maxValue", "excludeMin", "excludeMax", "multiple", "formatPattern");
        assertProperties(functions.path("jsonPatch").path("propertiesSchema").path("properties").path("operations").path("items"),
                "operation", "path", "value");
        assertCatalogEntry(functions.path("jsonPatch"),
                "citrus:jsonPatch(source, operation, path, value, ...)",
                "citrus:jsonPatch('{\"name\":\"old\"}', 'replace', '$.name', 'new')");
        assertCatalogEntry(functions.path("concat"),
                "citrus:concat(value1, value2, ...)",
                "citrus:concat('value1', 'value2')");
        assertRequiredProperties(functions, "jsonPath", "expression", "source");
        assertRequiredProperties(functions, "xpath", "expression", "source");

        JsonNode matchers = readCatalog("citrus-catalog-aggregate-validation-matcher.json");
        assertCatalogMetadata(matchers);
        assertProperties(matchers.path("assertThat"), "value", "expression");
        assertCatalogEntry(matchers.path("assertThat"),
                "@assertThat(expression)@ or @assertThat(value, expression)@",
                "@assertThat(startsWith('OK'))@ or @assertThat('OK', 'startsWith(OK)')@");
        assertProperties(matchers.path("assertj"), "value", "expression");
        assertProperties(matchers.path("allOf"), "expressions");
        assertProperties(matchers.path("anyOf"), "expressions");
        assertProperties(matchers.path("not"), "expressions");
        assertProperties(matchers.path("dateRange"), "dateFrom", "dateTo", "dateFormat", "lenient");
        assertCatalogEntry(matchers.path("dateRange"),
                "@dateRange(dateFrom, dateTo, dateFormat, lenient)@",
                "@dateRange('01.01.2025', '31.12.2025', 'dd.MM.yyyy', false)@");
        assertCatalogEntry(matchers.path("isWeekday"),
                "@isWeekday(weekday)@ or @isWeekday(weekday('dateFormat'))@",
                "@isWeekday(MONDAY('dd.MM.yyyy'))@");
        assertProperties(matchers.path("matchesDatePattern"), "dateFormat", "lenient");
        assertCatalogEntry(matchers.path("matchesDatePattern"),
                "@matchesDatePattern(dateFormat, lenient)@",
                "@matchesDatePattern('dd.MM.yyyy', false)@");
        assertCatalogEntry(matchers.path("allOf"),
                "@allOf(matcher1, matcher2, ...)@",
                "@allOf(startsWith('hello'), endsWith('world'))@");
        assertCatalogEntry(matchers.path("not"),
                "@not(matcher)@",
                "@not(contains('error'))@");
    }

    private void assertCatalogMetadata(JsonNode catalog) {
        catalog.properties().forEach(entry -> {
            JsonNode value = entry.getValue();
            Assertions.assertFalse(value.path("syntax").asString("").isBlank(), entry.getKey() + " missing syntax");
            Assertions.assertFalse(value.path("example").asString("").isBlank(), entry.getKey() + " missing example");
            assertPositionedProperties(value.path("propertiesSchema"), entry.getKey());
        });
    }

    private void assertPositionedProperties(JsonNode schema, String path) {
        JsonNode properties = schema.path("properties");
        if (properties.isObject()) {
            int position = 0;
            for (Map.Entry<String, JsonNode> property : properties.properties()) {
                String propertyPath = path + "." + property.getKey();
                JsonNode propertySchema = property.getValue();
                Assertions.assertTrue(propertySchema.has("x-position"), propertyPath + " missing x-position");
                Assertions.assertEquals(position++, propertySchema.path("x-position").asInt(), propertyPath + " position");
                assertPositionedProperties(propertySchema, propertyPath);
            }
        }
        JsonNode items = schema.path("items");
        if (items.isObject()) {
            Assertions.assertFalse(items.has("x-position"), path + "[] must not have x-position");
            assertPositionedProperties(items, path + "[]");
        }
    }

    private JsonNode readCatalog(String fileName) throws IOException {
        return JsonSupport.json().readTree(FileUtils.readToString(
                Resources.create(CATALOG_DIR.resolve(fileName).toString())));
    }

    private void assertProperties(JsonNode entryOrSchema, String... expected) {
        JsonNode schema = entryOrSchema.has("propertiesSchema")
                ? entryOrSchema.path("propertiesSchema") : entryOrSchema;
        JsonNode properties = schema.path("properties");
        List<String> names = new ArrayList<>();
        properties.properties().forEach(property -> names.add(property.getKey()));
        Assertions.assertEquals(List.of(expected), names);
        for (int i = 0; i < expected.length; i++) {
            JsonNode property = properties.path(expected[i]);
            Assertions.assertTrue(property.has("x-position"), expected[i] + " missing x-position");
            Assertions.assertEquals(i, property.path("x-position").asInt());
        }
    }

    private void assertCatalogEntry(JsonNode entry, String syntax, String example) {
        Assertions.assertEquals(syntax, entry.path("syntax").asString());
        Assertions.assertEquals(example, entry.path("example").asString());
    }

    @Test
    public void verifyBeanDefinitionsInConfiguration() {
        assertValidTestCase("""
                {
                  "name": "BeanTest",
                  "author": "Christoph",
                  "status": "FINAL",
                  "description": "Sample test in YAML",
                  "configuration": {
                    "beans": [
                      {
                        "name": "myValidator",
                        "type": "org.citrusframework.validation.DefaultTextEqualsMessageValidator"
                      },
                      {
                        "name": "connectionFactory",
                        "type": "org.example.jms.ActiveMQConnectionFactory",
                        "properties": {
                          "brokerUrl": "tcp://localhost:61616",
                          "userName": "admin"
                        }
                      }
                    ]
                  },
                  "actions": [
                    {
                      "echo": {
                        "message": "Bean test"
                      }
                    }
                  ]
                }
                """);

        assertInvalidTestCase("""
                {"name":"BeanTest","configuration":{"beans":[{"name":"myValidator"}]},"actions":[{"echo":{"message":"Bean test"}}]}
                """);

        assertInvalidTestCase("""
                {"name":"BeanTest","configuration":{"beans":[{"type":"org.example.jms.ActiveMQConnectionFactory"}]},"actions":[{"echo":{"message":"Bean test"}}]}
                """);
    }

    @Test
    public void verifyMultiTestFiles() {
        assertValidTestCase("""
                {
                  "test-suite": {
                    "name": "OrderServiceIT",
                    "description": "Order service tests",
                    "beforeAll": [{"echo": {"message": "Start order service"}}],
                    "beforeEach": [{"echo": {"message": "Reset orders"}}],
                    "afterEach": [{"echo": {"message": "Clean up"}}],
                    "afterAll": [{"echo": {"message": "Stop order service"}}],
                    "tests": [
                      {
                        "name": "createOrder_ok",
                        "description": "Order is created",
                        "actions": [{"echo": {"message": "Create order"}}]
                      },
                      {
                        "name": "createOrder_missingItem",
                        "variables": [{"name": "item", "value": "none"}],
                        "configuration": {"beans": [{"name": "myValidator", "type": "org.citrusframework.validation.DefaultTextEqualsMessageValidator"}]},
                        "actions": [{"echo": {"message": "Create order without items"}}],
                        "finally": [{"echo": {"message": "Done"}}]
                      }
                    ]
                  }
                }
                """);

        assertValidTestCase("""
                {"test-suite":{"tests":[{"name":"ok","actions":[{"echo":{"message":"ok"}}]}]}}
                """);

        assertInvalidTestCase("""
                {"description":"Neither name nor tests","actions":[{"echo":{"message":"ok"}}]}
                """);

        assertInvalidTestCase("""
                {"tests":[{"name":"ok","actions":[{"echo":{"message":"ok"}}]}]}
                """);

        assertInvalidTestCase("""
                {"test-suite":{"tests":[{"actions":[{"echo":{"message":"no name"}}]}]}}
                """);

        assertInvalidTestCase("""
                {"test-suite":{"tests":[{"name":"ok","configuration":{"beans":[{"name":"myValidator"}]}}]}}
                """);

        assertInvalidTestCase("""
                {"test-suite":{"name":"UnknownHookAction","beforeEach":[%s],"tests":[{"name":"ok"}]}}
                """.formatted(UNKNOWN_ACTION));
    }

    @Test
    public void verifySingleTestPropertiesAreRejectedAtTheMultiTestRoot() {
        for (String property : List.of(
                "\"variables\":[]", "\"endpoints\":[]", "\"configuration\":{}", "\"actions\":[]",
                "\"finally\":[]", "\"author\":\"Citrus\"", "\"status\":\"FINAL\"")) {
            assertInvalidTestCase("""
                    {"test-suite":{"name":"mixed","tests":[{"name":"ok"}]},%s}
                    """.formatted(property));
        }

        assertInvalidTestCase("""
                {"name":"mixed","test-suite":{"tests":[{"name":"ok"}]}}
                """);
        assertInvalidTestCase("""
                {"test-suite":{"name":"missingTests","beforeAll":[{"echo":{"message":"setup"}}]}}
                """);
        assertInvalidTestCase("""
                {"test-suite":{}}
                """);
        assertInvalidTestCase("""
                {"test-suite":{"tests":[]}}
                """);
    }

    @Test
    public void verifyUnknownTestActionsRejected() {
        assertInvalidTestCase("""
                {"name":"UnknownActionTest","actions":[%s]}
                """.formatted(UNKNOWN_ACTION));

        for (String container : NESTED_ACTION_CONTAINERS) {
            assertInvalidTestCase(container.formatted(UNKNOWN_ACTION));
        }
    }

    @Test
    public void verifyKnownTestActionsAccepted() {
        assertValidTestCase("""
                {"name":"KnownActionTest","actions":[%s]}
                """.formatted(KNOWN_ACTION));
        assertValidTestCase("""
                {"name":"CustomActionTest","actions":[{"action":{"ref":"myCustomAction"}}]}
                """);
        assertValidTestCase("""
                {"name":"PurgeChannelsTest","actions":[{"purgeChannels":{"channel":"testChannel"}}]}
                """);
        assertValidTestCase("""
                {"name":"PlaywrightLocatorAndSnapshotTest","actions":[{"playwright":{"click":{"element":{"role":"button","name":"Apply","within":{"ref":"e2"}}}}},{"playwright":{"extract":{"value":"aria-snapshot","ariaMode":"ai","boxes":true,"depth":2,"timeout":1500,"variable":"snap"}}}]}
                """);
        assertValidTestCase("""
                {"name":"PlaywrightScreencastAndOptionsTest","actions":[{"playwright":{"screencast":{"command":"start","path":"target/run.webm","fps":24}}},{"playwright":{"screencast":{"command":"show-actions","cursor":"pointer","stylePoint":"color: red","styleHighlight":"border: 1px solid blue","styleTitle":"font-size: 18px"}}},{"playwright":{"credentials":{"command":"create","origin":"https://example.com","signCount":5}}},{"playwright":{"extract":{"value":"page-source","includeShadow":true,"variable":"pageHtml"}}},{"playwright":{"cookies":{"command":"clear","name":"sid","domain":"example.com","path":"/api"}}}]}
                """);

        assertValidTestCase("""
                {"name":"CamelSendTest","actions":[{"camel":{"send":{"endpoint":"seda:test","message":{"body":{"data":"Hello"}}}}}]}
                """);
        assertValidTestCase("""
                {"name":"CamelReceiveTest","actions":[{"camel":{"receive":{"endpoint":"seda:test","timeout":5000,"message":{"type":"PLAINTEXT","body":{"data":"Hello"},"headers":{"operation":"greeting"}}}}}]}
                """);
        assertValidTestCase("""
                {"name":"CamelKameletSendTest","actions":[{"camel":{"send":{"kamelet":{"name":"seda-forwarder","parameters":{"destinationName":"test"}},"message":{"body":{"data":"Hello"}}}}}]}
                """);

        for (String container : NESTED_ACTION_CONTAINERS) {
            assertValidTestCase(container.formatted(KNOWN_ACTION));
        }
    }

    @Test
    public void verifyNameValueListMapShorthand() {
        assertValidTestCase("""
                {"name":"MapShorthandTest","variables":{"greeting":"hello"},"actions":[{"echo":{"message":"${greeting}"}}]}
                """);
        assertValidTestCase("""
                {"name":"ListFormTest","variables":[{"name":"greeting","value":"hello"}],"actions":[{"echo":{"message":"ok"}}]}
                """);
        assertValidTestCase("""
                {"name":"CreateVariablesMapShorthandTest","actions":[{"createVariables":{"variables":{"greeting":"hello"}}}]}
                """);
        assertValidTestCase("""
                {"test-suite":{"tests":[{"name":"ok","variables":{"greeting":"hello"},"actions":[{"echo":{"message":"ok"}}]}]}}
                """);
        assertValidTestCase("""
                {"name":"ScalarMapValuesTest","variables":{"answer":42,"active":true},"actions":[{"echo":{"message":"ok"}}]}
                """);
        assertInvalidTestCase("""
                {"name":"BadMapShorthandTest","variables":{"greeting":{"value":"hello"}}}
                """);
    }

    @Test
    public void verifyNoGenericTestActionReferences() throws IOException {
        String schema = FileUtils.readToString(Resources.create(CATALOG_DIR.resolve("citrus-testcase.json").toString()));
        Assertions.assertFalse(schema.contains("TestActionBuilder_"),
                "Test case schema must not reference the open generic TestActionBuilder definition");
    }

    @Test
    public void verifyRuntimeYamlActionsInSchema() throws IOException {
        JsonNode schema = JsonSupport.json().readTree(FileUtils.readToString(
                Resources.create(CATALOG_DIR.resolve("citrus-testcase.json").toString())));
        JsonNode schemaActions = schema.path("definitions").path("TestActions").path("properties");

        List<String> missing = YamlTestActionBuilder.lookup().keySet().stream()
                .filter(name -> !schemaActions.has(name))
                .sorted()
                .toList();

        Assertions.assertTrue(missing.isEmpty(), "Runtime YAML test actions missing from citrus-testcase.json: " + missing);
    }

    private void verifyGeneratedFile(String fileName) throws IOException {
        JsonNode generated = JsonSupport.json().readTree(FileUtils.readToString(Resources.create(CATALOG_DIR.resolve(fileName).toString())));
        String controlContent = FileUtils.readToString(Resources.create("control/" + fileName))
                .replace("${citrus.version}", CitrusVersion.version())
                .replace("${camel.version}", new DefaultCamelCatalog().getCatalogVersion());
        JsonNode control = JsonSupport.json().readTree(controlContent);
        Assertions.assertEquals(control, generated, "Generated catalog " + fileName + " differs from control");
    }

    private void assertRequiredProperties(JsonNode catalog, String action, String... requiredProperties) {
        List<String> required = new ArrayList<>();
        catalog.path(action).path("propertiesSchema").path("required").forEach(node -> required.add(node.asString()));

        Assertions.assertEquals(List.of(requiredProperties), required,
                "Unexpected required properties for " + action);
    }

    private void verifyCatalogDescriptions(String fileName) throws IOException {
        JsonNode catalog = JsonSupport.json().readTree(FileUtils.readToString(
                Resources.create(CATALOG_DIR.resolve(fileName).toString())));
        List<String> missing = new ArrayList<>();

        for (Map.Entry<String, JsonNode> entry : catalog.properties()) {
            if (entry.getValue().path("description").asString().isBlank()) {
                missing.add(entry.getKey());
            }

            JsonNode propertiesSchema = entry.getValue().path("propertiesSchema");
            for (Map.Entry<String, JsonNode> property : propertiesSchema.path("properties").properties()) {
                if (!hasDescription(property.getKey(), property.getValue(), propertiesSchema)) {
                    missing.add("%s.%s".formatted(entry.getKey(), property.getKey()));
                }
            }
        }

        Assertions.assertTrue(missing.isEmpty(), "Missing descriptions in %s: %s".formatted(fileName, missing));
    }

    /**
     * Properties declared in a oneOf group (e.g. createEndpoint types or HTTP methods) may only carry their
     * description inside the oneOf branch, so look there when the top-level property has none.
     */
    private boolean hasDescription(String propertyName, JsonNode property, JsonNode propertiesSchema) {
        if (!property.path("description").asString().isBlank()) {
            return true;
        }

        for (JsonNode branch : property.path("allOf")) {
            if (!branch.path("description").asString().isBlank()) {
                return true;
            }
        }

        for (JsonNode anyOf : propertiesSchema.path("anyOf")) {
            for (JsonNode branch : anyOf.path("oneOf")) {
                JsonNode branchProperty = branch.path("properties").path(propertyName);
                if (!branchProperty.isMissingNode() && !branchProperty.path("description").asString().isBlank()) {
                    return true;
                }
            }
        }

        return false;
    }

    private void assertInvalidTestCase(String testCase) {
        Assertions.assertFalse(validateTestCase(testCase).isEmpty(), "Expected test case to be rejected: " + testCase);
    }

    private void assertValidTestCase(String testCase) {
        List<Error> errors = validateTestCase(testCase);
        Assertions.assertTrue(errors.isEmpty(), "Expected test case to be accepted: " + errors);
    }

    private List<Error> validateTestCase(String testCase) {
        return testCaseSchema.getSchema().validate(testCase, InputFormat.JSON);
    }

}
