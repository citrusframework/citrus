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

import org.citrusframework.actions.SendMessageAction;
import org.citrusframework.message.DefaultMessageQueue;
import org.citrusframework.message.MessageQueue;
import org.citrusframework.validation.builder.DefaultMessageBuilder;
import org.citrusframework.xml.actions.Message;
import org.citrusframework.xml.actions.XmlTestActionBuilder;
import org.citrusframework.xml.XmlTestLoader;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import static org.citrusframework.endpoint.direct.DirectEndpoints.direct;

public class KafkaSendTest extends AbstractXmlActionTest {

    @Test
    public void shouldResolveKafkaXmlBuilder() {
        Assertions.assertEquals(Kafka.class,
                XmlTestActionBuilder.lookup("kafka", "http://citrusframework.org/schema/xml/testcase")
                        .orElseThrow().getClass());
    }

    @Test
    public void shouldSetKafkaRecordKey() {
        Kafka kafka = new Kafka();
        Kafka.Send send = new Kafka.Send();
        Message message = new Message();
        send.setMessage(message);
        send.setEndpoint("kafkaProducer");
        send.setKey("order-123");
        kafka.setSend(send);

        SendMessageAction action = kafka.build();
        DefaultMessageBuilder messageBuilder = (DefaultMessageBuilder) action.getMessageBuilder();

        Assertions.assertEquals("order-123", messageBuilder.buildMessageHeaders(context).get("citrus_kafka_messageKey"));
    }

    @Test
    public void shouldApplyKeyOverConflictingHeader() {
        Kafka kafka = new Kafka();
        Kafka.Send send = new Kafka.Send();
        Message message = new Message();
        Message.Headers headers = new Message.Headers();
        Message.Headers.Header header = new Message.Headers.Header();
        header.setName("citrus_kafka_messageKey");
        header.setValue("wrong-key");
        headers.getHeaders().add(header);
        message.setHeaders(headers);
        send.setMessage(message);
        send.setEndpoint("kafkaProducer");
        send.setKey("order-123");

        // Call setSend after setKey to prove setter order does not matter.
        kafka.setSend(send);

        SendMessageAction action = kafka.build();
        DefaultMessageBuilder messageBuilder = (DefaultMessageBuilder) action.getMessageBuilder();

        Assertions.assertEquals("order-123", messageBuilder.buildMessageHeaders(context).get("citrus_kafka_messageKey"));
    }

    @Test
    public void shouldNotInjectKeyWhenUnset() {
        Kafka kafka = new Kafka();
        Kafka.Send send = new Kafka.Send();
        Message message = new Message();
        send.setMessage(message);
        send.setEndpoint("kafkaProducer");
        kafka.setSend(send);

        SendMessageAction action = kafka.build();
        DefaultMessageBuilder messageBuilder = (DefaultMessageBuilder) action.getMessageBuilder();

        Assertions.assertFalse(messageBuilder.buildMessageHeaders(context).containsKey("citrus_kafka_messageKey"));
    }

    @Test
    public void shouldLoadKafkaSend() {
        XmlTestLoader testLoader = createTestLoader("classpath:org/citrusframework/kafka/xml/kafka-send.citrus.it.xml");

        MessageQueue kafkaQueue = new DefaultMessageQueue("kafkaQueue");
        context.getReferenceResolver().bind("kafkaProducer", direct().asynchronous().queue(kafkaQueue).build());

        testLoader.load();

        SendMessageAction action = (SendMessageAction) testLoader.getTestCase().getTestAction(0);
        DefaultMessageBuilder messageBuilder = (DefaultMessageBuilder) action.getMessageBuilder();

        Assertions.assertEquals("order-123", messageBuilder.buildMessageHeaders(context).get("citrus_kafka_messageKey"));
        Assertions.assertEquals("order-123", kafkaQueue.receive().getHeader("citrus_kafka_messageKey"));
    }
}
