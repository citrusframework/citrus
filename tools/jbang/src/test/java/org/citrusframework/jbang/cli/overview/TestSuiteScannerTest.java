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

import java.nio.file.Files;
import java.nio.file.Path;

import org.citrusframework.jbang.cli.overview.TestSuiteOverview.EndpointSummary;
import org.citrusframework.spi.Resources;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

public class TestSuiteScannerTest {

    @TempDir
    Path tempDir;

    @Test
    public void shouldAggregateMetricsFromMixedSuite() throws Exception {
        Files.writeString(tempDir.resolve("test.citrus.it.yaml"), """
                name: test
                endpoints:
                  - jms:
                      asynchronous:
                        name: ordersQueue
                  - http:
                      server:
                        name: mockApi
                actions:
                  - send:
                      endpoint: ordersQueue
                    message:
                        type: json
                        validate:
                          - path: $.id
                  - receive:
                      endpoint: kafka:events
                      message:
                        type: json
                        validate:
                          - jsonPath: $.payload
                  - echo:
                      message: hello
                  - testcontainers:
                      start:
                        kafka:
                          topic: events
                """);

        TestSuiteOverview overview = new TestSuiteScanner().scan(tempDir, true);

        Assertions.assertEquals(1, overview.totalTestFiles());
        Assertions.assertEquals(1, overview.testFilesByDsl().get("YAML"));
        Assertions.assertEquals(1, overview.testActions().get("send"));
        Assertions.assertEquals(1, overview.testActions().get("receive"));
        Assertions.assertEquals(1, overview.testActions().get("echo"));
        Assertions.assertEquals(2, overview.validations().get("JSON validation"));
        Assertions.assertEquals(1, overview.validations().get("JSON Path validation"));

        EndpointSummary jms = endpoint(overview, "JMS endpoints");
        Assertions.assertEquals(1, jms.count());
        Assertions.assertEquals("JMS (ActiveMQ)", jms.protocol());
        Assertions.assertEquals(1, endpoint(overview, "HTTP servers").count());
        Assertions.assertEquals(1, endpoint(overview, "Kafka endpoints").count());
        Assertions.assertEquals(1, overview.protocols().get("Kafka"));

        var testcontainers = overview.externalDependencies().stream()
                .filter(d -> d.name().equals("Testcontainers")).findFirst().orElseThrow();
        Assertions.assertEquals(1, testcontainers.count());
        Assertions.assertEquals(java.util.List.of("Kafka"), testcontainers.details());
        Assertions.assertTrue(overview.externalDependencies().stream().anyMatch(d -> d.name().equals("Mock servers")));
    }

    @Test
    public void shouldSkipUnparseableFilesWithWarning() throws Exception {
        Files.writeString(tempDir.resolve("broken.citrus.it.xml"), """
                <test xmlns="http://citrusframework.org/schema/xml/testcase">
                  <actions><echo>
                """);
        Files.writeString(tempDir.resolve("valid.citrus.it.yaml"), """
                name: valid
                actions:
                  - echo:
                      message: ok
                """);

        TestSuiteOverview overview = new TestSuiteScanner().scan(tempDir, true);

        Assertions.assertEquals(1, overview.totalTestFiles());
        Assertions.assertEquals(1, overview.warnings().size());
        Assertions.assertTrue(overview.warnings().getFirst().contains("broken.citrus.it.xml"));
    }

    @Test
    public void shouldIgnoreNonCitrusFiles() throws Exception {
        Files.writeString(tempDir.resolve("application.yaml"), """
                server:
                  port: 8080
                """);
        Files.writeString(tempDir.resolve("pom.xml"), """
                <project><artifactId>example</artifactId></project>
                """);
        Files.writeString(tempDir.resolve("PlainTest.java"), """
                class PlainTest {
                    void test() {}
                }
                """);

        TestSuiteOverview overview = new TestSuiteScanner().scan(tempDir, true);

        Assertions.assertEquals(0, overview.totalTestFiles());
        Assertions.assertTrue(overview.testActions().isEmpty());
    }

    @Test
    public void shouldScanSampleCitrusSources() throws Exception {
        TestSuiteOverview yamlOverview = new TestSuiteScanner()
                .scan(Resources.fromClasspath("sample.citrus.it.yaml").file().toPath(), true);

        Assertions.assertEquals(1, yamlOverview.totalTestFiles(), yamlOverview.warnings().toString());
        Assertions.assertEquals(1, yamlOverview.testFilesByDsl().get("YAML"));
        Assertions.assertTrue(yamlOverview.testActions().containsKey("send"));
        Assertions.assertTrue(yamlOverview.testActions().containsKey("receive"));
        Assertions.assertTrue(yamlOverview.testActions().containsKey("print"));
        Assertions.assertTrue(yamlOverview.testActions().containsKey("create-endpoint"));
        Assertions.assertTrue(yamlOverview.testActions().containsKey("iterate"));
        Assertions.assertTrue(yamlOverview.testActions().containsKey("camel:cli:run"));
        Assertions.assertTrue(yamlOverview.testActions().containsKey("camel:infra:run"));
        Assertions.assertTrue(yamlOverview.endpoints().stream().anyMatch(e -> e.name().equals("JMS endpoints")));
        Assertions.assertTrue(yamlOverview.endpoints().stream().anyMatch(e -> e.name().equals("HTTP clients")));
        Assertions.assertTrue(yamlOverview.endpoints().stream().anyMatch(e -> e.name().equals("Kafka endpoints")));
        Assertions.assertTrue(yamlOverview.endpoints().stream().anyMatch(e -> e.name().equals("Camel endpoints")));
        Assertions.assertTrue(yamlOverview.endpoints().stream().anyMatch(e -> e.name().equals("Direct endpoints")));

        TestSuiteOverview javaOverview = new TestSuiteScanner()
                .scan(Resources.fromClasspath("runnable/SampleIT.java").file().toPath(), true);
        Assertions.assertEquals(1, javaOverview.totalTestFiles());
        Assertions.assertEquals(1, javaOverview.testFilesByDsl().get("Java"));
        Assertions.assertEquals(1, javaOverview.testActions().get("create-variable"));
        Assertions.assertEquals(1, javaOverview.testActions().get("echo"));
    }

    @Test
    public void shouldAggregateEndpointCountsAcrossFiles() throws Exception {
        Files.writeString(tempDir.resolve("first.citrus.it.yaml"), """
                name: first
                actions:
                  - send:
                      endpoint: http://localhost:8080/first
                """);
        Files.writeString(tempDir.resolve("second.citrus.it.yaml"), """
                name: second
                actions:
                  - send:
                      endpoint: http://localhost:8080/second
                """);

        TestSuiteOverview overview = new TestSuiteScanner().scan(tempDir, true);

        Assertions.assertEquals(2, overview.totalTestFiles());
        Assertions.assertEquals(2, endpoint(overview, "HTTP clients").count());
        Assertions.assertEquals(2, overview.protocols().get("HTTP/HTTPS"));
    }

    @Test
    public void shouldCountXmlValidationInsideContainerOnlyOnce() throws Exception {
        Files.writeString(tempDir.resolve("container.citrus.it.xml"), """
                <test xmlns="http://citrusframework.org/schema/xml/testcase" name="container">
                  <actions>
                    <sequential>
                      <actions>
                        <receive endpoint="kafka:orders">
                          <message type="json">
                            <validate path="$.id"/>
                          </message>
                        </receive>
                      </actions>
                    </sequential>
                  </actions>
                </test>
                """);

        TestSuiteOverview overview = new TestSuiteScanner().scan(tempDir, true);

        Assertions.assertEquals(1, overview.testActions().get("receive"));
        Assertions.assertEquals(1, overview.validations().get("JSON validation"));
        Assertions.assertEquals(1, endpoint(overview, "Kafka endpoints").count());
    }

    @Test
    public void shouldSanitizeListMapValuesStartingWithMatcherIndicator() throws Exception {
        Files.writeString(tempDir.resolve("matcher.citrus.it.yaml"), """
                name: matcher
                actions:
                  - receive:
                      endpoint: kafka:test
                      message:
                        headers:
                          - value: @ignore@
                """);

        TestSuiteOverview overview = new TestSuiteScanner().scan(tempDir, true);

        Assertions.assertTrue(overview.warnings().isEmpty(), overview.warnings().toString());
        Assertions.assertEquals(1, overview.totalTestFiles());
        Assertions.assertEquals(1, overview.testActions().get("receive"));
    }

    @Test
    public void shouldScanYamlHttpGroupActionsAndGroupEndpoints() throws Exception {
        Files.writeString(tempDir.resolve("http-group.citrus.it.yaml"), """
                name: http-group
                actions:
                  - http:
                      server: httpServer
                      receiveRequest:
                        POST:
                          path: /orders
                          validate:
                            - xpath:
                                - expression: //id
                                  value: 1
                  - http:
                      client: httpClient
                      sendRequest:
                        GET:
                          path: /orders
                """);

        TestSuiteOverview overview = new TestSuiteScanner().scan(tempDir, true);

        Assertions.assertTrue(overview.warnings().isEmpty(), overview.warnings().toString());
        Assertions.assertEquals(1, overview.testActions().get("http:receiveRequest"));
        Assertions.assertEquals(1, overview.testActions().get("http:sendRequest"));
        Assertions.assertFalse(overview.testActions().containsKey("http"));
        Assertions.assertEquals(1, overview.validations().get("XPath validation"));
        Assertions.assertEquals(1, endpoint(overview, "HTTP servers").count());
        Assertions.assertEquals(1, endpoint(overview, "HTTP clients").count());
        Assertions.assertEquals(2, overview.protocols().get("HTTP/HTTPS"));
    }

    @Test
    public void shouldScanXmlHttpGroupActionsAndEndpoints() throws Exception {
        Files.writeString(tempDir.resolve("http-group.citrus.it.xml"), """
                <test xmlns="http://citrusframework.org/schema/xml/testcase" name="http-group">
                  <actions>
                    <http client="echoHttpClient">
                      <send-request>
                        <POST path="/orders">
                          <body><data>hello</data></body>
                        </POST>
                      </send-request>
                    </http>
                    <http server="echoHttpServer">
                      <receive-request>
                        <POST path="/orders" type="plaintext"/>
                      </receive-request>
                    </http>
                  </actions>
                </test>
                """);

        TestSuiteOverview overview = new TestSuiteScanner().scan(tempDir, true);

        Assertions.assertTrue(overview.warnings().isEmpty(), overview.warnings().toString());
        Assertions.assertEquals(1, overview.testActions().get("http:sendRequest"));
        Assertions.assertEquals(1, overview.testActions().get("http:receiveRequest"));
        Assertions.assertFalse(overview.testActions().containsKey("http"));
        Assertions.assertEquals(1, endpoint(overview, "HTTP clients").count());
        Assertions.assertEquals(1, endpoint(overview, "HTTP servers").count());
        Assertions.assertEquals(2, overview.protocols().get("HTTP/HTTPS"));
        Assertions.assertTrue(overview.externalDependencies().stream().anyMatch(d -> d.name().equals("Mock servers")));
    }

    @Test
    public void shouldScanKebabCaseHooksAndFlatSuiteForms() throws Exception {
        Files.writeString(tempDir.resolve("kebab.citrus.it.yaml"), """
                test-suite:
                  name: kebab
                  before-all:
                    - echo:
                        message: before
                  after-all:
                    - echo:
                        message: after
                  tests:
                    - name: a
                      actions:
                        - echo:
                            message: a
                """);
        Files.writeString(tempDir.resolve("flat.citrus.it.yaml"), """
                name: flat
                beforeAll:
                  - echo:
                      message: before
                tests:
                  - name: ok
                    actions:
                      - echo:
                          message: ok
                """);

        TestSuiteOverview overview = new TestSuiteScanner().scan(tempDir, true);

        Assertions.assertEquals(2, overview.totalTestFiles());
        Assertions.assertEquals(5, overview.testActions().get("echo"));
        Assertions.assertTrue(overview.warnings().isEmpty(), overview.warnings().toString());
    }

    @Test
    public void shouldSkipIgnoredDirectories() throws Exception {
        Files.createDirectories(tempDir.resolve("target"));
        Files.writeString(tempDir.resolve("target/ignored.citrus.it.yaml"), """
                name: ignored
                actions:
                  - echo:
                      message: ignored
                """);
        Files.createDirectories(tempDir.resolve(".hidden"));
        Files.writeString(tempDir.resolve(".hidden/ignored.citrus.it.yaml"), """
                name: hidden
                actions:
                  - echo:
                      message: hidden
                """);
        Files.createDirectories(tempDir.resolve("suite"));
        Files.writeString(tempDir.resolve("suite/visible.citrus.it.yaml"), """
                name: visible
                actions:
                  - echo:
                      message: visible
                """);

        TestSuiteOverview overview = new TestSuiteScanner().scan(tempDir, true);

        Assertions.assertEquals(1, overview.totalTestFiles());
        Assertions.assertEquals(1, overview.testActions().get("echo"));
    }

    @Test
    public void shouldIgnoreNonCitrusJavaCallsAndRedactJdbcCredentials() throws Exception {
        Files.writeString(tempDir.resolve("SafeIT.java"), """
                package sample;

                import org.citrusframework.TestCaseRunner;
                import org.citrusframework.annotations.CitrusResource;
                import org.citrusframework.annotations.CitrusTest;
                import org.testcontainers.containers.KafkaContainer;
                import org.testcontainers.containers.PostgreSQLContainer;

                class SafeIT {
                    @CitrusResource
                    TestCaseRunner runner;

                    private void send() {
                    }

                    @CitrusTest
                    void test() throws Exception {
                        Thread.sleep(10);
                        org.junit.jupiter.api.Assertions.fail("not yet");
                        Server httpServer = null;
                        httpServer.start();
                        Container container = null;
                        container.stop();
                        String url = "jdbc:postgresql://user:pass@db:5432/app?user=app&password=s3cret";
                        PostgreSQLContainer<?> pg = new PostgreSQLContainer<>("postgres:16");
                        KafkaContainer kafka = new KafkaContainer<>();
                        runner.then(http().client("api").send().post("/x"));
                        runner.then(testcontainers().start().image("redis:7"));
                    }
                }
                """);

        TestSuiteOverview overview = new TestSuiteScanner().scan(tempDir, true);

        Assertions.assertTrue(overview.warnings().isEmpty(), overview.warnings().toString());
        Assertions.assertEquals(1, overview.totalTestFiles());
        Assertions.assertEquals(1, overview.testActions().get("send"));
        Assertions.assertFalse(overview.testActions().containsKey("sleep"));
        Assertions.assertFalse(overview.testActions().containsKey("fail"));
        Assertions.assertFalse(overview.testActions().containsKey("start"));
        Assertions.assertFalse(overview.testActions().containsKey("stop"));

        var testcontainers = overview.externalDependencies().stream()
                .filter(d -> d.name().equals("Testcontainers")).findFirst().orElseThrow();
        Assertions.assertEquals(3, testcontainers.count());
        Assertions.assertTrue(testcontainers.details().contains("PostgreSQL"));
        Assertions.assertTrue(testcontainers.details().contains("Kafka"));
        Assertions.assertTrue(testcontainers.details().contains("redis:7"));

        var database = overview.externalDependencies().stream()
                .filter(d -> d.name().equals("Database connections")).findFirst().orElseThrow();
        Assertions.assertTrue(database.details().contains("jdbc:postgresql://db:5432/app"), database.details().toString());
        Assertions.assertTrue(database.details().stream().noneMatch(d -> d.contains("password") || d.contains("user=app")
                || d.contains("pass@")));
    }

    private EndpointSummary endpoint(TestSuiteOverview overview, String name) {
        return overview.endpoints().stream()
                .filter(e -> e.name().equals(name))
                .findFirst()
                .orElseThrow();
    }
}
