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

package org.citrusframework.kafka.xml;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Pattern;

import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.ByteArrayDeserializer;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.apache.kafka.common.serialization.IntegerDeserializer;
import org.apache.kafka.common.serialization.IntegerSerializer;
import org.citrusframework.TestAction;
import org.citrusframework.TestCase;
import org.citrusframework.actions.ReceiveMessageAction;
import org.citrusframework.actions.SendMessageAction;
import org.citrusframework.kafka.config.handler.CitrusKafkaConfigNamespaceHandler;
import org.citrusframework.kafka.config.handler.CitrusKafkaTestcaseNamespaceHandler;
import org.citrusframework.kafka.config.xml.KafkaEmbeddedServerParser;
import org.citrusframework.kafka.config.xml.KafkaEndpointParser;
import org.citrusframework.kafka.embedded.EmbeddedKafkaServer;
import org.citrusframework.kafka.endpoint.KafkaEndpoint;
import org.citrusframework.kafka.message.KafkaMessageConverter;
import org.citrusframework.kafka.message.KafkaMessageHeaderMapper;
import org.citrusframework.xml.migration.SpringXmlTestMigration;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.GenericXmlApplicationContext;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Migrates a legacy Kafka Spring XML test with the namespace migration tool from #2219 and loads the result
 * with citrus-spring-xml. Executing the test case needs a running broker, so this test verifies the migrated test
 * case loading and the wiring and state of the built actions instead; execution stays covered by the Kafka
 * integration tests. The legacy fixture uses the core send/receive actions only: the Kafka testcase namespace
 * handler registers no parsers and its XSD defines no elements.
 */
class SpringXmlKafkaNamespaceMigrationTest {

    @Test
    void shouldLoadMigratedTestCaseWithCitrusSpringXml() throws Exception {
        String legacy = new ClassPathResource("org/citrusframework/kafka/xml/LegacyKafkaSpring.xml").getContentAsString(StandardCharsets.UTF_8);

        String migrated = new SpringXmlTestMigration().migrateTest(legacy, SpringXmlTestMigration.Mode.NAMESPACE);

        assertThat(SpringXmlTestMigration.getWarnings(migrated)).isEmpty();
        assertThat(migrated)
                .contains("http://citrusframework.org/schema/xml/testcase")
                .doesNotContain("http://www.citrusframework.org/schema/testcase");
        // The namespace migration retargets the core testcase namespace and drops the unused legacy kafka
        // testcase namespace declaration together with its schemaLocation pair, because the fixture uses no
        // kafka testcase elements.
        assertThat(migrated)
                .doesNotContain("xmlns:kafka=\"http://www.citrusframework.org/schema/kafka/testcase\"")
                .doesNotContain("http://www.citrusframework.org/schema/kafka/testcase http://www.citrusframework.org/schema/kafka/testcase/citrus-kafka-testcase.xsd")
                .doesNotContain("<kafka:");
        assertThat(countOccurrences(migrated, "<send ")).isEqualTo(2);
        assertThat(countOccurrences(migrated, "<receive ")).isEqualTo(2);
        assertThat(countOccurrences(migrated, "<HelloRequest")).isEqualTo(2);
        assertThat(migrated)
                .contains("Send Kafka message")
                .contains("Hello Kafka!")
                .contains("sayHello")
                .contains("citrus_kafka_messageKey")
                .contains("citrus_kafka_topic")
                .contains("<MessageId>42</MessageId>")
                .contains("<Text>Hello Citrus</Text>")
                .contains("citrus-kafka:endpoint")
                .contains("citrus-kafka:embedded-server");

        try (GenericXmlApplicationContext context = new GenericXmlApplicationContext(new ByteArrayResource(migrated.getBytes(StandardCharsets.UTF_8)))) {
            KafkaEndpoint kafkaEndpoint = context.getBean("kafkaEndpoint", KafkaEndpoint.class);
            assertThat(kafkaEndpoint.getEndpointConfiguration().getClientId()).isEqualTo("kafkaClient");
            assertThat(kafkaEndpoint.getEndpointConfiguration().getBootstrapServers()).isEqualTo("localhost:9092");
            assertThat(kafkaEndpoint.getEndpointConfiguration().getTopic()).isEqualTo("hello");
            assertThat(kafkaEndpoint.getEndpointConfiguration().getPartition()).isEqualTo(1);
            assertThat(kafkaEndpoint.getEndpointConfiguration().getConsumerGroup()).isEqualTo("citrus_group");
            assertThat(kafkaEndpoint.getEndpointConfiguration().getTimeout()).isEqualTo(10000L);
            assertThat(kafkaEndpoint.getEndpointConfiguration().isAutoCommit()).isFalse();
            assertThat(kafkaEndpoint.getEndpointConfiguration().getAutoCommitInterval()).isEqualTo(500);
            assertThat(kafkaEndpoint.getEndpointConfiguration().getOffsetReset()).isEqualTo("latest");
            assertThat(kafkaEndpoint.getEndpointConfiguration().useThreadSafeConsumer()).isTrue();
            assertThat(kafkaEndpoint.getEndpointConfiguration().getKeySerializer()).isEqualTo(IntegerSerializer.class);
            assertThat(kafkaEndpoint.getEndpointConfiguration().getValueSerializer()).isEqualTo(ByteArraySerializer.class);
            assertThat(kafkaEndpoint.getEndpointConfiguration().getKeyDeserializer()).isEqualTo(IntegerDeserializer.class);
            assertThat(kafkaEndpoint.getEndpointConfiguration().getValueDeserializer()).isEqualTo(ByteArrayDeserializer.class);
            assertThat(kafkaEndpoint.getEndpointConfiguration().getProducerProperties()).hasSize(1);
            assertThat(kafkaEndpoint.getEndpointConfiguration().getProducerProperties().get(ProducerConfig.MAX_REQUEST_SIZE_CONFIG)).isEqualTo(1024);
            assertThat(kafkaEndpoint.getEndpointConfiguration().getConsumerProperties()).hasSize(1);
            assertThat(kafkaEndpoint.getEndpointConfiguration().getConsumerProperties().get(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG)).isEqualTo(true);
            assertThat(kafkaEndpoint.getEndpointConfiguration().getMessageConverter())
                    .isSameAs(context.getBean("kafkaMessageConverter", KafkaMessageConverter.class));
            assertThat(kafkaEndpoint.getEndpointConfiguration().getHeaderMapper())
                    .isSameAs(context.getBean("kafkaHeaderMapper", KafkaMessageHeaderMapper.class));

            EmbeddedKafkaServer kafkaServer = context.getBean("kafkaServer", EmbeddedKafkaServer.class);
            assertThat(kafkaServer.getTopics()).isEqualTo("hello,foo");
            assertThat(kafkaServer.getPartitions()).isEqualTo(2);
            assertThat(kafkaServer.getKafkaServerPort()).isEqualTo(9091);
            assertThat(kafkaServer.getControllerPort()).isEqualTo(21181);
            assertThat(kafkaServer.getLogDirPath()).isEqualTo("/path/to/logs");
            assertThat(kafkaServer.isAutoDeleteLogs()).isFalse();
            assertThat(kafkaServer.getBrokerProperties()).containsEntry("broker.id", "1");

            TestCase testCase = context.getBean("LegacyKafkaSpringXmlTest", TestCase.class);
            List<TestAction> actions = testCase.getActions();

            assertThat(actions).hasSize(4);

            SendMessageAction sendKafkaMessage = assertSend(actions.get(0), kafkaEndpoint);
            assertThat(sendKafkaMessage.getDescription()).isEqualTo("Send Kafka message");
            assertThat(sendKafkaMessage.isForkMode()).isTrue();
            assertThat(sendKafkaMessage.getMessageBuilder()).isNotNull();

            ReceiveMessageAction receiveKafkaMessage = assertReceive(actions.get(1), kafkaEndpoint);
            assertThat(receiveKafkaMessage.getReceiveTimeout()).isEqualTo(5000L);
            assertThat(receiveKafkaMessage.getMessageBuilder()).isNotNull();

            SendMessageAction sendHelloRequest = assertSend(actions.get(2), kafkaEndpoint);
            assertThat(sendHelloRequest.isForkMode()).isFalse();
            assertThat(sendHelloRequest.getMessageBuilder()).isNotNull();

            ReceiveMessageAction receiveHelloRequest = assertReceive(actions.get(3), kafkaEndpoint);
            assertThat(receiveHelloRequest.getMessageBuilder()).isNotNull();
        }
    }

    @Test
    @SuppressWarnings("deprecation")
    void shouldMarkTestCaseNamespaceHandlerAsDeprecated() {
        Deprecated deprecated = CitrusKafkaTestcaseNamespaceHandler.class.getAnnotation(Deprecated.class);

        assertThat(deprecated).isNotNull();
        assertThat(deprecated.since()).isEqualTo("5.3.0");
    }

    @Test
    void shouldNotMarkConfigNamespaceHandlerAndParsersAsDeprecated() {
        assertThat(CitrusKafkaConfigNamespaceHandler.class.getAnnotation(Deprecated.class)).isNull();
        assertThat(KafkaEndpointParser.class.getAnnotation(Deprecated.class)).isNull();
        assertThat(KafkaEmbeddedServerParser.class.getAnnotation(Deprecated.class)).isNull();
    }

    private static SendMessageAction assertSend(TestAction action, KafkaEndpoint kafkaEndpoint) {
        assertThat(action).isInstanceOf(SendMessageAction.class);
        assertThat(action.getName()).isEqualTo("send");
        assertThat(((SendMessageAction) action).getEndpoint()).isSameAs(kafkaEndpoint);
        return (SendMessageAction) action;
    }

    private static ReceiveMessageAction assertReceive(TestAction action, KafkaEndpoint kafkaEndpoint) {
        assertThat(action).isInstanceOf(ReceiveMessageAction.class);
        assertThat(action.getName()).isEqualTo("receive");
        assertThat(((ReceiveMessageAction) action).getEndpoint()).isSameAs(kafkaEndpoint);
        return (ReceiveMessageAction) action;
    }

    private static int countOccurrences(String text, String substring) {
        return text.split(Pattern.quote(substring), -1).length - 1;
    }
}
