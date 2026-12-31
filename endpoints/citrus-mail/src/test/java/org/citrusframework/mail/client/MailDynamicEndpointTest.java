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
import jakarta.mail.internet.MimeMessage;
import org.citrusframework.base.endpoint.DefaultEndpointFactory;
import org.citrusframework.endpoint.Endpoint;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.junit.jupiter.AbstractUnitTest;
import org.citrusframework.mail.message.MailMessage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Sends mails through clients created from an endpoint uri to a local server on a free port.
 */
public class MailDynamicEndpointTest extends AbstractUnitTest {

    private GreenMail server;

    @BeforeEach
    public void startServer() {
        server = new GreenMail(new ServerSetup(0, "localhost", "smtp"));
        server.getUserManager().setAuthRequired(false);
        server.start();
    }

    @AfterEach
    public void stopServer() {
        server.stop();
    }

    @Test
    public void shouldSendToPortInUri() throws Exception {
        send("mail:localhost:" + server.getSmtp().getPort());

        assertMailReceived();
    }

    @Test
    public void shouldSendToPortInUriParameter() throws Exception {
        send("smtp://localhost?port=" + server.getSmtp().getPort());

        assertMailReceived();
    }

    @Test
    public void shouldAuthenticateWithCredentialsInUri() throws Exception {
        server.setUser("bar@citrusframework.org", "bar@citrusframework.org", "bar");
        server.setUser("foo@citrusframework.org", "foo", "secret");
        server.getUserManager().setAuthRequired(true);

        String endpointUri = "smtp://localhost:%d?username=foo&password=".formatted(server.getSmtp().getPort());

        // The server accepts mails without login, so only a rejected password shows that the client logs in
        CitrusRuntimeException exception = Assertions.assertThrows(CitrusRuntimeException.class, () -> send(endpointUri + "wrong"));
        Assertions.assertInstanceOf(AuthenticationFailedException.class, exception.getCause());

        send(endpointUri + "secret");

        assertMailReceived();
    }

    private void send(String endpointUri) {
        Endpoint endpoint = new DefaultEndpointFactory().create(endpointUri, context);
        endpoint.createProducer().send(
                MailMessage.request("foo@citrusframework.org", "bar@citrusframework.org", "Hello")
                        .body("Hello from Citrus!"), context);
    }

    private void assertMailReceived() throws Exception {
        MimeMessage[] messages = server.getReceivedMessages();
        Assertions.assertEquals(1, messages.length);
        Assertions.assertEquals("Hello", messages[0].getSubject());
    }
}
