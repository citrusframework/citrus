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

package org.citrusframework.mail.client;

import com.icegreen.greenmail.util.GreenMail;
import com.icegreen.greenmail.util.ServerSetup;
import jakarta.mail.AuthenticationFailedException;
import jakarta.mail.NoSuchProviderException;
import jakarta.mail.internet.MimeMessage;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.junit.jupiter.AbstractUnitTest;
import org.citrusframework.mail.message.MailMessage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Properties;

/**
 * Sends mails to a local server that offers a plain SMTP port and a TLS port.
 */
public class MailClientProtocolTest extends AbstractUnitTest {

    /** The first TLS server in a JVM initializes the SSL context, which may exceed the 2s default on busy machines. */
    private static final long SERVER_STARTUP_TIMEOUT = 30000L;

    private GreenMail server;

    @BeforeEach
    public void startServer() {
        ServerSetup smtp = new ServerSetup(0, "localhost", "smtp");
        ServerSetup smtps = new ServerSetup(0, "localhost", "smtps");
        smtps.setServerStartupTimeout(SERVER_STARTUP_TIMEOUT);

        server = new GreenMail(new ServerSetup[] { smtp, smtps });
        server.getUserManager().setAuthRequired(false);
        server.start();
    }

    @AfterEach
    public void stopServer() {
        server.stop();
    }

    @Test
    public void shouldFailForUnsupportedProtocol() {
        MailClient client = smtpsClient(server.getSmtps().getPort())
                .protocol("invalid")
                .initialize()
                .build();

        CitrusRuntimeException exception = Assertions.assertThrows(CitrusRuntimeException.class, () -> send(client));
        Assertions.assertInstanceOf(NoSuchProviderException.class, exception.getCause());
        Assertions.assertEquals(0, server.getReceivedMessages().length);
    }

    @Test
    public void shouldSendWithTls() throws Exception {
        send(smtpsClient(server.getSmtps().getPort()).initialize().build());

        assertMailReceived();
    }

    @Test
    public void shouldSendWithTlsWhenNotInitialized() throws Exception {
        send(smtpsClient(server.getSmtps().getPort()).build());

        assertMailReceived();
    }

    @Test
    public void shouldNotFallBackToPlainSmtp() {
        MailClient client = smtpsClient(server.getSmtp().getPort()).initialize().build();

        Assertions.assertThrows(CitrusRuntimeException.class, () -> send(client));
        Assertions.assertEquals(0, server.getReceivedMessages().length);
    }

    @Test
    public void shouldAuthenticateWithTls() throws Exception {
        server.setUser("bar@citrusframework.org", "bar@citrusframework.org", "bar");
        server.setUser("foo@citrusframework.org", "foo", "secret");
        server.getUserManager().setAuthRequired(true);

        MailClient client = smtpsClient(server.getSmtps().getPort()).username("foo").password("wrong").initialize().build();
        CitrusRuntimeException exception = Assertions.assertThrows(CitrusRuntimeException.class, () -> send(client));
        Assertions.assertInstanceOf(AuthenticationFailedException.class, exception.getCause());

        send(smtpsClient(server.getSmtps().getPort()).username("foo").password("secret").initialize().build());

        assertMailReceived();
    }

    @Test
    public void shouldPreferTransportSetInMailProperties() throws Exception {
        MailClientBuilder builder = smtpsClient(server.getSmtp().getPort());
        Properties properties = builder.build().getEndpointConfiguration().getJavaMailProperties();
        properties.setProperty("mail.transport.protocol.rfc822", "smtp");
        properties.setProperty("mail.smtp.host", "localhost");
        properties.setProperty("mail.smtp.port", String.valueOf(server.getSmtp().getPort()));

        send(builder.initialize().build());

        assertMailReceived();
    }

    /**
     * Creates a client that trusts the self-signed certificate of the server. Protocol is set last on purpose.
     */
    private MailClientBuilder smtpsClient(int port) {
        Properties properties = new Properties();
        properties.setProperty("mail.smtps.ssl.trust", "*");
        properties.setProperty("mail.smtps.ssl.checkserveridentity", "false");
        properties.setProperty("mail.smtps.timeout", "5000");
        properties.setProperty("mail.smtp.timeout", "5000");

        return new MailClientBuilder()
                .javaMailProperties(properties)
                .host("localhost")
                .port(port)
                .protocol("smtps");
    }

    private void send(MailClient client) {
        client.send(MailMessage.request("foo@citrusframework.org", "bar@citrusframework.org", "Hello")
                .body("Hello from Citrus!"), context);
    }

    private void assertMailReceived() throws Exception {
        MimeMessage[] messages = server.getReceivedMessages();
        Assertions.assertEquals(1, messages.length);
        Assertions.assertEquals("Hello", messages[0].getSubject());
    }
}
