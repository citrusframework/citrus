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
        Assertions.assertEquals(1, overview.validations().get("JSON validation"));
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

    private EndpointSummary endpoint(TestSuiteOverview overview, String name) {
        return overview.endpoints().stream()
                .filter(e -> e.name().equals(name))
                .findFirst()
                .orElseThrow();
    }
}
