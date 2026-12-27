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
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import org.citrusframework.spi.Resources;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import static org.citrusframework.jbang.cli.CitrusJBangMain.Settings.CAMEL_VERSION_DEFAULT;
import static org.citrusframework.jbang.cli.util.ClientDependencyAssertions.ACTIVEMQ_CLIENT;
import static org.citrusframework.jbang.cli.util.ClientDependencyAssertions.ARTEMIS_CLIENT;
import static org.citrusframework.jbang.cli.util.ClientDependencyAssertions.IBM_MQ_CLIENT;
import static org.citrusframework.jbang.cli.util.ClientDependencyAssertions.MANAGED_VERSION;
import static org.citrusframework.jbang.cli.util.ClientDependencyAssertions.POSTGRESQL_DRIVER;
import static org.citrusframework.jbang.cli.util.ClientDependencyAssertions.assertNoClientDependency;
import static org.citrusframework.jbang.cli.util.ClientDependencyAssertions.assertSingleClientDependency;

public class YamlCodeAnalyzerTest {

    @Test
    public void shouldAnalyzeCode() throws IOException {
        YamlCodeAnalyzer analyzer = new YamlCodeAnalyzer();
        CodeAnalyzer.ScanResult scanResult = analyzer.scan(Resources.create("sample.citrus.it.yaml"));

        Assertions.assertEquals("sample.citrus.it.yaml", scanResult.name());

        Assertions.assertEquals(7, scanResult.modules().length);
        String[] foundModules = Arrays.stream(scanResult.modules()).sorted().toArray(String[]::new);
        Assertions.assertEquals("citrus-base", foundModules[0]);
        Assertions.assertEquals("citrus-camel", foundModules[1]);
        Assertions.assertEquals("citrus-http", foundModules[2]);
        Assertions.assertEquals("citrus-jbang-connector", foundModules[3]);
        Assertions.assertEquals("citrus-jms", foundModules[4]);
        Assertions.assertEquals("citrus-kafka", foundModules[5]);
        Assertions.assertEquals("citrus-testcontainers", foundModules[6]);

        Assertions.assertEquals(4, scanResult.dependencies().length);
        String[] foundDeps = Arrays.stream(scanResult.dependencies()).sorted().toArray(String[]::new);
        Assertions.assertEquals("org.apache.camel:camel-aws2-s3:${camel.version}", foundDeps[0]);
        Assertions.assertEquals("org.apache.camel:camel-paho-mqtt5:" + CAMEL_VERSION_DEFAULT, foundDeps[1]);
        Assertions.assertEquals("org.apache.camel:camel-test-infra-aws-v2:" + CAMEL_VERSION_DEFAULT, foundDeps[2]);
        Assertions.assertEquals("org.apache.camel:camel-test-infra-kafka:" + CAMEL_VERSION_DEFAULT, foundDeps[3]);

        Assertions.assertEquals(8, scanResult.actions().length);
        String[] foundActions = Arrays.stream(scanResult.actions()).sorted().toArray(String[]::new);
        Assertions.assertEquals("camel:cli:run", foundActions[0]);
        Assertions.assertEquals("camel:infra:run", foundActions[1]);
        Assertions.assertEquals("camel:receive", foundActions[2]);
        Assertions.assertEquals("camel:send", foundActions[3]);
        Assertions.assertEquals("createEndpoint", foundActions[4]);
        Assertions.assertEquals("print", foundActions[5]);
        Assertions.assertEquals("receive", foundActions[6]);
        Assertions.assertEquals("send", foundActions[7]);

        Assertions.assertEquals(1, scanResult.containers().length);
        Assertions.assertEquals("iterate", scanResult.containers()[0]);

        Assertions.assertEquals(5, scanResult.endpoints().length);
        String[] foundEndpoints = Arrays.stream(scanResult.endpoints()).sorted().toArray(String[]::new);
        Assertions.assertEquals("camel", foundEndpoints[0]);
        Assertions.assertEquals("direct", foundEndpoints[1]);
        Assertions.assertEquals("http", foundEndpoints[2]);
        Assertions.assertEquals("jms", foundEndpoints[3]);
        Assertions.assertEquals("kafka", foundEndpoints[4]);

        Assertions.assertEquals(1, scanResult.functions().length);
        Assertions.assertEquals("citrus:randomNumber", scanResult.functions()[0]);

        Assertions.assertEquals(2, scanResult.validationMatcher().length);
        String[] foundValidationMatcher = Arrays.stream(scanResult.validationMatcher()).sorted().toArray(String[]::new);
        Assertions.assertEquals("ignore", foundValidationMatcher[0]);
        Assertions.assertEquals("isNumber", foundValidationMatcher[1]);
    }

    @Test
    public void shouldAnalyzeCodeWithEndpointsAfterActions() throws IOException {
        YamlCodeAnalyzer analyzer = new YamlCodeAnalyzer();
        CodeAnalyzer.ScanResult scanResult = analyzer.scan(Resources.create("sample-endpoints-after-actions.citrus.it.yaml"));

        Assertions.assertEquals("sample-endpoints-after-actions.citrus.it.yaml", scanResult.name());

        Assertions.assertEquals(7, scanResult.modules().length);
        String[] foundModules = Arrays.stream(scanResult.modules()).sorted().toArray(String[]::new);
        Assertions.assertEquals("citrus-base", foundModules[0]);
        Assertions.assertEquals("citrus-camel", foundModules[1]);
        Assertions.assertEquals("citrus-http", foundModules[2]);
        Assertions.assertEquals("citrus-jbang-connector", foundModules[3]);
        Assertions.assertEquals("citrus-jms", foundModules[4]);
        Assertions.assertEquals("citrus-kafka", foundModules[5]);
        Assertions.assertEquals("citrus-testcontainers", foundModules[6]);

        Assertions.assertEquals(4, scanResult.endpoints().length);
        String[] foundEndpoints = Arrays.stream(scanResult.endpoints()).sorted().toArray(String[]::new);
        Assertions.assertEquals("camel", foundEndpoints[0]);
        Assertions.assertEquals("http", foundEndpoints[1]);
        Assertions.assertEquals("jms", foundEndpoints[2]);
        Assertions.assertEquals("kafka", foundEndpoints[3]);
    }

    static Object[][] multilineEndpointVariants() {
        return new Object[][] {
                { ">", "folded" },
                { ">-", "folded strip" },
                { ">+", "folded keep" },
                { "|", "literal" },
                { "|-", "literal strip" },
                { "|+", "literal keep" },
        };
    }

    @ParameterizedTest
    @MethodSource("multilineEndpointVariants")
    public void shouldExtractCamelEndpointFromMultilineScalar(String indicator, String description) {
        YamlCodeAnalyzer analyzer = new YamlCodeAnalyzer();

        String code = """
                actions:
                  - send:
                      endpoint: %s
                        camel:paho-mqtt5:myTopic?brokerUrl=tcp://localhost:12883
                      message:
                        body:
                          data: Hi
                """.formatted(indicator);

        Set<String> components = analyzer.extractCamelEndpointComponents(code);
        Assertions.assertTrue(components.contains("paho-mqtt5"), "Failed to extract Camel endpoint with %s indicator".formatted(description));
    }

    @Test
    public void shouldExtractCamelEndpointFromInlineValue() {
        YamlCodeAnalyzer analyzer = new YamlCodeAnalyzer();

        String code = """
                actions:
                  - send:
                      endpoint: "camel:direct:news"
                      message:
                        body:
                          data: Hi
                """;

        Set<String> components = analyzer.extractCamelEndpointComponents(code);
        Assertions.assertTrue(components.contains("direct"));
    }

    @Test
    public void shouldDetectEndpointFromCreateEndpointWithTypedKey() {
        YamlCodeAnalyzer analyzer = new YamlCodeAnalyzer();

        String code = """
                actions:
                  - createEndpoint:
                      kafka:
                        asynchronous:
                          name: myKafkaEndpoint
                          topic: my-topic
                """;

        Set<String> modules = new HashSet<>();
        Set<String> endpoints = analyzer.scanEndpoints(code, modules);
        Assertions.assertTrue(endpoints.contains("kafka"));
        Assertions.assertTrue(modules.contains("citrus-kafka"));
    }

    @Test
    public void shouldDetectEndpointFromCreateEndpointWithTypeAttribute() {
        YamlCodeAnalyzer analyzer = new YamlCodeAnalyzer();

        String code = """
                actions:
                  - createEndpoint:
                      type: "http"
                      properties:
                        requestUrl: "http://localhost:8080"
                """;

        Set<String> modules = new HashSet<>();
        Set<String> endpoints = analyzer.scanEndpoints(code, modules);
        Assertions.assertTrue(endpoints.contains("http"));
        Assertions.assertTrue(modules.contains("citrus-http"));
    }

    @Test
    public void shouldDetectEndpointFromCreateEndpointWithUri() {
        YamlCodeAnalyzer analyzer = new YamlCodeAnalyzer();

        String code = """
                actions:
                  - createEndpoint:
                      name: myJmsEndpoint
                      uri: "jms:my-queue"
                """;

        Set<String> modules = new HashSet<>();
        Set<String> endpoints = analyzer.scanEndpoints(code, modules);
        Assertions.assertTrue(endpoints.contains("jms"));
        Assertions.assertTrue(modules.contains("citrus-jms"));
    }

    @Test
    public void shouldDetectEndpointsAfterActions() {
        YamlCodeAnalyzer analyzer = new YamlCodeAnalyzer();

        String code = """
                name: my-test
                actions:
                  - send:
                      endpoint: http://localhost:8080/test
                      message:
                        body:
                          data: Howdy
                endpoints:
                  - jms:
                      asynchronous:
                        name: foo
                        destination: my-queue
                """;

        Set<String> modules = new HashSet<>();
        Set<String> endpoints = analyzer.scanEndpoints(code, modules);
        Assertions.assertTrue(endpoints.contains("jms"));
        Assertions.assertTrue(modules.contains("citrus-jms"));
    }

    @Test
    public void shouldDetectEndpointsAtEndOfFile() {
        YamlCodeAnalyzer analyzer = new YamlCodeAnalyzer();

        String code = """
                name: my-test
                endpoints:
                  - kafka:
                      asynchronous:
                        name: myKafka
                        topic: my-topic
                """;

        Set<String> modules = new HashSet<>();
        Set<String> endpoints = analyzer.scanEndpoints(code, modules);
        Assertions.assertTrue(endpoints.contains("kafka"));
        Assertions.assertTrue(modules.contains("citrus-kafka"));
    }

    @Test
    public void shouldDetectEndpointsBeforeActions() {
        YamlCodeAnalyzer analyzer = new YamlCodeAnalyzer();

        String code = """
                name: my-test
                endpoints:
                  - jms:
                      asynchronous:
                        name: foo
                        destination: my-queue
                actions:
                  - send:
                      endpoint: http://localhost:8080/test
                      message:
                        body:
                          data: Howdy
                """;

        Set<String> modules = new HashSet<>();
        Set<String> endpoints = analyzer.scanEndpoints(code, modules);
        Assertions.assertTrue(endpoints.contains("jms"));
        Assertions.assertTrue(modules.contains("citrus-jms"));
    }

    @Test
    public void shouldExtractCamelEndpointFromUnquotedInlineValue() {
        YamlCodeAnalyzer analyzer = new YamlCodeAnalyzer();

        String code = """
                actions:
                  - send:
                      endpoint: camel:seda:news
                      message:
                        body:
                          data: Hi
                """;

        Set<String> components = analyzer.extractCamelEndpointComponents(code);
        Assertions.assertTrue(components.contains("seda"));
    }

    @Test
    public void shouldNotDetectServiceOutsideRunBlock() {
        YamlCodeAnalyzer analyzer = new YamlCodeAnalyzer();

        String code = """
                actions:
                  - knative:
                      createTrigger:
                        service: my-service
                        channel: my-channel
                """;

        Set<String> serviceNames = analyzer.extractCamelInfraServiceNames(code);
        Assertions.assertTrue(serviceNames.isEmpty(),
                "service: outside run: block should not be detected, but found: " + serviceNames);
    }

    @Test
    public void shouldDetectServiceInRunBlock() {
        YamlCodeAnalyzer analyzer = new YamlCodeAnalyzer();

        String code = """
                actions:
                  - camel:
                      infra:
                        run:
                          service: kafka
                          autoRemove: true
                """;

        Set<String> serviceNames = analyzer.extractCamelInfraServiceNames(code);
        Assertions.assertTrue(serviceNames.contains("kafka"));
    }

    @Test
    public void shouldDetectServiceInRunBlockWithInterveningKeys() {
        YamlCodeAnalyzer analyzer = new YamlCodeAnalyzer();

        String code = """
                actions:
                  - camel:
                      infra:
                        run:
                          autoRemove: true
                          service: aws
                          implementation: sqs
                """;

        Set<String> serviceNames = analyzer.extractCamelInfraServiceNames(code);
        Assertions.assertTrue(serviceNames.contains("aws"));
    }

    @Test
    public void shouldNotDetectServiceFromJbangRunBlock() {
        YamlCodeAnalyzer analyzer = new YamlCodeAnalyzer();

        String code = """
                actions:
                  - camel:
                      jbang:
                        run:
                          integration:
                            file: "path/to/integration.yaml"
                  - knative:
                      createTrigger:
                        service: my-service
                """;

        Set<String> serviceNames = analyzer.extractCamelInfraServiceNames(code);
        Assertions.assertTrue(serviceNames.isEmpty(),
                "service: in non-infra context should not be detected, but found: " + serviceNames);
    }

    @Test
    public void shouldAddClientOfJmsConnectionFactoryBean() {
        YamlCodeAnalyzer analyzer = new YamlCodeAnalyzer();

        String code = """
                name: stock-service-test
                configuration:
                  beans:
                    - name: artemisCF
                      type: org.apache.activemq.artemis.jms.client.ActiveMQConnectionFactory
                      properties:
                        brokerURL: tcp://localhost:61616
                        user: artemis
                        password: artemis
                endpoints:
                  - jms:
                      synchronous:
                        name: stockService
                        destination: stock
                        connectionFactory: artemisCF
                actions:
                  - send:
                      endpoint: stockService
                      message:
                        body:
                          data: '{"orderId": "ORD-3001"}'
                """;

        assertSingleClientDependency(analyzer.scanDependencies(code),
                ARTEMIS_CLIENT, MANAGED_VERSION);
    }

    @Test
    public void shouldAddClientOfQuotedBeanTypes() {
        YamlCodeAnalyzer analyzer = new YamlCodeAnalyzer();

        String code = """
                configuration:
                  beans:
                    - type: "org.apache.activemq.ActiveMQConnectionFactory"
                      name: activemqCF
                    - name: mqCF
                      type: 'com.ibm.mq.jakarta.jms.MQConnectionFactory'
                actions:
                  - echo:
                      message: "Hello"
                """;

        Set<String> dependencies = analyzer.scanDependencies(code);
        assertSingleClientDependency(dependencies, ACTIVEMQ_CLIENT, MANAGED_VERSION);
        assertSingleClientDependency(dependencies, IBM_MQ_CLIENT, MANAGED_VERSION);
    }

    @Test
    public void shouldNotAddClientWithoutJmsConnectionFactoryBean() {
        YamlCodeAnalyzer analyzer = new YamlCodeAnalyzer();

        String noBean = """
                actions:
                  - createEndpoint:
                      type: jms
                  - echo:
                      message: "org.apache.activemq.artemis.jms.client.ActiveMQConnectionFactory"
                """;
        assertNoClientDependency(analyzer.scanDependencies(noBean));

        String otherBean = """
                configuration:
                  beans:
                    - name: myValidator
                      type: org.citrusframework.validation.DefaultTextEqualsMessageValidator
                actions:
                  - echo:
                      message: "Hello"
                """;
        assertNoClientDependency(analyzer.scanDependencies(otherBean));
    }

    @Test
    public void shouldPreferDepsModelineOverClientOfJmsConnectionFactoryBean() {
        YamlCodeAnalyzer analyzer = new YamlCodeAnalyzer();

        String code = """
                # deps: org.apache.artemis:artemis-jakarta-client:2.40.0
                configuration:
                  beans:
                    - name: artemisCF
                      type: org.apache.activemq.artemis.jms.client.ActiveMQConnectionFactory
                actions:
                  - echo:
                      message: "Hello"
                """;

        assertSingleClientDependency(analyzer.scanDependencies(code), ARTEMIS_CLIENT, "2\\.40\\.0");
    }

    @Test
    public void shouldNotAddClientWhenDepsModelineNamesOldArtemisGroupId() {
        YamlCodeAnalyzer analyzer = new YamlCodeAnalyzer();

        String code = """
                # deps: org.apache.activemq:artemis-jakarta-client:2.38.0
                configuration:
                  beans:
                    - name: artemisCF
                      type: org.apache.activemq.artemis.jms.client.ActiveMQConnectionFactory
                actions:
                  - echo:
                      message: "Hello"
                """;

        Assertions.assertEquals(Set.of("org.apache.activemq:artemis-jakarta-client:2.38.0"), analyzer.scanDependencies(code));
    }

    @Test
    public void shouldAddClientOfBeanTypeWithTrailingComment() {
        YamlCodeAnalyzer analyzer = new YamlCodeAnalyzer();

        String code = """
                configuration:
                  beans:
                    - name: artemisCF
                      type: org.apache.activemq.artemis.jms.client.ActiveMQConnectionFactory # Artemis broker
                actions:
                  - echo:
                      message: "Hello"
                """;

        assertSingleClientDependency(analyzer.scanDependencies(code), ARTEMIS_CLIENT, MANAGED_VERSION);
    }

    @Test
    public void shouldAddDriverOfPostgreSQLContainer() {
        YamlCodeAnalyzer analyzer = new YamlCodeAnalyzer();

        String code = """
                name: orders-sql-test
                actions:
                  - testcontainers:
                      start:
                        postgresql:
                          database: "orders"
                          initScript:
                            file: "init.sql"
                """;

        assertSingleClientDependency(analyzer.scanDependencies(code), POSTGRESQL_DRIVER, MANAGED_VERSION);
        assertSingleClientDependency(analyzer.scanDependencies("# deps: org.postgresql:postgresql:42.7.1\n" + code), POSTGRESQL_DRIVER, "42\\.7\\.1");
    }

    @Test
    public void shouldNotAddDriverWithoutPostgreSQLContainer() {
        YamlCodeAnalyzer analyzer = new YamlCodeAnalyzer();

        String code = """
                actions:
                  - testcontainers:
                      start:
                        # postgresql:
                        container:
                          image: postgresql:17
                """;

        Assertions.assertTrue(analyzer.scanDependencies(code).isEmpty());
    }
}
