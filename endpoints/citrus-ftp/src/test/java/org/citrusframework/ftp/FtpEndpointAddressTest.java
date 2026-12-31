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

package org.citrusframework.ftp;

import org.citrusframework.ftp.client.FtpClient;
import org.citrusframework.ftp.client.ScpClient;
import org.citrusframework.ftp.client.SftpClient;
import org.citrusframework.ftp.server.FtpServer;
import org.citrusframework.ftp.server.SftpServer;
import org.apache.commons.net.ftp.FTPClient;
import org.apache.ftpserver.listener.ListenerFactory;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FtpEndpointAddressTest {

    @Test
    void knowsHostAndPortOfClient() {
        assertThat(address(new FtpClient())).isEqualTo("ftp://example.org:2221");
        assertThat(address(new SftpClient())).isEqualTo("sftp://example.org:2221");
        assertThat(address(new ScpClient())).isEqualTo("scp://example.org:2221");
    }

    @Test
    void knowsPortOfFtpServer() {
        FtpServer server = new FtpServer();
        server.getEndpointConfiguration().setPort(2221);
        assertThat(server.getEndpointAddress()).isEqualTo("ftp://localhost:2221");

        server.setListenerFactory(new ListenerFactory());
        assertThat(server.getEndpointAddress()).isEqualTo("ftp://localhost:2221");

        server.getEndpointConfiguration().setPort(0);
        assertThat(server.getEndpointAddress()).isNull();
    }

    @Test
    void doesNotKnowAddressOfCustomFtpServer() {
        FtpServer server = new FtpServer();
        server.setFtpServer(mock(org.apache.ftpserver.FtpServer.class));
        assertThat(server.getEndpointAddress()).isNull();

        server.setFtpServer(null);
        assertThat(server.getEndpointAddress()).isNotNull();

        ListenerFactory listenerFactory = new ListenerFactory();
        listenerFactory.setServerAddress("192.0.2.1");
        server.setListenerFactory(listenerFactory);
        assertThat(server.getEndpointAddress()).isNull();
    }

    @Test
    void knowsPortOfSftpServer() {
        SftpServer server = new SftpServer();
        server.setPort(2222);
        assertThat(server.getEndpointAddress()).isEqualTo("sftp://localhost:2222");

        server.setPort(0);
        assertThat(server.getEndpointAddress()).isNull();
    }

    @Test
    void knowsBoundPortOfSftpServerWithDynamicPort() {
        SftpServer server = new SftpServer();
        server.setUser("user");
        server.setPassword("password");
        server.setPort(0);

        assertThat(server.getEndpointAddress()).isNull();
        server.start();
        try {
            assertThat(server.getEndpointAddress()).matches("sftp://localhost:\\d+");
        } finally {
            server.stop();
        }
    }

    @Test
    void doesNotKnowAddressOfConnectedCustomClient() {
        FTPClient connected = mock(FTPClient.class);
        when(connected.isConnected()).thenReturn(true);
        FtpClient client = new FtpClient();
        client.setFtpClient(connected);
        assertThat(client.getEndpointAddress()).isNull();

        // connects to the configured host
        client.setFtpClient(new FTPClient());
        assertThat(client.getEndpointAddress()).isEqualTo("ftp://localhost:22222");
    }

    private static String address(FtpClient client) {
        client.getEndpointConfiguration().setHost("example.org");
        client.getEndpointConfiguration().setPort(2221);
        return client.getEndpointAddress();
    }
}
