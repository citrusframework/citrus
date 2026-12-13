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

package org.citrusframework.jms.xml;

import java.nio.charset.StandardCharsets;

import jakarta.jms.Connection;
import jakarta.jms.ConnectionFactory;
import jakarta.jms.Destination;
import jakarta.jms.Message;
import jakarta.jms.MessageConsumer;
import jakarta.jms.Queue;
import jakarta.jms.Session;
import org.citrusframework.TestCase;
import org.citrusframework.base.endpoint.DefaultEndpointFactory;
import org.citrusframework.container.SequenceBeforeTest;
import org.citrusframework.context.TestContext;
import org.citrusframework.jms.actions.PurgeJmsQueuesAction;
import org.citrusframework.jms.config.handler.CitrusJmsTestcaseNamespaceHandler;
import org.citrusframework.jms.config.xml.PurgeJmsQueuesActionParser;
import org.citrusframework.spring.context.SpringBeanReferenceResolver;
import org.citrusframework.xml.migration.SpringXmlTestMigration;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.GenericXmlApplicationContext;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Migrates a legacy JMS Spring XML test with the namespace migration tool from #2219
 * and loads/executes the result with citrus-spring-xml.
 */
class SpringXmlJmsNamespaceMigrationTest {

    @Test
    void shouldLoadAndExecuteNamespaceMigratedJmsTest() throws Exception {
        String legacy = new ClassPathResource("org/citrusframework/jms/xml/LegacyJmsSpring.xml")
                .getContentAsString(StandardCharsets.UTF_8);

        String migrated = new SpringXmlTestMigration().migrateTest(legacy, SpringXmlTestMigration.Mode.NAMESPACE);

        assertThat(SpringXmlTestMigration.getWarnings(migrated)).isEmpty();
        assertThat(migrated).doesNotContain("MIGRATION WARNING")
                .doesNotContain("<jms:")
                .contains("<purge-jms-queues")
                .contains("http://citrusframework.org/schema/xml/testcase")
                .contains("http://citrusframework.org/schema/xml/testcase/citrus-testcase.xsd")
                .contains("connection-factory=\"connectionFactory\"")
                .contains("<queue name=\"JMS.Queue.1\"")
                .contains("<queue name=\"JMS.Queue.2\"")
                .contains("<queue ref=\"myQueue\"");
        assertThat(migrated.split("<purge-jms-queues", -1)).hasSize(3);

        try (var applicationContext = new GenericXmlApplicationContext(new ByteArrayResource(migrated.getBytes(StandardCharsets.UTF_8)))) {
            ConnectionFactory connectionFactory = applicationContext.getBean("connectionFactory", ConnectionFactory.class);
            Queue myQueue = applicationContext.getBean("myQueue", Queue.class);

            SequenceBeforeTest beforeTest = applicationContext.getBean("beforeTest", SequenceBeforeTest.class);
            assertThat(beforeTest.getActions()).singleElement().isInstanceOfSatisfying(PurgeJmsQueuesAction.class,
                    purge -> {
                        assertThat(purge.getName()).isEqualTo("purge-queue");
                        assertThat(purge.getQueueNames()).containsExactly("JMS.Queue.1", "JMS.Queue.2");
                        assertThat(purge.getConnectionFactory()).isSameAs(connectionFactory);
                        assertThat(purge.getQueues()).isEmpty();
                        assertThat(purge.getReceiveTimeout()).isEqualTo(100L);
                        assertThat(purge.getSleepTime()).isEqualTo(350L);
                    });

            TestCase testCase = applicationContext.getBean("LegacyJmsSpringXmlTest", TestCase.class);
            assertThat(testCase.getActions()).singleElement().isInstanceOfSatisfying(PurgeJmsQueuesAction.class,
                    purge -> {
                        assertThat(purge.getName()).isEqualTo("purge-queue");
                        assertThat(purge.getQueueNames()).containsExactly("JMS.Queue.1", "JMS.Queue.2");
                        assertThat(purge.getQueues()).containsExactly(myQueue);
                        assertThat(purge.getConnectionFactory()).isSameAs(connectionFactory);
                        assertThat(purge.getReceiveTimeout()).isEqualTo(100L);
                        assertThat(purge.getSleepTime()).isEqualTo(10L);
                    });

            Connection connection = mock(Connection.class);
            Session session = mock(Session.class);
            Queue queue = mock(Queue.class);
            MessageConsumer messageConsumer = mock(MessageConsumer.class);
            when(connectionFactory.createConnection()).thenReturn(connection);
            when(connection.createSession(anyBoolean(), anyInt())).thenReturn(session);
            when(session.createQueue(anyString())).thenReturn(queue);
            when(session.createConsumer(any(Destination.class))).thenReturn(messageConsumer);
            when(messageConsumer.receive(anyLong())).thenReturn(mock(Message.class)).thenReturn(null);

            TestContext context = new TestContext();
            context.setEndpointFactory(new DefaultEndpointFactory());
            context.setReferenceResolver(new SpringBeanReferenceResolver(applicationContext));
            assertThatCode(() -> {
                try {
                    beforeTest.getActions().get(0).execute(context);
                    testCase.execute(context);
                } finally {
                    testCase.finish(context);
                }
            }).doesNotThrowAnyException();

            verify(connectionFactory, times(2)).createConnection();
            verify(session, times(5)).createConsumer(any(Destination.class));
        }
    }

    @Test
    @SuppressWarnings("deprecation")
    void shouldMarkLegacyJmsSpringXmlParsersDeprecated() {
        String since = "5.3.0";

        Deprecated handlerDeprecated = CitrusJmsTestcaseNamespaceHandler.class.getAnnotation(Deprecated.class);
        assertThat(handlerDeprecated).isNotNull();
        assertThat(handlerDeprecated.since()).isEqualTo(since);

        Deprecated parserDeprecated = PurgeJmsQueuesActionParser.class.getAnnotation(Deprecated.class);
        assertThat(parserDeprecated).isNotNull();
        assertThat(parserDeprecated.since()).isEqualTo(since);
    }
}
