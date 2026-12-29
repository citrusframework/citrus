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

import org.citrusframework.TestActor;
import org.citrusframework.actions.SendMessageAction;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.message.DefaultMessageQueue;
import org.citrusframework.message.MessageQueue;
import org.citrusframework.validation.builder.DefaultMessageBuilder;
import org.citrusframework.variable.dictionary.DataDictionary;
import org.citrusframework.xml.actions.Message;
import org.citrusframework.xml.actions.XmlTestActionBuilder;
import org.citrusframework.xml.XmlTestLoader;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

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
    public void shouldResolveSendActor() {
        TestActor actor = new TestActor("sendActor");
        context.getReferenceResolver().bind("sendActor", actor);

        Kafka kafka = new Kafka();
        kafka.setReferenceResolver(context.getReferenceResolver());
        Kafka.Send send = newSend();
        send.setActor("sendActor");
        kafka.setSend(send);

        SendMessageAction action = kafka.build();

        Assertions.assertEquals(actor, action.getActor());
    }

    @Test
    public void shouldPreferOuterActorOverSendActor() {
        TestActor outerActor = new TestActor("outerActor");
        TestActor sendActor = new TestActor("sendActor");
        context.getReferenceResolver().bind("outerActor", outerActor);
        context.getReferenceResolver().bind("sendActor", sendActor);

        Kafka kafka = new Kafka();
        kafka.setReferenceResolver(context.getReferenceResolver());
        kafka.setActor("outerActor");
        Kafka.Send send = newSend();
        send.setActor("sendActor");
        kafka.setSend(send);

        SendMessageAction action = kafka.build();

        Assertions.assertEquals(outerActor, action.getActor());
    }

    @Test
    public void shouldPreferOuterDescriptionOverSendDescription() {
        Kafka kafka = new Kafka();
        kafka.setDescription("outer description");
        Kafka.Send send = newSend();
        send.setDescription("send description");
        kafka.setSend(send);

        SendMessageAction action = kafka.build();

        Assertions.assertEquals("outer description", action.getDescription());
    }

    @Test
    public void shouldUseSendDescriptionWhenOuterDescriptionUnset() {
        Kafka kafka = new Kafka();
        Kafka.Send send = newSend();
        send.setDescription("send description");
        kafka.setSend(send);

        SendMessageAction action = kafka.build();

        Assertions.assertEquals("send description", action.getDescription());
    }

    @Test
    public void shouldResolveDataDictionaryReference() {
        DataDictionary<?> dictionary = Mockito.mock(DataDictionary.class);
        context.getReferenceResolver().bind("myDictionary", dictionary);

        Kafka kafka = new Kafka();
        kafka.setReferenceResolver(context.getReferenceResolver());
        Kafka.Send send = newSend();
        Message message = new Message();
        message.setDataDictionary("myDictionary");
        send.setMessage(message);
        kafka.setSend(send);

        SendMessageAction action = kafka.build();

        Assertions.assertEquals(dictionary, action.getDataDictionary());
    }

    @Test
    public void shouldApplyForkExtractAndSchemaSettings() {
        Kafka kafka = new Kafka();
        Kafka.Send send = newSend();
        send.setFork(true);

        Message.Extract extract = new Message.Extract();
        Message.Extract.Header header = new Message.Extract.Header();
        header.setName("operation");
        header.setVariable("operation");
        extract.getHeaders().add(header);
        send.setExtract(extract);

        Message message = new Message();
        message.setSchemaValidation(true);
        message.setSchema("mySchema");
        message.setSchemaRepository("mySchemaRepository");
        send.setMessage(message);
        kafka.setSend(send);

        SendMessageAction action = kafka.build();

        Assertions.assertTrue(action.isForkMode());
        Assertions.assertEquals(1, action.getVariableExtractors().size());
        Assertions.assertTrue(action.isSchemaValidation());
        Assertions.assertEquals("mySchema", action.getSchema());
        Assertions.assertEquals("mySchemaRepository", action.getSchemaRepository());
    }

    @Test
    public void shouldThrowCitrusRuntimeExceptionWhenSendIsMissing() {
        Kafka kafka = new Kafka();

        CitrusRuntimeException exception = Assertions.assertThrows(CitrusRuntimeException.class, kafka::build);
        Assertions.assertEquals("Missing Kafka send operation", exception.getMessage());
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

    private Kafka.Send newSend() {
        Kafka.Send send = new Kafka.Send();
        send.setMessage(new Message());
        send.setEndpoint("kafkaProducer");
        return send;
    }
}
