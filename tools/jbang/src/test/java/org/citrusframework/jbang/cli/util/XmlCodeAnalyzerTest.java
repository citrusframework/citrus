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

public class XmlCodeAnalyzerTest {

    @Test
    public void shouldAnalyzeCode() throws IOException {
        XmlCodeAnalyzer analyzer = new XmlCodeAnalyzer();
        CodeAnalyzer.ScanResult scanResult = analyzer.scan(Resources.create("sample.citrus.it.xml"));

        Assertions.assertEquals("sample.citrus.it.xml", scanResult.name());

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

        Assertions.assertEquals(7, scanResult.actions().length);
        String[] foundActions = Arrays.stream(scanResult.actions()).sorted().toArray(String[]::new);
        Assertions.assertEquals("camel:cli:run", foundActions[0]);
        Assertions.assertEquals("camel:infra:run", foundActions[1]);
        Assertions.assertEquals("camel:receive", foundActions[2]);
        Assertions.assertEquals("camel:send", foundActions[3]);
        Assertions.assertEquals("print", foundActions[4]);
        Assertions.assertEquals("receive", foundActions[5]);
        Assertions.assertEquals("send", foundActions[6]);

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
    public void shouldDetectEndpointFromCreateEndpointWithTypeAttribute() {
        XmlCodeAnalyzer analyzer = new XmlCodeAnalyzer();

        String code = """
                <actions>
                  <create-endpoint type="kafka" auto-close="true">
                    <properties>
                      <property name="topic" value="my-topic"/>
                    </properties>
                  </create-endpoint>
                </actions>
                """;

        Set<String> modules = new HashSet<>();
        Set<String> endpoints = analyzer.scanEndpoints(code, modules);
        Assertions.assertTrue(endpoints.contains("kafka"));
        Assertions.assertTrue(modules.contains("citrus-kafka"));
    }

    @Test
    public void shouldDetectEndpointFromCreateEndpointWithChildElement() {
        XmlCodeAnalyzer analyzer = new XmlCodeAnalyzer();

        String code = """
                <actions>
                  <create-endpoint name="myHttpEndpoint">
                    <http>
                      <client requestUrl="http://localhost:8080"/>
                    </http>
                  </create-endpoint>
                </actions>
                """;

        Set<String> modules = new HashSet<>();
        Set<String> endpoints = analyzer.scanEndpoints(code, modules);
        Assertions.assertTrue(endpoints.contains("http"));
        Assertions.assertTrue(modules.contains("citrus-http"));
    }

    @Test
    public void shouldDetectEndpointFromCreateEndpointWithUri() {
        XmlCodeAnalyzer analyzer = new XmlCodeAnalyzer();

        String code = """
                <actions>
                  <create-endpoint name="myJmsEndpoint" uri="jms:my-queue"/>
                </actions>
                """;

        Set<String> modules = new HashSet<>();
        Set<String> endpoints = analyzer.scanEndpoints(code, modules);
        Assertions.assertTrue(endpoints.contains("jms"));
        Assertions.assertTrue(modules.contains("citrus-jms"));
    }

    @Test
    public void shouldAddClientOfJmsConnectionFactoryBean() {
        XmlCodeAnalyzer analyzer = new XmlCodeAnalyzer();

        String code = """
                <test name="StockServiceTest" xmlns="http://citrusframework.org/schema/xml/testcase">
                  <configuration>
                    <beans>
                      <bean name="artemisCF" type="org.apache.activemq.artemis.jms.client.ActiveMQConnectionFactory">
                        <property name="brokerURL" value="tcp://localhost:61616"/>
                      </bean>
                      <bean type="com.ibm.mq.jakarta.jms.MQConnectionFactory" name="mqCF"/>
                    </beans>
                  </configuration>
                  <actions>
                    <echo message="Hello"/>
                  </actions>
                </test>
                """;

        Set<String> dependencies = analyzer.scanDependencies(code);
        assertSingleClientDependency(dependencies, ARTEMIS_CLIENT, MANAGED_VERSION);
        assertSingleClientDependency(dependencies, IBM_MQ_CLIENT, MANAGED_VERSION);
    }

    @Test
    public void shouldNotAddClientWithoutJmsConnectionFactoryBean() {
        XmlCodeAnalyzer analyzer = new XmlCodeAnalyzer();

        String code = """
                <test name="BeansTest" xmlns="http://citrusframework.org/schema/xml/testcase">
                  <configuration>
                    <beans>
                      <bean name="myValidator" type="org.citrusframework.validation.DefaultTextEqualsMessageValidator"/>
                    </beans>
                  </configuration>
                  <actions>
                    <echo message="org.apache.activemq.artemis.jms.client.ActiveMQConnectionFactory"/>
                  </actions>
                </test>
                """;

        assertNoClientDependency(analyzer.scanDependencies(code));
    }

    @Test
    public void shouldPreferDepsModelineOverClientOfJmsConnectionFactoryBean() {
        XmlCodeAnalyzer analyzer = new XmlCodeAnalyzer();

        String code = """
                <!-- deps: org.apache.artemis:artemis-jakarta-client:2.40.0 -->
                <test name="StockServiceTest" xmlns="http://citrusframework.org/schema/xml/testcase">
                  <configuration>
                    <beans>
                      <bean name="artemisCF" type="org.apache.activemq.artemis.jms.client.ActiveMQConnectionFactory"/>
                    </beans>
                  </configuration>
                </test>
                """;

        assertSingleClientDependency(analyzer.scanDependencies(code), ARTEMIS_CLIENT, "2\\.40\\.0");
    }

    @Test
    public void shouldAddClientOfSingleQuotedBeanType() {
        XmlCodeAnalyzer analyzer = new XmlCodeAnalyzer();

        String code = """
                <test name='StockServiceTest' xmlns='http://citrusframework.org/schema/xml/testcase'>
                  <configuration>
                    <beans>
                      <bean name='artemisCF' type='org.apache.activemq.artemis.jms.client.ActiveMQConnectionFactory'/>
                    </beans>
                  </configuration>
                </test>
                """;

        assertSingleClientDependency(analyzer.scanDependencies(code), ARTEMIS_CLIENT, MANAGED_VERSION);
    }

    @Test
    public void shouldAddDriverOfPostgreSQLContainer() {
        XmlCodeAnalyzer analyzer = new XmlCodeAnalyzer();

        String code = """
                <test name="OrdersTest" xmlns="http://citrusframework.org/schema/xml/testcase">
                  <actions>
                    <testcontainers>
                      <start>
                        <postgresql database="orders">
                          <init-script file="init.sql"/>
                        </postgresql>
                      </start>
                    </testcontainers>
                  </actions>
                </test>
                """;

        assertSingleClientDependency(analyzer.scanDependencies(code), POSTGRESQL_DRIVER, MANAGED_VERSION);
        assertSingleClientDependency(analyzer.scanDependencies("<!-- deps: org.postgresql:postgresql:42.7.1 -->\n" + code), POSTGRESQL_DRIVER, "42\\.7\\.1");
    }

    @Test
    public void shouldNotAddDriverWithoutPostgreSQLContainer() {
        XmlCodeAnalyzer analyzer = new XmlCodeAnalyzer();

        String code = """
                <test name="OrdersTest" xmlns="http://citrusframework.org/schema/xml/testcase">
                  <actions>
                    <testcontainers>
                      <start>
                        <container name="postgresql" image="postgresql:17"/>
                      </start>
                    </testcontainers>
                  </actions>
                </test>
                """;

        Assertions.assertTrue(analyzer.scanDependencies(code).isEmpty());
    }
}
