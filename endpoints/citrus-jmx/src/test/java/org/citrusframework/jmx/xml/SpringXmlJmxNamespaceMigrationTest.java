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

package org.citrusframework.jmx.xml;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Pattern;

import org.citrusframework.TestAction;
import org.citrusframework.TestCase;
import org.citrusframework.actions.ReceiveMessageAction;
import org.citrusframework.actions.SendMessageAction;
import org.citrusframework.jmx.client.JmxClient;
import org.citrusframework.jmx.config.handler.CitrusJmxConfigNamespaceHandler;
import org.citrusframework.jmx.config.handler.CitrusJmxTestcaseNamespaceHandler;
import org.citrusframework.jmx.config.xml.JmxClientParser;
import org.citrusframework.jmx.config.xml.JmxServerParser;
import org.citrusframework.jmx.mbean.HelloBean;
import org.citrusframework.jmx.server.JmxServer;
import org.citrusframework.xml.migration.SpringXmlTestMigration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.support.GenericXmlApplicationContext;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Migrates a legacy JMX Spring XML test with the namespace migration tool from #2219 and loads the result
 * with citrus-spring-xml. Execution needs a live JMX/MBean server, so this test verifies the migrated test case
 * loading and the wiring and state of the built actions instead. The fixture covers every element and attribute of
 * the JMX message payload schema (citrus-jmx-message.xsd) used by the legacy JMX test case namespace.
 */
class SpringXmlJmxNamespaceMigrationTest {

    @Test
    void shouldLoadMigratedTestCaseWithCitrusSpringXml() throws Exception {
        String legacy = new ClassPathResource("org/citrusframework/jmx/xml/LegacyJmxSpring.xml").getContentAsString(StandardCharsets.UTF_8);

        String migrated = new SpringXmlTestMigration().migrateTest(legacy, SpringXmlTestMigration.Mode.NAMESPACE);

        assertThat(SpringXmlTestMigration.getWarnings(migrated)).isEmpty();
        assertThat(migrated).contains("http://citrusframework.org/schema/xml/testcase");
        assertThat(migrated).doesNotContain("<jmx:");
        assertThat(countOccurrences(migrated, "<send ")).isEqualTo(4);
        assertThat(countOccurrences(migrated, "<receive ")).isEqualTo(2);
        assertThat(countOccurrences(migrated, "<mbean-invocation")).isEqualTo(4);
        assertThat(countOccurrences(migrated, "<mbean>")).isEqualTo(3);
        assertThat(countOccurrences(migrated, "<mbean-result")).isEqualTo(2);
        assertThat(countOccurrences(migrated, "<object ")).isEqualTo(2);
        assertThat(countOccurrences(migrated, "<objectDomain>")).isEqualTo(1);
        assertThat(countOccurrences(migrated, "<objectName>")).isEqualTo(1);
        assertThat(countOccurrences(migrated, "<objectKey>")).isEqualTo(1);
        assertThat(countOccurrences(migrated, "<objectValue>")).isEqualTo(1);
        assertThat(countOccurrences(migrated, "<attribute")).isEqualTo(3);
        assertThat(countOccurrences(migrated, "<operation ")).isEqualTo(1);
        assertThat(countOccurrences(migrated, "<param ")).isEqualTo(2);
        assertThat(migrated)
                .contains("Read Verbose attribute")
                .contains("java.lang:type=Memory")
                .contains("name=\"Verbose\"")
                .contains("type=\"java.lang.Boolean\"")
                .contains("value=\"false\"")
                .contains("value=\"true\"")
                .contains("org.citrusframework.jmx.mbean")
                .contains("type=HelloBean")
                .contains("name=\"sayHello\"")
                .contains("value=\"Hello JMX!\"")
                .contains("ref=\"jmxMessage\"")
                .contains("name=\"HeapMemoryUsage\"")
                .contains("inner-path=\"used\"")
                .contains("ref=\"memoryAttribute\"")
                .contains("ref=\"expectedResult\"")
                .contains("citrus-jmx:client")
                .contains("citrus-jmx:server");

        try (GenericXmlApplicationContext context = new GenericXmlApplicationContext(new ByteArrayResource(migrated.getBytes(StandardCharsets.UTF_8)))) {
            JmxClient jmxClient = context.getBean("jmxClient", JmxClient.class);
            assertThat(jmxClient.getEndpointConfiguration().getServerUrl()).isEqualTo("platform");

            JmxServer jmxServer = context.getBean("jmxServer", JmxServer.class);
            assertThat(jmxServer.getEndpointConfiguration().getServerUrl()).isEqualTo("platform");
            assertThat(jmxServer.getMbeans()).hasSize(1);
            assertThat(jmxServer.getMbeans().get(0).getType()).isEqualTo(HelloBean.class);

            TestCase testCase = context.getBean("LegacyJmxSpringXmlTest", TestCase.class);
            List<TestAction> actions = testCase.getActions();

            assertThat(actions).hasSize(6);

            SendMessageAction readAttribute = assertSend(actions.get(0), jmxClient);
            assertThat(readAttribute.getDescription()).isEqualTo("Read Verbose attribute");
            assertThat(readAttribute.isForkMode()).isTrue();
            assertThat(readAttribute.getMessageBuilder()).isNotNull();

            ReceiveMessageAction receiveResult = assertReceive(actions.get(1), jmxClient);
            assertThat(receiveResult.getMessageBuilder()).isNotNull();

            SendMessageAction writeAttribute = assertSend(actions.get(2), jmxClient);
            assertThat(writeAttribute.isForkMode()).isFalse();

            assertSend(actions.get(3), jmxClient);
            assertSend(actions.get(4), jmxClient);
            assertReceive(actions.get(5), jmxClient);
        }
    }

    @ParameterizedTest
    @ValueSource(classes = {
            CitrusJmxTestcaseNamespaceHandler.class
    })
    @SuppressWarnings("deprecation")
    void shouldMarkTestCaseNamespaceHandlerAsDeprecated(Class<?> handlerClass) {
        Deprecated deprecated = handlerClass.getAnnotation(Deprecated.class);

        assertThat(deprecated).as(handlerClass.getName()).isNotNull();
        assertThat(deprecated.since()).isEqualTo("5.3.0");
    }

    @ParameterizedTest
    @ValueSource(classes = {
            CitrusJmxConfigNamespaceHandler.class,
            JmxClientParser.class,
            JmxServerParser.class
    })
    void shouldNotMarkConfigNamespaceHandlerAndParsersAsDeprecated(Class<?> parserClass) {
        assertThat(parserClass.getAnnotation(Deprecated.class)).as(parserClass.getName()).isNull();
    }

    private static SendMessageAction assertSend(TestAction action, JmxClient jmxClient) {
        assertThat(action).isInstanceOf(SendMessageAction.class);
        assertThat(action.getName()).isEqualTo("send");
        assertThat(((SendMessageAction) action).getEndpoint()).isSameAs(jmxClient);
        return (SendMessageAction) action;
    }

    private static ReceiveMessageAction assertReceive(TestAction action, JmxClient jmxClient) {
        assertThat(action).isInstanceOf(ReceiveMessageAction.class);
        assertThat(action.getName()).isEqualTo("receive");
        assertThat(((ReceiveMessageAction) action).getEndpoint()).isSameAs(jmxClient);
        return (ReceiveMessageAction) action;
    }

    private static int countOccurrences(String text, String substring) {
        return text.split(Pattern.quote(substring), -1).length - 1;
    }
}
