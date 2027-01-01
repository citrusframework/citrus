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

package org.citrusframework.springintegration.channel;

import org.junit.jupiter.api.Test;
import org.springframework.integration.channel.QueueChannel;

import static org.assertj.core.api.Assertions.assertThat;

class ChannelEndpointAddressTest {

    @Test
    void knowsNameOfChannel() {
        ChannelEndpoint endpoint = new ChannelEndpoint();
        assertThat(endpoint.getEndpointAddress()).isNull();

        endpoint.getEndpointConfiguration().setChannelName("orders");
        assertThat(endpoint.getEndpointAddress()).isEqualTo("orders");
    }

    @Test
    void knowsChannelObjectOnlyByItsBeanName() {
        QueueChannel channel = new QueueChannel();
        ChannelEndpoint endpoint = new ChannelEndpoint();
        endpoint.getEndpointConfiguration().setChannel(channel);
        assertThat(endpoint.getEndpointAddress()).isNull();

        channel.setBeanName("invoices");
        assertThat(endpoint.getEndpointAddress()).isEqualTo("invoices");

        endpoint.getEndpointConfiguration().setChannel((message, timeout) -> true);
        assertThat(endpoint.getEndpointAddress()).isNull();
    }
}
