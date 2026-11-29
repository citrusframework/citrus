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
import java.util.Random;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Predicate;

import org.apache.hc.core5.http.ContentType;
import org.citrusframework.endpoint.resolver.EndpointUriResolver;
import org.citrusframework.http.message.HttpMessage;
import org.citrusframework.http.message.HttpMessageHeaders;
import org.citrusframework.junit.jupiter.AbstractUnitTest;
import org.citrusframework.message.DefaultMessage;
import org.citrusframework.message.ErrorHandlingStrategy;
import org.citrusframework.message.Message;
import org.citrusframework.message.MessageCorrelator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.ClientHttpRequest;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.integration.mapping.HeaderMapper;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class HttpClientTest extends AbstractUnitTest {

    private final String requestBody = "<TestRequest><Message>Hello Citrus!</Message></TestRequest>";
    private final String responseBody = "<TestResponse><Message>Hello World!</Message></TestResponse>";
    private final String requestUrl = "http://localhost:8088/test";

    @Mock
    private RestClient restClient;
    @Mock
    private RestClient.Builder restClientBuilder;
    @Mock
    private RestClient.RequestBodyUriSpec requestBodyUriSpec;
    @Mock
    private RestClient.RequestBodySpec requestBodySpec;
    @Mock
    private RestClient.ResponseSpec responseSpec;

    private HttpHeaders requestHeaders;

    @BeforeEach
    public void setup() {
        requestHeaders = new HttpHeaders();
        lenient().doAnswer(invocation -> {
            Consumer<HttpHeaders> headers = invocation.getArgument(0);
            headers.accept(requestHeaders);
            return requestBodySpec;
        }).when(requestBodySpec).headers(any());
        lenient().when(requestBodySpec.body(any())).thenReturn(requestBodySpec);
        lenient().when(requestBodySpec.retrieve()).thenReturn(responseSpec);
        lenient().when(responseSpec.onStatus(any(), any())).thenReturn(responseSpec);

        lenient().when(restClient.mutate()).thenReturn(restClientBuilder);
        lenient().when(restClientBuilder.requestFactory(any())).thenReturn(restClientBuilder);
        lenient().when(restClientBuilder.requestInterceptors(any())).thenReturn(restClientBuilder);
        lenient().when(restClientBuilder.build()).thenReturn(restClient);
    }

    @Test
    public void testHttpPostRequest() {
        HttpEndpointConfiguration endpointConfiguration = createConfiguration(RequestMethod.POST);
        HttpClient httpClient = new HttpClient(endpointConfiguration);
        stubRequest(HttpMethod.POST, URI.create(requestUrl), String.class, ResponseEntity.ok(responseBody));

        httpClient.send(new DefaultMessage(requestBody), context);

        assertResponse(httpClient, endpointConfiguration, responseBody);
        verify(requestBodySpec).body(requestBody);
        assertEquals(2, requestHeaders.size());
        assertEquals("text/plain;charset=UTF-8", requestHeaders.getContentType().toString());
        assertDefaultAcceptHeader(requestHeaders);
        verify(responseSpec).toEntity(String.class);
        assertStatusHandler();
    }

    @Test
    public void testCustomHeaders() {
        HttpEndpointConfiguration endpointConfiguration = createConfiguration(RequestMethod.POST);
        endpointConfiguration.setContentType("text/xml");
        endpointConfiguration.setCharset("ISO-8859-1");
        HttpClient httpClient = new HttpClient(endpointConfiguration);
        stubRequest(HttpMethod.POST, URI.create(requestUrl), String.class, ResponseEntity.ok(responseBody));

        httpClient.send(new DefaultMessage(requestBody).setHeader("Operation", "foo"), context);

        assertResponse(httpClient, endpointConfiguration, responseBody);
        verify(requestBodySpec).body(requestBody);
        assertEquals(3, requestHeaders.size());
        assertEquals("text/xml;charset=ISO-8859-1", requestHeaders.getContentType().toString());
        assertEquals("foo", requestHeaders.getFirst("Operation"));
        assertDefaultAcceptHeader(requestHeaders);
        verify(responseSpec).toEntity(String.class);
        assertStatusHandler();
    }

    @Test
    public void testOverwriteContentTypeHeader() {
        HttpEndpointConfiguration endpointConfiguration = createConfiguration(RequestMethod.POST);
        endpointConfiguration.setContentType("text/xml");
        endpointConfiguration.setCharset("ISO-8859-1");
        HttpClient httpClient = new HttpClient(endpointConfiguration);
        stubRequest(HttpMethod.POST, URI.create(requestUrl), String.class, ResponseEntity.ok(responseBody));

        httpClient.send(new HttpMessage(requestBody)
                .contentType("application/xml;charset=UTF-8")
                .accept("application/xml"), context);

        assertResponse(httpClient, endpointConfiguration, responseBody);
        verify(requestBodySpec).body(requestBody);
        assertEquals(2, requestHeaders.size());
        assertEquals("application/xml;charset=UTF-8", requestHeaders.getContentType().toString());
        assertEquals(MediaType.APPLICATION_XML, requestHeaders.getAccept().get(0));
        verify(responseSpec).toEntity(String.class);
        assertStatusHandler();
    }

    @Test
    public void testOverwriteRequestMethod() {
        HttpEndpointConfiguration endpointConfiguration = createConfiguration(RequestMethod.GET);
        HttpClient httpClient = new HttpClient(endpointConfiguration);
        stubRequest(HttpMethod.GET, URI.create(requestUrl), String.class, ResponseEntity.ok(responseBody));

        httpClient.send(new HttpMessage(requestBody).method(HttpMethod.GET), context);

        assertResponse(httpClient, endpointConfiguration, responseBody);
        verify(requestBodySpec, never()).body(any());
        assertFalse(requestHeaders.isEmpty());
        assertNull(requestHeaders.getContentType());
        assertDefaultAcceptHeader(requestHeaders);
        verify(responseSpec).toEntity(String.class);
        assertStatusHandler();
    }

    @Test
    public void testHttpGetRequest() {
        HttpEndpointConfiguration endpointConfiguration = createConfiguration(RequestMethod.GET);
        HttpClient httpClient = new HttpClient(endpointConfiguration);
        stubRequest(HttpMethod.GET, URI.create(requestUrl), String.class, ResponseEntity.ok(responseBody));

        httpClient.send(new DefaultMessage(requestBody), context);

        assertResponse(httpClient, endpointConfiguration, responseBody);
        verify(requestBodySpec, never()).body(any());
        assertFalse(requestHeaders.isEmpty());
        assertNull(requestHeaders.getContentType());
        assertDefaultAcceptHeader(requestHeaders);
        verify(responseSpec).toEntity(String.class);
        assertStatusHandler();
    }

    @Test
    public void testDefaultAcceptHeader() throws Exception {
        RecordingRequestFactory requestFactory = new RecordingRequestFactory(responseBody);
        HttpEndpointConfiguration endpointConfiguration = new HttpEndpointConfiguration();
        endpointConfiguration.setRequestMethod(RequestMethod.GET);
        endpointConfiguration.setRequestUrl(requestUrl);
        endpointConfiguration.setRequestFactory(requestFactory);
        HttpClient httpClient = new HttpClient(endpointConfiguration);

        httpClient.send(new DefaultMessage(requestBody), context);

        assertResponse(httpClient, endpointConfiguration, responseBody);
        assertNotNull(requestFactory.getHeaders().getAccept());
        assertTrue(requestFactory.getHeaders().getAccept().contains(MediaType.APPLICATION_JSON));
        assertTrue(requestFactory.getHeaders().getAccept().contains(MediaType.TEXT_PLAIN));
        assertTrue(requestFactory.getHeaders().getAccept().contains(MediaType.ALL));
    }

    @Test
    public void testHttpPutRequest() {
        HttpEndpointConfiguration endpointConfiguration = createConfiguration(RequestMethod.PUT);
        HttpClient httpClient = new HttpClient(endpointConfiguration);
        stubRequest(HttpMethod.PUT, URI.create(requestUrl), String.class, ResponseEntity.ok(responseBody));

        httpClient.send(new DefaultMessage(requestBody), context);

        assertResponse(httpClient, endpointConfiguration, responseBody);
        verify(requestBodySpec).body(requestBody);
        assertEquals(2, requestHeaders.size());
        assertEquals("text/plain;charset=UTF-8", requestHeaders.getContentType().toString());
        assertDefaultAcceptHeader(requestHeaders);
        verify(responseSpec).toEntity(String.class);
        assertStatusHandler();
    }

    @Test
    public void testReplyMessageCorrelator() {
        HttpEndpointConfiguration endpointConfiguration = createConfiguration(RequestMethod.GET);
        MessageCorrelator correlator = mock(MessageCorrelator.class);
        endpointConfiguration.setCorrelator(correlator);
        HttpClient httpClient = new HttpClient(endpointConfiguration);
        Message requestMessage = new HttpMessage(requestBody);
        stubRequest(HttpMethod.GET, URI.create(requestUrl), String.class, ResponseEntity.ok(responseBody));
        when(correlator.getCorrelationKey(requestMessage)).thenReturn("correlationKey");
        when(correlator.getCorrelationKeyName(any())).thenReturn("correlationKeyName");

        httpClient.send(requestMessage, context);

        HttpMessage responseMessage = (HttpMessage) httpClient.receive("correlationKey", context, endpointConfiguration.getTimeout());
        assertEquals(responseBody, responseMessage.getPayload());
        assertEquals(HttpStatus.OK, responseMessage.getStatusCode());
        assertEquals("OK", responseMessage.getReasonPhrase());
        verify(responseSpec).toEntity(String.class);
        assertStatusHandler();
    }

    @Test
    public void testEndpointUriResolver() {
        HttpEndpointConfiguration endpointConfiguration = createConfiguration(RequestMethod.GET);
        EndpointUriResolver endpointUriResolver = mock(EndpointUriResolver.class);
        endpointConfiguration.setEndpointUriResolver(endpointUriResolver);
        HttpClient httpClient = new HttpClient(endpointConfiguration);
        Message requestMessage = new HttpMessage(requestBody);
        when(endpointUriResolver.resolveEndpointUri(requestMessage, requestUrl)).thenReturn("http://localhost:8081/new");
        stubRequest(HttpMethod.GET, URI.create("http://localhost:8081/new"), String.class, ResponseEntity.ok(responseBody));

        httpClient.send(requestMessage, context);

        assertResponse(httpClient, endpointConfiguration, responseBody);
        verify(responseSpec).toEntity(String.class);
        assertStatusHandler();
    }

    @Test
    public void testErrorResponsePropagateStrategy() {
        HttpEndpointConfiguration endpointConfiguration = createConfiguration(RequestMethod.POST);
        endpointConfiguration.setErrorHandlingStrategy(ErrorHandlingStrategy.PROPAGATE);
        HttpClient httpClient = new HttpClient(endpointConfiguration);
        stubRequest(HttpMethod.POST, URI.create(requestUrl));
        doThrow(new HttpErrorPropagatingException(HttpStatus.FORBIDDEN, "Not allowed", new HttpHeaders(),
                responseBody.getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8))
                .when(responseSpec).toEntity(String.class);

        httpClient.send(new DefaultMessage(requestBody), context);

        HttpMessage responseMessage = (HttpMessage) httpClient.receive(context, 1000L);
        assertEquals(HttpStatus.FORBIDDEN, responseMessage.getStatusCode());
        assertEquals("FORBIDDEN", responseMessage.getReasonPhrase());
        assertStatusHandler();
    }

    @Test
    public void testErrorResponseExceptionStrategy() {
        HttpEndpointConfiguration endpointConfiguration = createConfiguration(RequestMethod.POST);
        endpointConfiguration.setErrorHandlingStrategy(ErrorHandlingStrategy.THROWS_EXCEPTION);
        HttpClient httpClient = new HttpClient(endpointConfiguration);
        stubRequest(HttpMethod.POST, URI.create(requestUrl));
        doThrow(new HttpClientErrorException(HttpStatus.FORBIDDEN)).when(responseSpec).toEntity(String.class);

        HttpClientErrorException exception = assertThrows(HttpClientErrorException.class,
                () -> httpClient.send(new DefaultMessage(requestBody), context));

        assertEquals("403 FORBIDDEN", exception.getMessage());
        assertStatusHandler();
    }

    @Test
    public void testHttpPatchRequest() {
        HttpEndpointConfiguration endpointConfiguration = createConfiguration(RequestMethod.PATCH);
        HttpClient httpClient = new HttpClient(endpointConfiguration);
        stubRequest(HttpMethod.PATCH, URI.create(requestUrl), String.class, ResponseEntity.ok(responseBody));

        httpClient.send(new DefaultMessage(requestBody), context);

        assertResponse(httpClient, endpointConfiguration, responseBody);
        verify(requestBodySpec).body(requestBody);
        assertEquals(2, requestHeaders.size());
        assertEquals("text/plain;charset=UTF-8", requestHeaders.getContentType().toString());
        assertDefaultAcceptHeader(requestHeaders);
        verify(responseSpec).toEntity(String.class);
        assertStatusHandler();
    }

    @Test
    public void testBinaryBody() {
        byte[] binaryResponseBody = new byte[20];
        new Random().nextBytes(binaryResponseBody);
        byte[] binaryRequestBody = new byte[20];
        new Random().nextBytes(binaryRequestBody);
        HttpEndpointConfiguration endpointConfiguration = createConfiguration(RequestMethod.POST);
        HttpClient httpClient = new HttpClient(endpointConfiguration);
        stubRequest(HttpMethod.POST, URI.create(requestUrl), byte[].class, ResponseEntity.ok(binaryResponseBody));

        httpClient.send(new HttpMessage(binaryRequestBody)
                .accept(ContentType.APPLICATION_OCTET_STREAM.getMimeType())
                .contentType(ContentType.APPLICATION_OCTET_STREAM.getMimeType()), context);

        assertResponse(httpClient, endpointConfiguration, binaryResponseBody);
        verify(requestBodySpec).body(binaryRequestBody);
        assertEquals(2, requestHeaders.size());
        assertEquals(MediaType.APPLICATION_OCTET_STREAM, requestHeaders.getAccept().get(0));
        assertEquals(MediaType.APPLICATION_OCTET_STREAM, requestHeaders.getContentType());
        verify(responseSpec).toEntity(byte[].class);
        assertStatusHandler();
    }

    @Test
    public void testNotWellFormedContentType() {
        HttpEndpointConfiguration endpointConfiguration = createConfiguration(RequestMethod.POST);
        HeaderMapper<HttpHeaders> headerMapper = mock(HeaderMapper.class);
        when(headerMapper.toHeaders(any(HttpHeaders.class))).thenReturn(Collections.emptyMap());
        endpointConfiguration.setHeaderMapper(headerMapper);
        HttpClient httpClient = new HttpClient(endpointConfiguration);
        stubRequest(HttpMethod.POST, URI.create(requestUrl), String.class, ResponseEntity.ok(responseBody));

        httpClient.send(new HttpMessage(requestBody).contentType("foo").accept("foo"), context);

        assertResponse(httpClient, endpointConfiguration, responseBody);
        verify(requestBodySpec).body(requestBody);
        assertEquals("foo", requestHeaders.getFirst(HttpMessageHeaders.HTTP_CONTENT_TYPE));
        verify(responseSpec).toEntity(String.class);
        assertStatusHandler();
    }

    @Test
    public void testCustomStatusHandlerDoesNotBypassCitrusErrorStrategy() throws Exception {
        AtomicBoolean customHandlerCalled = new AtomicBoolean();
        RestClient suppliedClient = RestClient.builder()
                .defaultStatusHandler(status -> status.isError(), (request, response) -> {
                    customHandlerCalled.set(true);
                    throw new HttpClientErrorException(HttpStatus.FORBIDDEN);
                })
                .build();
        HttpEndpointConfiguration endpointConfiguration = createConfiguration(RequestMethod.POST);
        endpointConfiguration.setRestClient(suppliedClient);
        endpointConfiguration.setRequestFactory(new ErrorRequestFactory());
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
        configuration.setRestClient(restClient);
        return configuration;
    }

    private <T> void stubRequest(HttpMethod method, URI uri, Class<T> responseType, ResponseEntity<T> response) {
        stubRequest(method, uri);
        when(responseSpec.toEntity(responseType)).thenReturn(response);
    }

    private void stubRequest(HttpMethod method, URI uri) {
        when(restClient.method(method)).thenReturn(requestBodyUriSpec);
        when(requestBodyUriSpec.uri(uri)).thenReturn(requestBodySpec);
    }

    private void assertDefaultAcceptHeader(HttpHeaders headers) {
        assertNotNull(headers.getAccept());
        assertTrue(headers.getAccept().contains(MediaType.APPLICATION_JSON));
        assertTrue(headers.getAccept().contains(MediaType.TEXT_PLAIN));
        assertTrue(headers.getAccept().contains(MediaType.ALL));
    }

    private void assertResponse(HttpClient httpClient, HttpEndpointConfiguration configuration, Object expectedBody) {
        HttpMessage responseMessage = (HttpMessage) httpClient.receive(context, configuration.getTimeout());
        assertEquals(expectedBody, responseMessage.getPayload());
        assertEquals(HttpStatus.OK, responseMessage.getStatusCode());
        assertEquals("OK", responseMessage.getReasonPhrase());
    }

    @SuppressWarnings("unchecked")
    private void assertStatusHandler() {
        ArgumentCaptor<Predicate<HttpStatusCode>> predicate = ArgumentCaptor.forClass(Predicate.class);
        verify(responseSpec).onStatus(predicate.capture(), any());
        assertTrue(predicate.getValue().test(HttpStatus.FORBIDDEN));
        assertFalse(predicate.getValue().test(HttpStatus.OK));
    }

    private static final class RecordingRequestFactory implements ClientHttpRequestFactory {

        private final String responseBody;
        private HttpHeaders headers;

        private RecordingRequestFactory(String responseBody) {
            this.responseBody = responseBody;
        }

        private HttpHeaders getHeaders() {
            return headers;
        }

        @Override
        public ClientHttpRequest createRequest(URI uri, HttpMethod method) throws IOException {
            ClientHttpRequest request = mock(ClientHttpRequest.class);
            ClientHttpResponse response = mock(ClientHttpResponse.class);
            headers = new HttpHeaders();
            when(request.getHeaders()).thenReturn(headers);
            doReturn(response).when(request).execute();
            when(response.getStatusCode()).thenReturn(HttpStatus.OK);
            HttpHeaders responseHeaders = new HttpHeaders();
            responseHeaders.setContentType(MediaType.TEXT_PLAIN);
            when(response.getHeaders()).thenReturn(responseHeaders);
            doReturn(new ByteArrayInputStream(responseBody.getBytes(StandardCharsets.UTF_8))).when(response).getBody();
            return request;
        }
    }

    private static final class ErrorRequestFactory implements ClientHttpRequestFactory {

        @Override
        public ClientHttpRequest createRequest(URI uri, HttpMethod method) throws IOException {
            ClientHttpRequest request = mock(ClientHttpRequest.class);
            ClientHttpResponse response = mock(ClientHttpResponse.class);
            when(request.getHeaders()).thenReturn(new HttpHeaders());
            when(request.getBody()).thenReturn(new ByteArrayOutputStream());
            doReturn(response).when(request).execute();
            when(response.getStatusCode()).thenReturn(HttpStatus.FORBIDDEN);
            when(response.getStatusText()).thenReturn("FORBIDDEN");
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.TEXT_PLAIN);
            when(response.getHeaders()).thenReturn(headers);
            doReturn(new ByteArrayInputStream("forbidden".getBytes(StandardCharsets.UTF_8))).when(response).getBody();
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

        Assertions.assertEquals("http://myserver:8443/api", httpClient.getEndpointConfiguration().getRequestUrl());
    }
}
