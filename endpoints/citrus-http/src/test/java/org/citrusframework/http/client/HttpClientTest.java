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

package org.citrusframework.http.client;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicBoolean;

import org.apache.hc.core5.http.ContentType;
import org.citrusframework.actions.PurgeEndpointAction;
import org.citrusframework.endpoint.resolver.EndpointUriResolver;
import org.citrusframework.exceptions.MessageTimeoutException;
import org.citrusframework.http.message.HttpMessage;
import org.citrusframework.http.message.HttpMessageHeaders;
import org.citrusframework.junit.jupiter.AbstractUnitTest;
import org.citrusframework.message.DefaultMessage;
import org.citrusframework.message.ErrorHandlingStrategy;
import org.citrusframework.message.Message;
import org.citrusframework.message.MessageCorrelator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpRequest;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.integration.mapping.HeaderMapper;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class HttpClientTest extends AbstractUnitTest {

    private static final List<MediaType> DEFAULT_ACCEPT = List.of(MediaType.APPLICATION_JSON,
            MediaType.valueOf("application/*+json"), MediaType.TEXT_PLAIN, MediaType.ALL);

    private final String requestBody = "<TestRequest><Message>Hello Citrus!</Message></TestRequest>";
    private final String responseBody = "<TestResponse><Message>Hello World!</Message></TestResponse>";
    private final String requestUrl = "http://localhost:8088/test";

    private StubRequestFactory requestFactory;

    @BeforeEach
    public void setup() {
        requestFactory = new StubRequestFactory(HttpStatus.OK, MediaType.TEXT_PLAIN, responseBody.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    public void testHttpPostRequest() {
        HttpEndpointConfiguration endpointConfiguration = createConfiguration(RequestMethod.POST);
        HttpClient httpClient = new HttpClient(endpointConfiguration);

        httpClient.send(new DefaultMessage(requestBody), context);

        assertResponse(httpClient, endpointConfiguration, responseBody);
        assertRequest(HttpMethod.POST, requestUrl, requestBody);
        assertEquals("text/plain;charset=UTF-8", requestFactory.headers.getContentType().toString());
        assertEquals(DEFAULT_ACCEPT, requestFactory.headers.getAccept());
    }

    @Test
    public void testPurgeWithoutRequest() {
        HttpClient httpClient = new HttpClient(createConfiguration(RequestMethod.POST));

        PurgeEndpointAction purgeEndpointAction = new PurgeEndpointAction.Builder()
                .endpoints(httpClient)
                .build();
        assertDoesNotThrow(() -> purgeEndpointAction.execute(context));
    }

    @Test
    public void testPurgeReplyMessage() {
        HttpClient httpClient = new HttpClient(createConfiguration(RequestMethod.POST));

        httpClient.send(new DefaultMessage(requestBody), context);

        new PurgeEndpointAction.Builder()
                .endpoints(httpClient)
                .build()
                .execute(context);

        assertThrows(MessageTimeoutException.class, () -> httpClient.receive(context, 100L));
    }

    @Test
    public void testCustomHeaders() {
        HttpEndpointConfiguration endpointConfiguration = createConfiguration(RequestMethod.POST);
        endpointConfiguration.setContentType("text/xml");
        endpointConfiguration.setCharset("ISO-8859-1");
        HttpClient httpClient = new HttpClient(endpointConfiguration);

        httpClient.send(new DefaultMessage(requestBody).setHeader("Operation", "foo"), context);

        assertResponse(httpClient, endpointConfiguration, responseBody);
        assertRequest(HttpMethod.POST, requestUrl, requestBody);
        assertEquals("text/xml;charset=ISO-8859-1", requestFactory.headers.getContentType().toString());
        assertEquals("foo", requestFactory.headers.getFirst("Operation"));
        assertEquals(DEFAULT_ACCEPT, requestFactory.headers.getAccept());
    }

    @Test
    public void testOverwriteContentTypeHeader() {
        HttpEndpointConfiguration endpointConfiguration = createConfiguration(RequestMethod.POST);
        endpointConfiguration.setContentType("text/xml");
        endpointConfiguration.setCharset("ISO-8859-1");
        HttpClient httpClient = new HttpClient(endpointConfiguration);

        httpClient.send(new HttpMessage(requestBody)
                .contentType("application/xml;charset=UTF-8")
                .accept("application/xml"), context);

        assertResponse(httpClient, endpointConfiguration, responseBody);
        assertRequest(HttpMethod.POST, requestUrl, requestBody);
        assertEquals("application/xml;charset=UTF-8", requestFactory.headers.getContentType().toString());
        assertEquals(List.of(MediaType.APPLICATION_XML), requestFactory.headers.getAccept());
    }

    @Test
    public void testOverwriteRequestMethod() {
        HttpEndpointConfiguration endpointConfiguration = createConfiguration(RequestMethod.GET);
        HttpClient httpClient = new HttpClient(endpointConfiguration);

        httpClient.send(new HttpMessage(requestBody).method(HttpMethod.GET), context);

        assertResponse(httpClient, endpointConfiguration, responseBody);
        assertRequest(HttpMethod.GET, requestUrl, "");
        assertNull(requestFactory.headers.getContentType());
        assertEquals(DEFAULT_ACCEPT, requestFactory.headers.getAccept());
    }

    @Test
    public void testHttpGetRequest() {
        HttpEndpointConfiguration endpointConfiguration = createConfiguration(RequestMethod.GET);
        HttpClient httpClient = new HttpClient(endpointConfiguration);

        httpClient.send(new DefaultMessage(requestBody), context);

        assertResponse(httpClient, endpointConfiguration, responseBody);
        assertRequest(HttpMethod.GET, requestUrl, "");
        assertNull(requestFactory.headers.getContentType());
        assertEquals(DEFAULT_ACCEPT, requestFactory.headers.getAccept());
    }

    @Test
    public void testNoDefaultAcceptHeader() {
        HttpEndpointConfiguration endpointConfiguration = createConfiguration(RequestMethod.GET);
        endpointConfiguration.setDefaultAcceptHeader(false);
        HttpClient httpClient = new HttpClient(endpointConfiguration);

        httpClient.send(new DefaultMessage(requestBody), context);

        assertResponse(httpClient, endpointConfiguration, responseBody);
        assertFalse(requestFactory.headers.containsHeader(HttpHeaders.ACCEPT));
    }

    @Test
    public void testSuppliedRestClientDefaultAcceptHeader() {
        HttpEndpointConfiguration endpointConfiguration = createConfiguration(RequestMethod.GET);
        endpointConfiguration.setRestClient(RestClient.builder()
                .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_XML_VALUE)
                .build());
        HttpClient httpClient = new HttpClient(endpointConfiguration);

        httpClient.send(new DefaultMessage(requestBody), context);

        assertResponse(httpClient, endpointConfiguration, responseBody);
        assertEquals(List.of(MediaType.APPLICATION_XML), requestFactory.headers.getAccept());
    }

    @Test
    public void testHttpPutRequest() {
        HttpEndpointConfiguration endpointConfiguration = createConfiguration(RequestMethod.PUT);
        HttpClient httpClient = new HttpClient(endpointConfiguration);

        httpClient.send(new DefaultMessage(requestBody), context);

        assertResponse(httpClient, endpointConfiguration, responseBody);
        assertRequest(HttpMethod.PUT, requestUrl, requestBody);
        assertEquals("text/plain;charset=UTF-8", requestFactory.headers.getContentType().toString());
    }

    @Test
    public void testReplyMessageCorrelator() {
        HttpEndpointConfiguration endpointConfiguration = createConfiguration(RequestMethod.GET);
        MessageCorrelator correlator = mock(MessageCorrelator.class);
        endpointConfiguration.setCorrelator(correlator);
        HttpClient httpClient = new HttpClient(endpointConfiguration);
        Message requestMessage = new HttpMessage(requestBody);
        when(correlator.getCorrelationKey(requestMessage)).thenReturn("correlationKey");
        when(correlator.getCorrelationKeyName(any())).thenReturn("correlationKeyName");

        httpClient.send(requestMessage, context);

        HttpMessage responseMessage = (HttpMessage) httpClient.receive("correlationKey", context, endpointConfiguration.getTimeout());
        assertEquals(responseBody, responseMessage.getPayload());
        assertEquals(HttpStatus.OK, responseMessage.getStatusCode());
        assertEquals("OK", responseMessage.getReasonPhrase());
    }

    @Test
    public void testEndpointUriResolver() {
        HttpEndpointConfiguration endpointConfiguration = createConfiguration(RequestMethod.GET);
        EndpointUriResolver endpointUriResolver = mock(EndpointUriResolver.class);
        endpointConfiguration.setEndpointUriResolver(endpointUriResolver);
        HttpClient httpClient = new HttpClient(endpointConfiguration);
        Message requestMessage = new HttpMessage(requestBody);
        when(endpointUriResolver.resolveEndpointUri(requestMessage, requestUrl)).thenReturn("http://localhost:8081/new");

        httpClient.send(requestMessage, context);

        assertResponse(httpClient, endpointConfiguration, responseBody);
        assertEquals(URI.create("http://localhost:8081/new"), requestFactory.uri);
    }

    @Test
    public void testErrorResponsePropagateStrategy() {
        requestFactory = new StubRequestFactory(HttpStatus.FORBIDDEN, MediaType.TEXT_PLAIN, "forbidden".getBytes(StandardCharsets.UTF_8));
        HttpEndpointConfiguration endpointConfiguration = createConfiguration(RequestMethod.POST);
        endpointConfiguration.setErrorHandlingStrategy(ErrorHandlingStrategy.PROPAGATE);
        HttpClient httpClient = new HttpClient(endpointConfiguration);

        httpClient.send(new DefaultMessage(requestBody), context);

        HttpMessage responseMessage = (HttpMessage) httpClient.receive(context, 1000L);
        assertEquals(HttpStatus.FORBIDDEN, responseMessage.getStatusCode());
        assertEquals("FORBIDDEN", responseMessage.getReasonPhrase());
        assertEquals("forbidden", responseMessage.getPayload(String.class));
    }

    @Test
    public void testErrorResponseExceptionStrategy() {
        requestFactory = new StubRequestFactory(HttpStatus.FORBIDDEN, MediaType.TEXT_PLAIN, "forbidden".getBytes(StandardCharsets.UTF_8));
        HttpEndpointConfiguration endpointConfiguration = createConfiguration(RequestMethod.POST);
        endpointConfiguration.setErrorHandlingStrategy(ErrorHandlingStrategy.THROWS_EXCEPTION);
        HttpClient httpClient = new HttpClient(endpointConfiguration);

        HttpClientErrorException exception = assertThrows(HttpClientErrorException.class,
                () -> httpClient.send(new DefaultMessage(requestBody), context));

        assertInstanceOf(HttpClientErrorException.Forbidden.class, exception);
        assertEquals("forbidden", exception.getResponseBodyAsString());
        assertEquals("forbidden", exception.getResponseBodyAs(String.class));
    }

    @Test
    public void testHttpPatchRequest() {
        HttpEndpointConfiguration endpointConfiguration = createConfiguration(RequestMethod.PATCH);
        HttpClient httpClient = new HttpClient(endpointConfiguration);

        httpClient.send(new DefaultMessage(requestBody), context);

        assertResponse(httpClient, endpointConfiguration, responseBody);
        assertRequest(HttpMethod.PATCH, requestUrl, requestBody);
        assertEquals("text/plain;charset=UTF-8", requestFactory.headers.getContentType().toString());
    }

    @Test
    public void testBinaryBody() {
        byte[] binaryResponseBody = new byte[20];
        new Random().nextBytes(binaryResponseBody);
        byte[] binaryRequestBody = new byte[20];
        new Random().nextBytes(binaryRequestBody);
        requestFactory = new StubRequestFactory(HttpStatus.OK, MediaType.APPLICATION_OCTET_STREAM, binaryResponseBody);
        HttpEndpointConfiguration endpointConfiguration = createConfiguration(RequestMethod.POST);
        HttpClient httpClient = new HttpClient(endpointConfiguration);

        httpClient.send(new HttpMessage(binaryRequestBody)
                .accept(ContentType.APPLICATION_OCTET_STREAM.getMimeType())
                .contentType(ContentType.APPLICATION_OCTET_STREAM.getMimeType()), context);

        HttpMessage responseMessage = (HttpMessage) httpClient.receive(context, endpointConfiguration.getTimeout());
        assertArrayEquals(binaryResponseBody, (byte[]) responseMessage.getPayload());
        assertArrayEquals(binaryRequestBody, requestFactory.body.toByteArray());
        assertEquals(List.of(MediaType.APPLICATION_OCTET_STREAM), requestFactory.headers.getAccept());
        assertEquals(MediaType.APPLICATION_OCTET_STREAM, requestFactory.headers.getContentType());
    }


    @Test
    public void testBinaryResponseFromResponseContentType() {
        byte[] binaryResponseBody = new byte[20];
        new Random().nextBytes(binaryResponseBody);
        requestFactory = new StubRequestFactory(HttpStatus.OK, MediaType.valueOf("image/tiff"), binaryResponseBody);
        HttpEndpointConfiguration endpointConfiguration = createConfiguration(RequestMethod.POST);
        HttpClient httpClient = new HttpClient(endpointConfiguration);

        httpClient.send(new HttpMessage(requestBody), context);

        HttpMessage responseMessage = (HttpMessage) httpClient.receive(context, endpointConfiguration.getTimeout());
        assertArrayEquals(binaryResponseBody, (byte[]) responseMessage.getPayload());
    }

    @Test
    public void testBinaryResponseFromAcceptHeader() {
        byte[] binaryResponseBody = new byte[20];
        new Random().nextBytes(binaryResponseBody);
        requestFactory = new StubRequestFactory(HttpStatus.OK, MediaType.valueOf("application/custom"), binaryResponseBody);
        HttpEndpointConfiguration endpointConfiguration = createConfiguration(RequestMethod.POST);
        HttpClient httpClient = new HttpClient(endpointConfiguration);

        httpClient.send(new HttpMessage(requestBody).accept("image/tiff"), context);

        HttpMessage responseMessage = (HttpMessage) httpClient.receive(context, endpointConfiguration.getTimeout());
        assertArrayEquals(binaryResponseBody, (byte[]) responseMessage.getPayload());
    }

    @Test
    public void testNotWellFormedContentType() {
        HttpEndpointConfiguration endpointConfiguration = createConfiguration(RequestMethod.GET);
        HeaderMapper<HttpHeaders> headerMapper = mock(HeaderMapper.class);
        when(headerMapper.toHeaders(any(HttpHeaders.class))).thenReturn(Collections.emptyMap());
        endpointConfiguration.setHeaderMapper(headerMapper);
        HttpClient httpClient = new HttpClient(endpointConfiguration);

        httpClient.send(new HttpMessage(requestBody).contentType("foo").accept("foo"), context);

        assertResponse(httpClient, endpointConfiguration, responseBody);
        assertEquals("foo", requestFactory.headers.getFirst(HttpMessageHeaders.HTTP_CONTENT_TYPE));
    }

    @Test
    public void testCustomStatusHandlerDoesNotBypassCitrusErrorStrategy() {
        AtomicBoolean customHandlerCalled = new AtomicBoolean();
        requestFactory = new StubRequestFactory(HttpStatus.FORBIDDEN, MediaType.TEXT_PLAIN, "forbidden".getBytes(StandardCharsets.UTF_8));
        HttpEndpointConfiguration endpointConfiguration = createConfiguration(RequestMethod.POST);
        endpointConfiguration.setRestClient(RestClient.builder()
                .defaultStatusHandler(status -> status.isError(), (request, response) -> {
                    customHandlerCalled.set(true);
                    throw new HttpClientErrorException(HttpStatus.FORBIDDEN);
                })
                .build());
        HttpClient httpClient = new HttpClient(endpointConfiguration);

        httpClient.send(new DefaultMessage(requestBody), context);

        HttpMessage responseMessage = (HttpMessage) httpClient.receive(context, 1000L);
        assertEquals(HttpStatus.FORBIDDEN, responseMessage.getStatusCode());
        assertEquals("FORBIDDEN", responseMessage.getReasonPhrase());
        assertFalse(customHandlerCalled.get());
    }

    private HttpEndpointConfiguration createConfiguration(RequestMethod method) {
        HttpEndpointConfiguration configuration = new HttpEndpointConfiguration();
        configuration.setRequestMethod(method);
        configuration.setRequestUrl(requestUrl);
        configuration.setRequestFactory(requestFactory);
        return configuration;
    }

    private void assertRequest(HttpMethod method, String uri, String body) {
        assertEquals(method, requestFactory.method);
        assertEquals(URI.create(uri), requestFactory.uri);
        assertEquals(body, requestFactory.body.toString(StandardCharsets.UTF_8));
    }

    private void assertResponse(HttpClient httpClient, HttpEndpointConfiguration configuration, Object expectedBody) {
        HttpMessage responseMessage = (HttpMessage) httpClient.receive(context, configuration.getTimeout());
        assertEquals(expectedBody, responseMessage.getPayload());
        assertEquals(HttpStatus.OK, responseMessage.getStatusCode());
        assertEquals("OK", responseMessage.getReasonPhrase());
    }

    /**
     * Request factory recording the outgoing request and answering with a fixed response.
     */
    private static final class StubRequestFactory implements ClientHttpRequestFactory {

        private final HttpStatus status;
        private final MediaType contentType;
        private final byte[] responseBody;

        private HttpMethod method;
        private URI uri;
        private HttpHeaders headers;
        private ByteArrayOutputStream body;

        private StubRequestFactory(HttpStatus status, MediaType contentType, byte[] responseBody) {
            this.status = status;
            this.contentType = contentType;
            this.responseBody = responseBody;
        }

        @Override
        public ClientHttpRequest createRequest(URI uri, HttpMethod method) throws IOException {
            this.uri = uri;
            this.method = method;
            this.headers = new HttpHeaders();
            this.body = new ByteArrayOutputStream();

            ClientHttpRequest request = mock(ClientHttpRequest.class);
            when(request.getHeaders()).thenReturn(headers);
            when(request.getBody()).thenReturn(body);
            when(request.getMethod()).thenReturn(method);
            when(request.getURI()).thenReturn(uri);

            ClientHttpResponse response = mock(ClientHttpResponse.class);
            when(response.getStatusCode()).thenReturn(status);
            when(response.getStatusText()).thenReturn(status.getReasonPhrase());
            HttpHeaders responseHeaders = new HttpHeaders();
            responseHeaders.setContentType(contentType);
            when(response.getHeaders()).thenReturn(responseHeaders);
            doReturn(new ByteArrayInputStream(responseBody)).when(response).getBody();
            doReturn(response).when(request).execute();
            return request;
        }
    }

    @Test
    public void testInitializeResolvesRequestUrlVariable() {
        HttpClient httpClient = new HttpClient();
        httpClient.getEndpointConfiguration().setRequestUrl("http://${host}:${port}/api");

        context.setVariable("host", "myserver");
        context.setVariable("port", "8443");

        httpClient.initialize(context);

        assertEquals("http://myserver:8443/api", httpClient.getEndpointConfiguration().getRequestUrl());
    }
}
