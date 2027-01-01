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

package org.citrusframework.jbang.cli.commands;

import java.nio.file.Files;
import java.nio.file.Path;

import org.citrusframework.jbang.cli.CitrusJBangMain;
import org.citrusframework.jbang.cli.JsonSupport;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.JsonNode;

public class OverviewTest extends CommandTest {

    @TempDir
    Path tempDir;

    @Test
    public void shouldRenderTableOverviewForMixedDslSuite() throws Exception {
        createMixedSuite(tempDir);
        createMalformedFile(tempDir);

        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("overview", tempDir.toString());

        String output = printer.getOutput();
        Assertions.assertTrue(output.contains("Citrus Test Suite Overview — " + tempDir.toAbsolutePath().normalize()));
        Assertions.assertTrue(output.contains("Total test files"));
        Assertions.assertTrue(output.contains("YAML (1)"));
        Assertions.assertTrue(output.contains("XML (1)"));
        Assertions.assertTrue(output.contains("Java (1)"));
        Assertions.assertTrue(output.contains("Groovy (1)"));
        Assertions.assertTrue(output.contains("ENDPOINTS"));
        Assertions.assertTrue(output.contains("HTTP clients"));
        Assertions.assertTrue(output.contains("HTTP servers"));
        Assertions.assertTrue(output.contains("Kafka endpoints"));
        Assertions.assertTrue(output.contains("VALIDATION TYPES"));
        Assertions.assertTrue(output.contains("JSON validation"));
        Assertions.assertTrue(output.contains("TEST ACTIONS"));
        Assertions.assertTrue(output.contains("send"));
        Assertions.assertTrue(output.contains("EXTERNAL DEPENDENCIES"));
        Assertions.assertTrue(output.contains("Testcontainers"));
        Assertions.assertTrue(output.contains("PostgreSQL"));
        Assertions.assertTrue(output.contains("Mock servers"));
        Assertions.assertTrue(output.contains("WARNINGS"));
        Assertions.assertTrue(output.contains("broken.citrus.it.yaml"));
    }

    @Test
    public void shouldRenderJsonOverview() throws Exception {
        createMixedSuite(tempDir);

        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("overview", tempDir.toString(), "--json");

        JsonNode json = JsonSupport.json().readTree(printer.getOutput());
        Assertions.assertEquals(tempDir.toAbsolutePath().normalize().toString(), json.path("directory").asString());
        Assertions.assertEquals(4, json.path("totalTestFiles").asInt());
        Assertions.assertEquals(1, json.path("testFilesByDsl").path("YAML").asInt());
        Assertions.assertEquals(1, json.path("testFilesByDsl").path("XML").asInt());
        Assertions.assertEquals(1, json.path("testFilesByDsl").path("Java").asInt());
        Assertions.assertEquals(1, json.path("testFilesByDsl").path("Groovy").asInt());
        Assertions.assertTrue(json.path("endpoints").isArray());
        Assertions.assertTrue(json.path("endpoints").size() > 0);
        Assertions.assertTrue(json.path("validations").has("JSON validation"));
        Assertions.assertTrue(json.path("testActions").has("send"));
        Assertions.assertTrue(json.path("externalDependencies").size() >= 2);
    }

    @Test
    public void shouldRenderMarkdownOverview() throws Exception {
        createMixedSuite(tempDir);

        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("overview", tempDir.toString(), "--markdown");

        String output = printer.getOutput();
        Assertions.assertTrue(output.startsWith("# Citrus Test Suite Overview — "));
        Assertions.assertTrue(output.contains("## Metrics"));
        Assertions.assertTrue(output.contains("## Endpoints"));
        Assertions.assertTrue(output.contains("## Validation Types"));
        Assertions.assertTrue(output.contains("## Test Actions"));
        Assertions.assertTrue(output.contains("## External Dependencies"));
        Assertions.assertTrue(output.contains("| Total test files | 4 |"));
        Assertions.assertTrue(output.contains("| HTTP clients |"));
    }

    @Test
    public void shouldSupportFormatOption() throws Exception {
        createMixedSuite(tempDir);

        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("overview", tempDir.toString(), "--format", "json");

        Assertions.assertTrue(printer.getOutput().startsWith("{"));
        JsonNode json = JsonSupport.json().readTree(printer.getOutput());
        Assertions.assertEquals(4, json.path("totalTestFiles").asInt());
    }

    @Test
    public void shouldRespectRecursiveOption() throws Exception {
        createMixedSuite(tempDir);
        Path nested = tempDir.resolve("nested");
        Files.createDirectories(nested);
        Files.writeString(nested.resolve("nested.citrus.it.yaml"), """
                name: nested
                actions:
                  - echo:
                      message: nested
                """);

        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("overview", tempDir.toString(), "--format", "json");
        Assertions.assertEquals(5, JsonSupport.json().readTree(printer.getOutput()).path("totalTestFiles").asInt());

        printer = new org.citrusframework.jbang.cli.StringPrinter();
        main = createCitrusJBangMain();
        main.execute("overview", tempDir.toString(), "--recursive", "false", "--format", "json");
        Assertions.assertEquals(4, JsonSupport.json().readTree(printer.getOutput()).path("totalTestFiles").asInt());

        printer = new org.citrusframework.jbang.cli.StringPrinter();
        main = createCitrusJBangMain();
        main.execute("overview", "--recursive", "false", tempDir.toString(), "--format", "json");
        Assertions.assertEquals(4, JsonSupport.json().readTree(printer.getOutput()).path("totalTestFiles").asInt());

        printer = new org.citrusframework.jbang.cli.StringPrinter();
        main = createCitrusJBangMain();
        main.execute("overview", tempDir.toString(), "--recursive=false", "--format", "json");
        Assertions.assertEquals(4, JsonSupport.json().readTree(printer.getOutput()).path("totalTestFiles").asInt());
    }

    @Test
    public void shouldScanDirectoryNamedLikeBoolean() throws Exception {
        Path directory = tempDir.resolve("true");
        Files.createDirectories(directory);
        Files.writeString(directory.resolve("sample.citrus.it.yaml"), """
                name: sample
                actions:
                  - echo:
                      message: hello
                """);

        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("overview", directory.toString(), "--format", "json");

        Assertions.assertEquals(1, JsonSupport.json().readTree(printer.getOutput()).path("totalTestFiles").asInt());
    }

    @Test
    public void shouldFailOnUnsupportedFormat() {
        CitrusJBangMain main = createCitrusJBangMain(1);
        main.execute("overview", tempDir.toString(), "--format", "bogus");
        Assertions.assertTrue(printer.getOutput().contains("Unsupported output format"));
    }

    @Test
    public void shouldFailOnMissingDirectory() {
        CitrusJBangMain main = createCitrusJBangMain(1);
        main.execute("overview", tempDir.resolve("missing").toString());
        Assertions.assertTrue(printer.getOutput().contains("Directory does not exist"));
    }

    @Test
    public void shouldFailOnMultiplePaths() {
        CitrusJBangMain main = createCitrusJBangMain(1);
        main.execute("overview", tempDir.resolve("first").toString(), tempDir.resolve("second").toString());
        Assertions.assertTrue(printer.getOutput().contains("Only one directory"));
    }

    static void createMixedSuite(Path directory) throws Exception {
        Files.writeString(directory.resolve("orders.citrus.it.yaml"), """
                name: yaml-test
                endpoints:
                  - http:
                      client:
                        name: httpClient
                  - http:
                      server:
                        name: httpServer
                  - kafka:
                      asynchronous:
                        name: kafkaEndpoint
                actions:
                  - send:
                      endpoint: http://localhost:8080/orders
                      message:
                        type: json
                        validate:
                          - path: $.id
                  - receive:
                      endpoint: kafka:orders
                      message:
                        type: json
                        validate:
                          - path: $.status
                          - jsonPath: $.items
                  - echo:
                      message: hello
                  - testcontainers:
                      start:
                        postgresql:
                          databaseName: test
                """);

        Files.writeString(directory.resolve("orders.citrus.it.xml"), """
                <test xmlns="http://citrusframework.org/schema/xml/testcase" name="xml-test">
                  <endpoints>
                    <soap>
                      <client name="soapClient"/>
                    </soap>
                  </endpoints>
                  <actions>
                    <send endpoint="soap:orders">
                      <message type="xml">
                        <validate>
                          <xpath expression="/order/id"/>
                        </validate>
                      </message>
                    </send>
                    <receive endpoint="kafka:orders">
                      <message type="json">
                        <validate>
                          <json-path expression="$.id"/>
                        </validate>
                      </message>
                    </receive>
                    <create-endpoint name="myDirect">
                      <direct>
                        <asynchronous queue="test-queue"/>
                      </direct>
                    </create-endpoint>
                    <testcontainers>
                      <start>
                        <postgresql/>
                      </start>
                    </testcontainers>
                    <iterate condition="i &lt; 2">
                      <actions>
                        <echo message="hi"/>
                      </actions>
                    </iterate>
                  </actions>
                </test>
                """);

        Files.writeString(directory.resolve("OrdersIT.java"), """
                package sample;

                import org.citrusframework.annotations.CitrusTest;
                import org.citrusframework.annotations.CitrusResource;
                import org.citrusframework.TestCaseRunner;
                import org.citrusframework.dsl.TestActionSupport;
                import org.citrusframework.message.MessageType;

                class OrdersIT implements TestActionSupport {
                    @CitrusResource
                    TestCaseRunner runner;

                    @CitrusTest
                    void test() {
                        runner.given(
                            http().client("apiClient").send().post("/orders"),
                            createVariables().variable("id", "1"));
                        runner.then(
                            http().server("mockServer").receive().get(),
                            receive().endpoint("kafka:orders").message()
                                .type(MessageType.JSON)
                                .validate(validation().jsonPath()),
                            echo().message("done"),
                            testcontainers().postgreSQL().start(),
                            sql().statement("SELECT 1"));
                    }
                }
                """);

        Files.writeString(directory.resolve("sample.citrus.it.groovy"), """
                name "groovy-test"
                actions {
                    $(echo().message("hello"))
                    $(send().endpoint("jms:orders").message().body("hello"))
                }
                """);
    }

    static void createMalformedFile(Path directory) throws Exception {
        Files.writeString(directory.resolve("broken.citrus.it.yaml"), """
                name: broken
                actions:
                  - send: [unclosed
                """);
    }
}
