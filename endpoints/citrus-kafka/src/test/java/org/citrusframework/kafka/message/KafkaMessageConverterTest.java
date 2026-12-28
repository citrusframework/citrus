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

package org.citrusframework.kafka.message;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.citrusframework.context.TestContext;
import org.citrusframework.kafka.endpoint.KafkaEndpointConfiguration;
import org.citrusframework.message.DefaultMessage;
import org.citrusframework.message.Message;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class KafkaMessageConverterTest {

    private final KafkaMessageConverter converter = new KafkaMessageConverter();
    private final KafkaEndpointConfiguration configuration = new KafkaEndpointConfiguration();
    private final TestContext context = new TestContext();

    @Test
    public void shouldConvertOutboundMessageKey() {
        configuration.setTopic("orders");

        ProducerRecord<Object, Object> record = converter.convertOutbound(
                new KafkaMessage("payload").messageKey("order-123"),
                configuration,
                context);

        assertThat(record.key()).isEqualTo("order-123");
        assertThat(record.headers().headers(KafkaMessageHeaders.MESSAGE_KEY)).isEmpty();
    }

    @Test
    public void shouldConvertPlainMessageWithMessageKeyHeader() {
        configuration.setTopic("orders");
        Message message = new DefaultMessage("payload")
                .setHeader(KafkaMessageHeaders.MESSAGE_KEY, "order-456");

        ProducerRecord<Object, Object> record = converter.convertOutbound(message, configuration, context);

        assertThat(record.key()).isEqualTo("order-456");
    }

    @Test
    public void shouldConvertInboundMessageKey() {
        ConsumerRecord<Object, Object> consumerRecord = new ConsumerRecord<>("orders", 0, 0L, "order-123", "payload");

        Message converted = converter.convertInbound(consumerRecord, configuration, context);

        assertThat(((KafkaMessage) converted).getMessageKey()).isEqualTo("order-123");
    }
}
