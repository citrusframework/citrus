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

package org.citrusframework.jmx.endpoint;

import org.citrusframework.jmx.client.JmxClient;
import org.citrusframework.jmx.server.JmxServer;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class JmxEndpointAddressTest {

    @Test
    void knowsServerUrlOfClient() {
        JmxClient client = new JmxClient();
        client.getEndpointConfiguration().setPort(2099);
        client.getEndpointConfiguration().setBinding("orders");
        assertThat(client.getEndpointAddress()).isEqualTo("service:jmx:rmi:///jndi/rmi://localhost:2099/orders");

        client.getEndpointConfiguration().setServerUrl("platform");
        assertThat(client.getEndpointAddress()).isEqualTo("platform");
    }

    @Test
    void knowsServerUrlOfServer() {
        JmxServer server = new JmxServer();
        server.getEndpointConfiguration().setServerUrl("service:jmx:rmi:///jndi/rmi://localhost:2099/orders");

        assertThat(server.getEndpointAddress()).isEqualTo("service:jmx:rmi:///jndi/rmi://localhost:2099/orders");
    }

    @Test
    void doesNotKnowServerUrlWithoutPort() {
        JmxClient client = new JmxClient();
        client.getEndpointConfiguration().setPort(0);
        assertThat(client.getEndpointAddress()).isNull();

        JmxServer server = new JmxServer();
        server.getEndpointConfiguration().setPort(0);
        assertThat(server.getEndpointAddress()).isNull();
    }
}
