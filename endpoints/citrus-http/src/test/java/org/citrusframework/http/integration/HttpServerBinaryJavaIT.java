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

package org.citrusframework.http.integration;

import java.io.ByteArrayInputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

import org.citrusframework.GherkinTestActionRunner;
import org.citrusframework.annotations.CitrusResource;
import org.citrusframework.dsl.TestActionSupport;
import org.citrusframework.annotations.CitrusEndpoint;
import org.citrusframework.annotations.CitrusTest;
import org.citrusframework.http.client.HttpClient;
import org.citrusframework.http.config.annotation.HttpClientConfig;
import org.citrusframework.http.config.annotation.HttpServerConfig;
import org.citrusframework.http.server.HttpServer;
import org.citrusframework.junit.jupiter.spring.CitrusSpringSupport;
import org.citrusframework.message.DefaultMessage;
import org.citrusframework.message.MessageType;
import org.citrusframework.spi.Resources;
import org.citrusframework.spring.config.CitrusSpringConfig;
import org.citrusframework.util.FileUtils;
import org.apache.hc.core5.http.ContentType;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.ContextConfiguration;
import org.junit.jupiter.api.parallel.Isolated;

@CitrusSpringSupport
@ContextConfiguration(classes = CitrusSpringConfig.class)
@Isolated("HTTP ITs share singleton endpoints and Citrus Spring context state under parallel classes")
public class HttpServerBinaryJavaIT implements TestActionSupport {

    private static final String MEDIA_TYPE_APPLICATION_CUSTOM = "application/custom";

    @CitrusEndpoint(name = "httpClient")
    @HttpClientConfig(requestUrl = "http://localhost:%s/test", binaryMediaTypes = { MEDIA_TYPE_APPLICATION_CUSTOM })
    private HttpClient httpClient;

    @CitrusEndpoint(name = "httpServer")
    @HttpServerConfig(binaryMediaTypes = { MEDIA_TYPE_APPLICATION_CUSTOM })
    private HttpServer httpServer;

    @CitrusEndpoint(name = "plainHttpClient")
    @HttpClientConfig(requestUrl = "http://localhost:%s/test")
    private HttpClient plainHttpClient;

    @CitrusEndpoint(name = "plainHttpServer")
    @HttpServerConfig
    private HttpServer plainHttpServer;

    private void startHttpServerOnDynamicPort(GherkinTestActionRunner runner) {
        httpServer.setPort(0);
        runner.given(start(httpServer));
        httpClient.getEndpointConfiguration().setRequestUrl(String.format("http://localhost:%s/test", httpServer.getPort()));
        runner.run(doFinally().actions(stop(httpServer)));
    }

    private void startPlainHttpServerOnDynamicPort(GherkinTestActionRunner runner) {
        plainHttpServer.setPort(0);
        runner.given(start(plainHttpServer));
        plainHttpClient.getEndpointConfiguration().setRequestUrl(String.format("http://localhost:%s/test", plainHttpServer.getPort()));
        runner.run(doFinally().actions(stop(plainHttpServer)));
    }

    @Test
    @CitrusTest
    public void customMediaTypeAndEncoding(@CitrusResource GherkinTestActionRunner runner) {
        byte[] binaryDataUtf8 = "$&%!!Äöü".getBytes(StandardCharsets.UTF_8);
        byte[] binaryDataLatin1 = "$&%!!Äöü".getBytes(Charset.forName("latin1"));

        httpServer.setPort(0);

        runner.given(start(httpServer));

        httpClient.getEndpointConfiguration().setRequestUrl(String.format(httpClient.getEndpointConfiguration().getRequestUrl(), httpServer.getPort()));

        runner.run(doFinally().actions(stop(httpServer)));

        runner.given(http().client(httpClient)
                .send()
                .post()
                .fork(true)
                .message(new DefaultMessage(binaryDataUtf8))
                .accept(MEDIA_TYPE_APPLICATION_CUSTOM)
                .type(MessageType.BINARY)
                .contentType(MEDIA_TYPE_APPLICATION_CUSTOM));

        runner.when(http().server(httpServer)
                .receive()
                .post("/test")
                .message(new DefaultMessage(binaryDataUtf8))
                .type(MessageType.BINARY)
                .contentType(MEDIA_TYPE_APPLICATION_CUSTOM)
                .accept(MEDIA_TYPE_APPLICATION_CUSTOM));

        runner.then(http().server(httpServer)
                .send()
                .response(HttpStatus.OK.value())
                .message(new DefaultMessage(binaryDataLatin1))
                .type(MessageType.BINARY)
                .contentType(MEDIA_TYPE_APPLICATION_CUSTOM));

        runner.then(http().client(httpClient)
                .receive()
                .response(HttpStatus.OK)
                .message(new DefaultMessage(binaryDataLatin1))
                .type(MessageType.BINARY)
                .contentType(MEDIA_TYPE_APPLICATION_CUSTOM));
    }

    @Test
    @CitrusTest
    public void httpServerBinary(@CitrusResource GherkinTestActionRunner runner) {
        byte[] binaryData = "$&%!!".getBytes();

        runner.given(http().client("echoHttpClient")
                .send()
                .post()
                .fork(true)
                .message(new DefaultMessage(binaryData))
                .type(MessageType.BINARY)
                .contentType(ContentType.APPLICATION_OCTET_STREAM.getMimeType())
                .accept(ContentType.APPLICATION_OCTET_STREAM.getMimeType()));

        runner.when(http().server("echoHttpServer")
                    .receive()
                    .post("/echo")
                    .message(new DefaultMessage(binaryData))
                    .type(MessageType.BINARY)
                    .contentType(ContentType.APPLICATION_OCTET_STREAM.getMimeType())
                    .accept(ContentType.APPLICATION_OCTET_STREAM.getMimeType()));

        runner.then(http().server("echoHttpServer")
                .send()
                .response(HttpStatus.OK.value())
                .message(new DefaultMessage(binaryData))
                .type(MessageType.BINARY)
                .contentType(ContentType.APPLICATION_OCTET_STREAM.getMimeType()));

        runner.then(http().client("echoHttpClient")
                .receive()
                .response(HttpStatus.OK)
                .message(new DefaultMessage(binaryData))
                .type(MessageType.BINARY)
                .contentType(ContentType.APPLICATION_OCTET_STREAM.getMimeType()));
    }

    @Test
    @CitrusTest
    public void httpServerBinaryBodyFromResource(@CitrusResource GherkinTestActionRunner runner) {
        startHttpServerOnDynamicPort(runner);
        runner.given(http().client(httpClient)
                .send()
                .post()
                .fork(true)
                .message()
                .type(MessageType.BINARY)
                .body(Resources.fromClasspath("org/citrusframework/http/integration/test-image.png"))
                .contentType(MediaType.IMAGE_PNG_VALUE)
                .accept(MediaType.IMAGE_PNG_VALUE));

        runner.when(http().server(httpServer)
                .receive()
                .post("/test")
                .message()
                .type(MessageType.BINARY)
                .body(Resources.fromClasspath("org/citrusframework/http/integration/test-image.png"))
                .contentType(MediaType.IMAGE_PNG_VALUE)
                .accept(MediaType.IMAGE_PNG_VALUE));

        runner.then(http().server(httpServer)
                .send()
                .response(HttpStatus.OK.value())
                .message()
                .type(MessageType.BINARY)
                .body(Resources.fromClasspath("org/citrusframework/http/integration/test-image.png"))
                .contentType(MediaType.IMAGE_PNG_VALUE));

        runner.then(http().client(httpClient)
                .receive()
                .response(HttpStatus.OK)
                .message()
                .type(MessageType.BINARY)
                .body(Resources.fromClasspath("org/citrusframework/http/integration/test-image.png"))
                .contentType(MediaType.IMAGE_PNG_VALUE));
    }

    @Test
    @CitrusTest
    public void httpServerBinaryBodyFromResourceWithNonDefaultMediaType(@CitrusResource GherkinTestActionRunner runner) {
        startHttpServerOnDynamicPort(runner);
        runner.given(http().client(httpClient)
                .send()
                .post()
                .fork(true)
                .message()
                .type(MessageType.BINARY)
                .body(Resources.fromClasspath("org/citrusframework/http/integration/test-image.png"))
                .contentType("image/tiff")
                .accept("image/tiff"));

        runner.when(http().server(httpServer)
                .receive()
                .post("/test")
                .message()
                .type(MessageType.BINARY)
                .body(Resources.fromClasspath("org/citrusframework/http/integration/test-image.png"))
                .contentType("image/tiff")
                .accept("image/tiff"));

        runner.then(http().server(httpServer)
                .send()
                .response(HttpStatus.OK.value())
                .message()
                .type(MessageType.BINARY)
                .body(Resources.fromClasspath("org/citrusframework/http/integration/test-image.png"))
                .contentType("image/tiff"));

        runner.then(http().client(httpClient)
                .receive()
                .response(HttpStatus.OK)
                .message()
                .type(MessageType.BINARY)
                .body(Resources.fromClasspath("org/citrusframework/http/integration/test-image.png"))
                .contentType("image/tiff"));
    }

    @Test
    @CitrusTest
    public void httpServerBinaryDirectResourcePayload(@CitrusResource GherkinTestActionRunner runner) {
        startHttpServerOnDynamicPort(runner);
        runner.given(http().client(httpClient)
                .send()
                .post()
                .fork(true)
                .message(new DefaultMessage(Resources.fromClasspath("org/citrusframework/http/integration/test-image.png")))
                .type(MessageType.BINARY)
                .contentType(MediaType.IMAGE_PNG_VALUE)
                .accept(MediaType.IMAGE_PNG_VALUE));

        runner.when(http().server(httpServer)
                    .receive()
                    .post("/test")
                    .message(new DefaultMessage(Resources.fromClasspath("org/citrusframework/http/integration/test-image.png")))
                    .type(MessageType.BINARY)
                    .contentType(MediaType.IMAGE_PNG_VALUE)
                    .accept(MediaType.IMAGE_PNG_VALUE));

        runner.then(http().server(httpServer)
                .send()
                .response(HttpStatus.OK.value())
                .message(new DefaultMessage(Resources.fromClasspath("org/citrusframework/http/integration/test-image.png")))
                .type(MessageType.BINARY)
                .contentType(MediaType.IMAGE_PNG_VALUE));

        runner.then(http().client(httpClient)
                .receive()
                .response(HttpStatus.OK)
                .message(new DefaultMessage(Resources.fromClasspath("org/citrusframework/http/integration/test-image.png")))
                .type(MessageType.BINARY)
                .contentType(MediaType.IMAGE_PNG_VALUE));
    }

    @Test
    @CitrusTest
    public void binaryMessageTypeWithoutBinaryMediaTypesRegistration(@CitrusResource GherkinTestActionRunner runner) {
        byte[] binaryData = new byte[] {0x00, 0x01, 0x02, (byte) 0xFF, (byte) 0x89, 0x50, 0x4E, 0x47};

        startPlainHttpServerOnDynamicPort(runner);

        runner.given(http().client(plainHttpClient)
                .send()
                .post()
                .fork(true)
                .message(new DefaultMessage(binaryData))
                .type(MessageType.BINARY)
                .contentType(MEDIA_TYPE_APPLICATION_CUSTOM));

        runner.when(http().server(plainHttpServer)
                .receive()
                .post("/test")
                .message(new DefaultMessage(new String(binaryData, StandardCharsets.ISO_8859_1)))
                .contentType(MEDIA_TYPE_APPLICATION_CUSTOM));

        runner.then(http().server(plainHttpServer)
                .send()
                .response(HttpStatus.OK.value())
                .message(new DefaultMessage(binaryData))
                .type(MessageType.BINARY)
                .contentType(MEDIA_TYPE_APPLICATION_CUSTOM));

        runner.then(http().client(plainHttpClient)
                .receive()
                .response(HttpStatus.OK)
                .message(new DefaultMessage(new String(binaryData, StandardCharsets.ISO_8859_1)))
                .contentType(MEDIA_TYPE_APPLICATION_CUSTOM));
    }

    @Test
    @CitrusTest
    public void httpServerStreamResponsePayload(@CitrusResource GherkinTestActionRunner runner) throws Exception {
        byte[] imageData = FileUtils.copyToByteArray(Resources.fromClasspath("org/citrusframework/http/integration/test-image.png"));

        startPlainHttpServerOnDynamicPort(runner);

        runner.given(http().client(plainHttpClient)
                .send()
                .post()
                .fork(true)
                .message()
                .body("Request the stream payload")
                .contentType(MediaType.TEXT_PLAIN_VALUE)
                .accept(MediaType.IMAGE_PNG_VALUE));

        runner.when(http().server(plainHttpServer)
                .receive()
                .post("/test")
                .message()
                .body("Request the stream payload")
                .contentType(MediaType.TEXT_PLAIN_VALUE));

        runner.then(http().server(plainHttpServer)
                .send()
                .response(HttpStatus.OK.value())
                .message(new DefaultMessage(Resources.fromClasspath("org/citrusframework/http/integration/test-image.png")))
                .type(MessageType.STREAM)
                .contentType(MediaType.IMAGE_PNG_VALUE));

        runner.then(http().client(plainHttpClient)
                .receive()
                .response(HttpStatus.OK)
                .message(new DefaultMessage(imageData))
                .type(MessageType.BINARY)
                .contentType(MediaType.IMAGE_PNG_VALUE));
    }

    @Test
    @CitrusTest
    public void httpServerStreamResponsePayloadFromInputStream(@CitrusResource GherkinTestActionRunner runner) throws Exception {
        byte[] imageData = FileUtils.copyToByteArray(Resources.fromClasspath("org/citrusframework/http/integration/test-image.png"));

        startPlainHttpServerOnDynamicPort(runner);

        runner.given(http().client(plainHttpClient)
                .send()
                .post()
                .fork(true)
                .message()
                .body("Request the stream payload")
                .contentType(MediaType.TEXT_PLAIN_VALUE)
                .accept(MediaType.IMAGE_PNG_VALUE));

        runner.when(http().server(plainHttpServer)
                .receive()
                .post("/test")
                .message()
                .body("Request the stream payload")
                .contentType(MediaType.TEXT_PLAIN_VALUE));

        runner.then(http().server(plainHttpServer)
                .send()
                .response(HttpStatus.OK.value())
                .message(new DefaultMessage(new ByteArrayInputStream(imageData)))
                .type(MessageType.STREAM)
                .contentType(MediaType.IMAGE_PNG_VALUE));

        runner.then(http().client(plainHttpClient)
                .receive()
                .response(HttpStatus.OK)
                .message(new DefaultMessage(imageData))
                .type(MessageType.BINARY)
                .contentType(MediaType.IMAGE_PNG_VALUE));
    }
}
