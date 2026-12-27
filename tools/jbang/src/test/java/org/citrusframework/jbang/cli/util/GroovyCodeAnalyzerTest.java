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

import static org.citrusframework.jbang.cli.CitrusJBangMain.Settings.CAMEL_VERSION_DEFAULT;
import static org.citrusframework.jbang.cli.util.ClientDependencyAssertions.ARTEMIS_CLIENT;
import static org.citrusframework.jbang.cli.util.ClientDependencyAssertions.IBM_MQ_CLIENT;
import static org.citrusframework.jbang.cli.util.ClientDependencyAssertions.MANAGED_VERSION;
import static org.citrusframework.jbang.cli.util.ClientDependencyAssertions.POSTGRESQL_DRIVER;
import static org.citrusframework.jbang.cli.util.ClientDependencyAssertions.assertNoClientDependency;
import static org.citrusframework.jbang.cli.util.ClientDependencyAssertions.assertSingleClientDependency;

public class GroovyCodeAnalyzerTest {

    @Test
    public void shouldAnalyzeCode() throws IOException {
        GroovyCodeAnalyzer analyzer = new GroovyCodeAnalyzer();
        CodeAnalyzer.ScanResult scanResult = analyzer.scan(Resources.create("sample.citrus.it.groovy"));

        Assertions.assertEquals("sample.citrus.it.groovy", scanResult.name());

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
    public void shouldDetectEndpointFromCreateEndpointWithType() {
        GroovyCodeAnalyzer analyzer = new GroovyCodeAnalyzer();

        String code = """
                actions {
                    $(createEndpoint().type("kafka")
                            .endpointName("myKafkaEndpoint")
                            .property("topic", "my-topic"))
                }
                """;

        Set<String> modules = new HashSet<>();
        Set<String> endpoints = analyzer.scanEndpoints(code, modules);
        Assertions.assertTrue(endpoints.contains("kafka"));
        Assertions.assertTrue(modules.contains("citrus-kafka"));
    }

    @Test
    public void shouldDetectEndpointFromCreateEndpointWithUri() {
        GroovyCodeAnalyzer analyzer = new GroovyCodeAnalyzer();

        String code = """
                actions {
                    $(createEndpoint("jms:my-queue").endpointName("myJmsEndpoint"))
                }
                """;

        Set<String> modules = new HashSet<>();
        Set<String> endpoints = analyzer.scanEndpoints(code, modules);
        Assertions.assertTrue(endpoints.contains("jms"));
        Assertions.assertTrue(modules.contains("citrus-jms"));
    }

    @Test
    public void shouldAddClientOfJmsConnectionFactoryBean() {
        GroovyCodeAnalyzer analyzer = new GroovyCodeAnalyzer();

        String code = """
                import org.apache.activemq.artemis.jms.client.ActiveMQConnectionFactory

                configuration {
                    beans {
                        bean('artemisCF', ActiveMQConnectionFactory.class)
                        bean("mqCF", com.ibm.mq.jakarta.jms.MQConnectionFactory)
                    }
                }
                """;

        Set<String> dependencies = analyzer.scanDependencies(code);
        assertSingleClientDependency(dependencies, ARTEMIS_CLIENT, MANAGED_VERSION);
        assertSingleClientDependency(dependencies, IBM_MQ_CLIENT, MANAGED_VERSION);
    }

    @Test
    public void shouldNotAddClientWithoutJmsConnectionFactoryBean() {
        GroovyCodeAnalyzer analyzer = new GroovyCodeAnalyzer();

        String code = """
                import org.citrusframework.validation.DefaultTextEqualsMessageValidator

                configuration {
                    beans {
                        bean(DefaultTextEqualsMessageValidator.class)
                    }
                }

                actions {
                    $(echo("org.apache.activemq.artemis.jms.client.ActiveMQConnectionFactory"))
                }
                """;

        assertNoClientDependency(analyzer.scanDependencies(code));
    }

    @Test
    public void shouldPreferDepsModelineOverClientOfJmsConnectionFactoryBean() {
        GroovyCodeAnalyzer analyzer = new GroovyCodeAnalyzer();

        String code = """
                // deps: org.apache.artemis:artemis-jakarta-client:2.40.0
                import org.apache.activemq.artemis.jms.client.ActiveMQConnectionFactory

                configuration {
                    beans {
                        bean('artemisCF', ActiveMQConnectionFactory)
                    }
                }
                """;

        assertSingleClientDependency(analyzer.scanDependencies(code), ARTEMIS_CLIENT, "2\\.40\\.0");
    }

    @Test
    public void shouldAddClientOfAliasedAndWildcardImports() {
        GroovyCodeAnalyzer analyzer = new GroovyCodeAnalyzer();

        String code = """
                import org.apache.activemq.artemis.jms.client.ActiveMQConnectionFactory as ArtemisConnectionFactory
                import com.ibm.mq.jakarta.jms.*

                configuration {
                    beans {
                        bean('artemisCF', ArtemisConnectionFactory)
                        bean('mqCF', MQConnectionFactory)
                    }
                }
                """;

        Set<String> dependencies = analyzer.scanDependencies(code);
        assertSingleClientDependency(dependencies, ARTEMIS_CLIENT, MANAGED_VERSION);
        assertSingleClientDependency(dependencies, IBM_MQ_CLIENT, MANAGED_VERSION);
    }

    @Test
    public void shouldAddDriverOfPostgreSQLContainer() {
        GroovyCodeAnalyzer analyzer = new GroovyCodeAnalyzer();

        String code = """
                actions {
                    $(testcontainers()
                        .postgreSQL()
                        .start()
                        .initScript("CREATE TABLE orders (id INTEGER);"))
                }
                """;

        assertSingleClientDependency(analyzer.scanDependencies(code), POSTGRESQL_DRIVER, MANAGED_VERSION);
        assertSingleClientDependency(analyzer.scanDependencies("// deps: org.postgresql:postgresql:42.7.1\n" + code), POSTGRESQL_DRIVER, "42\\.7\\.1");
    }

    @Test
    public void shouldNotAddDriverWithoutPostgreSQLContainer() {
        GroovyCodeAnalyzer analyzer = new GroovyCodeAnalyzer();

        String code = """
                actions {
                    $(testcontainers()
                        .container()
                        .start()
                        .image("postgresql:17"))
                }
                """;

        Assertions.assertTrue(analyzer.scanDependencies(code).isEmpty());
    }
}
