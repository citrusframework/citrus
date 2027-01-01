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

package org.citrusframework.rmi.endpoint;

import java.rmi.registry.Registry;

import org.citrusframework.rmi.client.RmiClient;
import org.citrusframework.rmi.server.RmiServer;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

class RmiEndpointAddressTest {

    @Test
    void knowsUrlOfClient() {
        RmiClient client = new RmiClient();
        client.getEndpointConfiguration().setBinding("orders");
        // the registry is located on this machine
        assertThat(client.getEndpointAddress()).isEqualTo("rmi://localhost:1099/orders");

        client.getEndpointConfiguration().setHost("example.org");
        assertThat(client.getEndpointAddress()).isEqualTo("rmi://example.org:1099/orders");

        client.getEndpointConfiguration().setBinding(null);
        assertThat(client.getEndpointAddress()).isEqualTo("rmi://example.org:1099");
    }

    @Test
    void doesNotKnowUrlOfCustomRegistry() {
        Registry registry = mock(Registry.class);
        RmiClient client = new RmiClient();
        client.getEndpointConfiguration().setHost("example.org");
        client.getEndpointConfiguration().setRegistry(registry);

        assertThat(client.getEndpointAddress()).isNull();
        verifyNoInteractions(registry);
    }

    @Test
    void knowsUrlAfterRegistryWasLocated() throws Exception {
        RmiClient client = new RmiClient();
        client.getEndpointConfiguration().setHost("localhost");
        // creates only a local stub
        assertThat(client.getEndpointConfiguration().getRegistry()).isNotNull();

        assertThat(client.getEndpointAddress()).isEqualTo("rmi://localhost:1099");
    }

    @Test
    void doesNotKnowUrlOfServerThatBindsToCustomRegistry() {
        RmiServer server = new RmiServer();
        server.setCreateRegistry(true);
        server.getEndpointConfiguration().setBinding("orders");
        server.getEndpointConfiguration().setRegistry(mock(Registry.class));

        assertThat(server.getEndpointAddress()).isNull();
    }

    @Test
    void knowsUrlOfServer() {
        RmiServer server = new RmiServer();
        server.getEndpointConfiguration().setPort(2099);
        server.getEndpointConfiguration().setBinding("orders");
        assertThat(server.getEndpointAddress()).isEqualTo("rmi://localhost:2099/orders");

        server.getEndpointConfiguration().setHost("example.org");
        assertThat(server.getEndpointAddress()).isEqualTo("rmi://example.org:2099/orders");
    }
}
