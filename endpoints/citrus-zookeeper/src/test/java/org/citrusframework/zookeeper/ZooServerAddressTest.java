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

package org.citrusframework.zookeeper;

import org.citrusframework.zookeeper.server.ZooServer;
import org.apache.zookeeper.server.ServerCnxnFactory;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

class ZooServerAddressTest {

    @Test
    void knowsPort() {
        ZooServer server = new ZooServer();
        server.setPort(21182);
        assertThat(server.getEndpointAddress()).isEqualTo("localhost:21182");

        server.setPort(0);
        assertThat(server.getEndpointAddress()).isNull();
    }

    @Test
    void doesNotKnowPortOfCustomServerFactory() {
        ServerCnxnFactory serverFactory = mock(ServerCnxnFactory.class);
        ZooServer server = new ZooServer();
        server.setServerFactory(serverFactory);

        assertThat(server.getEndpointAddress()).isNull();
        verifyNoInteractions(serverFactory);
    }
}
