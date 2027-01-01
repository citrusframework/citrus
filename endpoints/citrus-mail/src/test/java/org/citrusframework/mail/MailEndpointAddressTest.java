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

package org.citrusframework.mail;

import org.citrusframework.mail.client.MailClient;
import org.citrusframework.mail.server.MailServer;
import com.icegreen.greenmail.util.GreenMail;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class MailEndpointAddressTest {

    @Test
    void knowsHostOfClient() {
        MailClient client = new MailClient();
        assertThat(client.getEndpointAddress()).isNull();

        client.getEndpointConfiguration().setHost("example.org");
        assertThat(client.getEndpointAddress()).isEqualTo("smtp://example.org");

        client.getEndpointConfiguration().setProtocol("smtps");
        client.getEndpointConfiguration().setPort(465);
        client.initialize();
        assertThat(client.getEndpointAddress()).isEqualTo("smtps://example.org:465");
    }

    @Test
    void knowsPortOfServer() {
        MailServer server = new MailServer();
        server.setPort(2525);
        assertThat(server.getEndpointAddress()).isEqualTo("smtp://localhost:2525");

        server.setPort(0);
        assertThat(server.getEndpointAddress()).isNull();
    }

    @Test
    void knowsBoundPortOfServerWithDynamicPort() {
        MailServer server = new MailServer();
        server.setPort(0);

        assertThat(server.getEndpointAddress()).isNull();
        server.start();
        try {
            assertThat(server.getEndpointAddress()).matches("smtp://localhost:\\d+");
        } finally {
            server.stop();
        }
    }

    @Test
    void doesNotKnowPortOfCustomServer() {
        MailServer server = new MailServer();
        server.setSmtpServer(mock(GreenMail.class));

        assertThat(server.getEndpointAddress()).isNull();
    }

    @Test
    void reportsThePortThatClientUses() {
        // a client that was created by its URI is not initialized
        MailClient client = new MailClient();
        client.getEndpointConfiguration().setHost("example.org");
        client.getEndpointConfiguration().setPort(2525);
        String usedPort = client.getEndpointConfiguration().getJavaMailProperties().getProperty("mail.smtp.port");
        assertThat(client.getEndpointAddress()).isEqualTo("smtp://example.org:" + usedPort);

        client.initialize();
        assertThat(client.getEndpointAddress()).isEqualTo("smtp://example.org:2525");
    }

    @Test
    void knowsHostInMailProperties() {
        MailClient client = new MailClient();
        client.getEndpointConfiguration().getJavaMailProperties().setProperty("mail.smtp.host", "example.org");

        assertThat(client.getEndpointAddress()).isEqualTo("smtp://example.org");
    }
}
