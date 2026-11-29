package org.citrusframework.openapi.generator;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.servers.Server;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.openapi.generator.CitrusJavaCodegen.CustomCodegenOperation;
import org.citrusframework.openapi.generator.CitrusJavaCodegen.CustomCodegenParameter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.openapitools.codegen.CodegenConfigLoader;
import org.openapitools.codegen.CodegenOperation;
import org.openapitools.codegen.CodegenParameter;
import org.openapitools.codegen.CodegenProperty;
import org.openapitools.codegen.model.OperationMap;
import org.openapitools.codegen.model.OperationsMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.citrusframework.openapi.generator.CitrusJavaCodegen.CODEGEN_NAME;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.mock;

/**
 * This test validates the code generation process.
 */
class CitrusJavaCodegenTest {

    private CitrusJavaCodegen codegen;

    @TempDir
    private Path tempDir;

    @BeforeEach
    void setUp() {
        codegen = new CitrusJavaCodegen();
    }

    @Test
    void shouldRegisterOperationSharedByMultipleApisOnce() {
        codegen.setOutputDir(tempDir.toString());
        codegen.setResourceFolder("generated-test-resources");
        codegen.setTargetXmlnsNamespace("urn:test");

        codegen.postProcessOperationsWithModels(operationsMap("PetApi", "getPetById"), List.of());
        codegen.postProcessOperationsWithModels(operationsMap("StoreApi", "getPetById"), List.of());

        assertThat(tempDir.resolve(
                "generated-test-resources/META-INF/citrus/xml/builder/send-get-pet-by-id"))
                .content().contains("type=org.example.api.PetApiXmlActions$getPetByIdSend");
    }

    @Test
    void shouldRejectXmlActionNameRegisteredForOtherNamespace() {
        codegen.setOutputDir(tempDir.toString());
        codegen.setResourceFolder("generated-test-resources");
        codegen.setTargetXmlnsNamespace("urn:test");
        codegen.postProcessOperationsWithModels(operationsMap("PetApi", "getPetById"), List.of());

        CitrusJavaCodegen other = new CitrusJavaCodegen();
        other.setOutputDir(tempDir.toString());
        other.setResourceFolder("generated-test-resources");
        other.setTargetXmlnsNamespace("urn:other");

        assertThatThrownBy(() -> other.postProcessOperationsWithModels(
                operationsMap("StoreApi", "getPetById"), List.of()))
                .isInstanceOfSatisfying(CitrusRuntimeException.class,
                        exception -> assertThat(exception).hasMessageContaining("send-get-pet-by-id")
                                .hasMessageContaining("urn:test"));
    }

    @Test
    void shouldRemoveStaleXmlActionRegistrationsOnRegeneration() throws Exception {
        codegen.setOutputDir(tempDir.toString());
        codegen.setResourceFolder("generated-test-resources");
        codegen.setTargetXmlnsNamespace("urn:test");
        codegen.postProcessOperationsWithModels(operationsMap("PetApi", "getPetById"), List.of());

        CitrusJavaCodegen regenerated = new CitrusJavaCodegen();
        regenerated.setOutputDir(tempDir.toString());
        regenerated.setResourceFolder("generated-test-resources");
        regenerated.additionalProperties().put(CitrusJavaCodegen.TARGET_XMLNS_NAMESPACE, "urn:test");
        regenerated.additionalProperties().put(CitrusJavaCodegen.RESOURCE_FOLDER, "generated-test-resources");
        regenerated.processOpts();
        regenerated.postProcessOperationsWithModels(operationsMap("PetApi", "fetchPetById"), List.of());

        Path builders = tempDir.resolve("generated-test-resources/META-INF/citrus/xml/builder");
        assertThat(builders.resolve("send-get-pet-by-id")).doesNotExist();
        assertThat(builders.resolve("send-fetch-pet-by-id")).exists();
    }

    @Test
    void kebabCaseShouldMatchMustacheLambda() {
        com.samskivert.mustache.Mustache.Compiler compiler = com.samskivert.mustache.Mustache.compiler();
        for (String value : List.of("getPetById", "getPetByID", "uploadFile2", "getHTTPResponse",
                "find_pets_by_tags", "getV2Pet", "XMLParser", "a1B")) {
            String expected = compiler.compile("{{#k}}{{o}}{{/k}}").execute(Map.of(
                    "k", new org.openapitools.codegen.templating.mustache.KebabCaseLambda(), "o", value));
            assertThat(CitrusJavaCodegen.kebabCase(value)).as(value).isEqualTo(expected);
        }
    }

    @Test
    void shouldDisableGeneratedXmlActionBindings() {
        codegen.setOutputDir(tempDir.toString());
        codegen.setResourceFolder("generated-test-resources");
        codegen.setTargetXmlnsNamespace("urn:test");
        codegen.additionalProperties().put(CitrusJavaCodegen.GENERATE_XML_ACTION_BINDINGS, false);

        codegen.processOpts();
        codegen.postProcessOperationsWithModels(operationsMap("PetApi", "getPetById"), List.of());

        assertThat(tempDir.resolve(
                "generated-test-resources/META-INF/citrus/xml/builder/send-get-pet-by-id"))
                .doesNotExist();
        assertThat(codegen.apiTemplateFiles()).doesNotContainKey("xml_actions.mustache");
    }

    private OperationsMap operationsMap(String classname, String operationId) {
        CodegenOperation operation = new CodegenOperation();
        operation.operationId = operationId;
        operation.operationIdCamelCase = operationId;

        OperationMap operationMap = new OperationMap();
        operationMap.setClassname(classname);
        operationMap.setOperation(operation);

        OperationsMap operations = new OperationsMap();
        operations.put("package", "org.example.api");
        operations.setOperation(operationMap);
        operations.setImports(new ArrayList<>());
        return operations;
    }

    @Test
    void retrieveGeneratorBySpi() {
        CitrusJavaCodegen codegen = (CitrusJavaCodegen) CodegenConfigLoader.forName("java-citrus");
        assertThat(codegen).isNotNull();
    }

    @Test
    void arePredefinedValuesNotEmptyTest() {
        CitrusJavaCodegen codegen = new CitrusJavaCodegen();

        assertThat(codegen.getName()).isEqualTo(CODEGEN_NAME);
        assertThat(codegen.getHelp()).isNotEmpty();
        assertThat(codegen.getHttpClient()).isNotEmpty();
        assertThat(codegen.getApiPrefix()).isNotEmpty();
        assertThat(codegen.getTargetXmlnsNamespace()).isNull();
        assertThat(codegen.getGeneratedSchemaFolder()).isNotEmpty();
    }

    @Test
    void testGetName() {
        assertThat(codegen.getName()).isEqualTo("java-citrus");
    }

    @Test
    void testGetHelp() {
        String helpMessage = codegen.getHelp();
        assertThat(helpMessage).isEqualTo("Generates citrus api requests.");
    }

    @Test
    void testAdditionalPropertiesConfiguration() {
        assertThat(codegen.additionalProperties())
                .containsEntry("apiVersion", "1.0.0")
                .containsEntry(CitrusJavaCodegen.API_TYPE, CitrusJavaCodegen.API_TYPE_REST)
                .containsEntry("useJakartaEe", true);
    }

    @Test
    void testReservedWordsConfiguration() {
        assertThat(codegen.reservedWords())
                .contains("name", "description", "httpclient")
                .doesNotContain("nonReservedWord");
    }

    @Test
    void testTypeMappings() {
        assertThat(codegen.typeMapping())
                .containsEntry("binary", "org.citrusframework.spi.Resource")
                .containsEntry("file", "org.citrusframework.spi.Resource");
    }

    @Test
    void testProcessOptsWithApiType() {
        codegen.additionalProperties().put(CitrusJavaCodegen.API_TYPE, "XXX");

        assertThatThrownBy(() -> codegen.processOpts())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Unknown API_TYPE: 'XXX'");
    }

    @Test
    void testProcessOptsValidApiType() {
        codegen.additionalProperties().put(CitrusJavaCodegen.API_TYPE, CitrusJavaCodegen.API_TYPE_REST);
        codegen.setOutputDir("target");

        assertDoesNotThrow(() -> codegen.processOpts());

        assertThat(codegen.additionalProperties())
                .containsEntry(CitrusJavaCodegen.API_TYPE, CitrusJavaCodegen.API_TYPE_REST);
    }

    @Test
    void testPreprocessOpenAPI() {
        OpenAPI openAPI = new OpenAPI();
        Info info = new Info();
        Map<String, Object> extensions = new HashMap<>();
        extensions.put("x-api-owner", "citrus-framework");
        extensions.put("x-api-version", "2.0.0");
        info.setExtensions(extensions);
        openAPI.setInfo(info);

        codegen.preprocessOpenAPI(openAPI);

        assertThat(codegen.additionalProperties())
                .containsEntry("x-api-owner", "citrus-framework")
                .containsEntry("x-api-version", "2.0.0")
                .containsEntry("infoExtensions", extensions);
    }

    @Test
    void testFromProperty() {
        // Mock schema
        Schema<?> schema = mock(Schema.class);

        // Call fromProperty and verify conversion
        CodegenProperty codegenProperty = codegen.fromProperty("name", schema, true);
        assertThat(codegenProperty)
                .isInstanceOf(CodegenProperty.class)
                .hasFieldOrPropertyWithValue("name", "_name")
                .hasFieldOrPropertyWithValue("required", true);
    }

    @Test
    void testFromFormProperty() {
        Schema<?> schema = mock(Schema.class);

        @SuppressWarnings("unchecked")
        Set<String> imports = mock(Set.class);

        CodegenParameter codegenParameter = codegen.fromFormProperty("formParam", schema, imports);
        assertThat(codegenParameter)
                .isInstanceOf(CustomCodegenParameter.class)
                .hasFieldOrPropertyWithValue("paramName", "formParam");
    }

    @Test
    void testFromParameter() {
        Parameter parameter = mock(Parameter.class);

        @SuppressWarnings("unchecked")
        Set<String> imports = mock(Set.class);

        CodegenParameter codegenParameter = codegen.fromParameter(parameter, imports);
        assertThat(codegenParameter)
                .isInstanceOf(CustomCodegenParameter.class);
    }

    @Test
    void testFromOperation() {
        Operation operation = mock(Operation.class);
        List<Server> servers = Collections.emptyList();

        CodegenOperation codegenOperation = codegen.fromOperation("/path/segment1/{param1}/segment3/{param2}", "GET", operation, servers);
        assertThat(codegenOperation)
                .isInstanceOf(CustomCodegenOperation.class)
                .hasFieldOrPropertyWithValue("httpMethod", "GET")
                .hasFieldOrPropertyWithValue("path", "/path/segment1/{param1}/segment3/{param2}")
                .hasFieldOrPropertyWithValue("operationId", "pathSegment1Param1Segment3Param2GET")
                .hasFieldOrPropertyWithValue("operationIdOriginal", null);
    }

    @Test
    void shouldReturnCorrectInvokerFolder() {
        String expectedPath = "src/main/java/org/openapitools";
        assertThat(codegen.invokerFolder().replace('\\', '/')).isEqualTo(expectedPath);
    }

    @Test
    void shouldReturnCorrectSpringFolder() {
        String expectedPath = "src/main/java/org/openapitools/spring";
        assertThat(codegen.springFolder().replace('\\', '/')).isEqualTo(expectedPath);
    }

    @Test
    void shouldReturnCorrectSchemaFolder() {
        String expectedPath = "src/main/resources/schema/xsd";
        assertThat(codegen.schemaFolder().replace('\\', '/')).isEqualTo(expectedPath);
    }
}
