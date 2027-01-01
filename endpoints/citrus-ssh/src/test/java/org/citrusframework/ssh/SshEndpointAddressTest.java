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

package org.citrusframework.ssh;

import org.citrusframework.ssh.client.SshClient;
import org.citrusframework.ssh.server.SshServer;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SshEndpointAddressTest {

    @Test
    void knowsHostAndPortOfClient() {
        SshClient client = new SshClient();
        client.getEndpointConfiguration().setHost("example.org");
        client.getEndpointConfiguration().setPort(2222);

        assertThat(client.getEndpointAddress()).isEqualTo("ssh://example.org:2222");
    }

    @Test
    void knowsPortOfServer() {
        SshServer server = new SshServer();
        server.setPort(2222);
        assertThat(server.getEndpointAddress()).isEqualTo("ssh://localhost:2222");

        server.setPort(0);
        assertThat(server.getEndpointAddress()).isNull();
    }

    @Test
    void knowsBoundPortOfServerWithDynamicPort() {
        SshServer server = new SshServer();
        server.setUser("user");
        server.setPassword("password");
        server.setPort(0);

        assertThat(server.getEndpointAddress()).isNull();
        server.start();
        try {
            assertThat(server.getEndpointAddress()).matches("ssh://localhost:\\d+");
        } finally {
            server.stop();
        }
    }
}
