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

package org.citrusframework.websocket.endpoint;

import org.citrusframework.endpoint.AddressableEndpoint;
import org.citrusframework.websocket.client.WebSocketClient;
import org.citrusframework.websocket.server.WebSocketServer;
import org.citrusframework.websocket.server.WebSocketServerEndpointConfiguration;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class WebSocketEndpointAddressTest {

    @Test
    void knowsUrlOfClient() {
        WebSocketClient client = new WebSocketClient();
        assertThat(client.getEndpointAddress()).isNull();

        client.getEndpointConfiguration().setEndpointUri("ws://localhost:8080/orders");
        assertThat(client.getEndpointAddress()).isEqualTo("ws://localhost:8080/orders");
    }

    @Test
    void endpointOfServerKnowsOnlyItsPath() {
        assertThat(new WebSocketEndpoint(new WebSocketServerEndpointConfiguration())).isNotInstanceOf(AddressableEndpoint.class);
        assertThat(new WebSocketServer().getEndpointAddress()).isEqualTo("http://localhost:8080");
    }
}
