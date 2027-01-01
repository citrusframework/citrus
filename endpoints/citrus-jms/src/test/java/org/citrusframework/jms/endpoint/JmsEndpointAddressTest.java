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

package org.citrusframework.jms.endpoint;

import jakarta.jms.ConnectionFactory;
import jakarta.jms.Destination;
import jakarta.jms.JMSException;
import jakarta.jms.Queue;
import jakarta.jms.Topic;
import org.junit.jupiter.api.Test;
import org.springframework.jms.core.JmsTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class JmsEndpointAddressTest {

    private final JmsEndpoint endpoint = new JmsEndpoint();
    private final JmsEndpointConfiguration configuration = endpoint.getEndpointConfiguration();

    @Test
    void knowsDestinationNameWithoutConnection() {
        ConnectionFactory connectionFactory = mock(ConnectionFactory.class);
        configuration.setConnectionFactory(connectionFactory);
        assertThat(endpoint.getEndpointAddress()).isNull();

        configuration.setDestinationName("orders");
        assertThat(endpoint.getEndpointAddress()).isEqualTo("orders");
        verifyNoInteractions(connectionFactory);
    }

    @Test
    void doesNotCreateJmsTemplate() {
        // creating the template fails without a connection factory
        assertThat(endpoint.getEndpointAddress()).isNull();
    }

    @Test
    void knowsNameOfQueueAndTopic() throws JMSException {
        Queue queue = mock(Queue.class);
        when(queue.getQueueName()).thenReturn("orders");
        configuration.setDestination(queue);
        assertThat(endpoint.getEndpointAddress()).isEqualTo("orders");

        Topic topic = mock(Topic.class);
        when(topic.getTopicName()).thenReturn("news");
        configuration.setDestination(topic);
        assertThat(endpoint.getEndpointAddress()).isEqualTo("news");
    }

    @Test
    void doesNotKnowOtherDestinations() throws JMSException {
        configuration.setDestination(mock(Destination.class));
        assertThat(endpoint.getEndpointAddress()).isNull();

        Queue broken = mock(Queue.class);
        when(broken.getQueueName()).thenThrow(new JMSException("closed"));
        configuration.setDestination(broken);
        assertThat(endpoint.getEndpointAddress()).isNull();
    }

    @Test
    void knowsDefaultDestinationOfJmsTemplate() throws JMSException {
        JmsTemplate template = new JmsTemplate();
        configuration.setJmsTemplate(template);
        assertThat(endpoint.getEndpointAddress()).isNull();

        template.setDefaultDestinationName("orders");
        assertThat(endpoint.getEndpointAddress()).isEqualTo("orders");

        Queue queue = mock(Queue.class);
        when(queue.getQueueName()).thenReturn("invoices");
        template.setDefaultDestination(queue);
        assertThat(endpoint.getEndpointAddress()).isEqualTo("invoices");
    }
}
