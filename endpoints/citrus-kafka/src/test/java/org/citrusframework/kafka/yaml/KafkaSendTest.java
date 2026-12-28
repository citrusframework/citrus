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

package org.citrusframework.kafka.yaml;

import java.util.List;

import org.citrusframework.TestActor;
import org.citrusframework.actions.SendMessageAction;
import org.citrusframework.message.DefaultMessageQueue;
import org.citrusframework.message.MessageQueue;
import org.citrusframework.validation.builder.DefaultMessageBuilder;
import org.citrusframework.yaml.YamlTestLoader;
import org.citrusframework.yaml.actions.Message;
import org.citrusframework.yaml.actions.YamlTestActionBuilder;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import static org.citrusframework.endpoint.direct.DirectEndpoints.direct;

public class KafkaSendTest extends AbstractYamlActionTest {

    @Test
    public void shouldResolveKafkaYamlBuilder() {
        Assertions.assertEquals(Kafka.class, YamlTestActionBuilder.lookup("kafka").orElseThrow().getClass());
    }

    @Test
    public void shouldSetKafkaRecordKey() {
        Kafka kafka = new Kafka();
        Kafka.Send send = newSend();
        send.setKey("order-123");
        kafka.setSend(send);

        SendMessageAction action = (SendMessageAction) kafka.build();
        DefaultMessageBuilder messageBuilder = (DefaultMessageBuilder) action.getMessageBuilder();

        Assertions.assertEquals("order-123", messageBuilder.buildMessageHeaders(context).get("citrus_kafka_messageKey"));
        Assertions.assertEquals("kafkaProducer", action.getEndpointUri());
    }

    @Test
    public void shouldApplyKeyOverConflictingHeader() {
        Kafka kafka = new Kafka();
        Kafka.Send send = newSend();
        send.setKey("order-123");

        Message.Header header = new Message.Header();
        header.setName("citrus_kafka_messageKey");
        header.setValue("wrong-key");
        send.setHeaders(List.of(header));

        kafka.setSend(send);

        SendMessageAction action = (SendMessageAction) kafka.build();
        DefaultMessageBuilder messageBuilder = (DefaultMessageBuilder) action.getMessageBuilder();

        Assertions.assertEquals("order-123", messageBuilder.buildMessageHeaders(context).get("citrus_kafka_messageKey"));
    }

    @Test
    public void shouldResolveKafkaSendActor() {
        TestActor actor = new TestActor("myActor");
        context.getReferenceResolver().bind("myActor", actor);

        Kafka kafka = new Kafka();
        kafka.setReferenceResolver(context.getReferenceResolver());
        Kafka.Send send = newSend();
        send.setActor("myActor");
        kafka.setSend(send);

        SendMessageAction action = (SendMessageAction) kafka.build();

        Assertions.assertEquals(actor, action.getActor());
    }

    @Test
    public void shouldNotInjectKeyWhenUnset() {
        Kafka kafka = new Kafka();
        kafka.setSend(newSend());

        SendMessageAction action = (SendMessageAction) kafka.build();
        DefaultMessageBuilder messageBuilder = (DefaultMessageBuilder) action.getMessageBuilder();

        Assertions.assertFalse(messageBuilder.buildMessageHeaders(context).containsKey("citrus_kafka_messageKey"));
    }

    @Test
    public void shouldLoadKafkaSend() {
        YamlTestLoader testLoader = createTestLoader("classpath:org/citrusframework/kafka/yaml/kafka-send.citrus.it.yaml");
        MessageQueue kafkaQueue = new DefaultMessageQueue("kafkaQueue");
        context.getReferenceResolver().bind("kafkaProducer", direct().asynchronous().queue(kafkaQueue).build());

        testLoader.load();

        SendMessageAction action = (SendMessageAction) testLoader.getTestCase().getTestAction(0);
        DefaultMessageBuilder messageBuilder = (DefaultMessageBuilder) action.getMessageBuilder();

        Assertions.assertEquals("order-123", messageBuilder.buildMessageHeaders(context).get("citrus_kafka_messageKey"));
        Assertions.assertEquals("kafkaProducer", action.getEndpointUri());
        Assertions.assertEquals("order-123", kafkaQueue.receive().getHeader("citrus_kafka_messageKey"));
    }

    private Kafka.Send newSend() {
        Kafka.Send send = new Kafka.Send();
        send.setEndpoint("kafkaProducer");
        Message.Body body = new Message.Body();
        body.setData("{\"id\":\"order-123\"}");
        send.setBody(body);
        return send;
    }
}
