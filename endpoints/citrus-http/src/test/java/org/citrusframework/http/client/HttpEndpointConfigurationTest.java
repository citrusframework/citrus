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
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import com.sun.net.httpserver.HttpServer;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.io.HttpClientConnectionManager;
import org.citrusframework.http.interceptor.LoggingClientInterceptor;
import org.citrusframework.http.security.HttpSecureConnection;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.ClientHttpRequest;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class HttpEndpointConfigurationTest {

    @Test
    void testCustomRestClientPreservesBuilderSettings() {
        AtomicBoolean statusHandlerInvoked = new AtomicBoolean();
        RecordingRequestFactory requestFactory = new RecordingRequestFactory(HttpStatus.BAD_REQUEST);
        RestClient suppliedClient = RestClient.builder()
                .defaultHeader("X-Custom", "kept")
                .defaultCookie("session", "kept")
                .defaultStatusHandler(status -> status.isError(), (request, response) -> statusHandlerInvoked.set(true))
                .build();
        HttpEndpointConfiguration configuration = new HttpEndpointConfiguration();
        configuration.setRestClient(suppliedClient);
        configuration.setRequestFactory(requestFactory);

        ResponseEntity<String> response = configuration.getRestClient()
                .get()
                .uri("http://localhost:8088/test")
                .retrieve()
                .toEntity(String.class);

        assertEquals("ok", response.getBody());
        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertTrue(statusHandlerInvoked.get());
        assertEquals("kept", requestFactory.headers.getFirst("X-Custom"));
        assertEquals("session=kept", requestFactory.headers.getFirst(HttpHeaders.COOKIE));
        assertEquals(URI.create("http://localhost:8088/test"), requestFactory.uri);
        assertEquals(HttpMethod.GET, requestFactory.method);
    }

    @Test
    void testSuppliedRestClientDefersRequestFactoryUntilSecurityConfiguration() throws IOException {
        HttpClientBuilder endpointBuilder = new HttpClientBuilder();
        HttpEndpointConfiguration configuration = endpointBuilder.build().getEndpointConfiguration();
        org.apache.hc.client5.http.impl.classic.HttpClientBuilder apacheBuilder = mock(org.apache.hc.client5.http.impl.classic.HttpClientBuilder.class);
        CloseableHttpClient apacheClient = mock(CloseableHttpClient.class);
        when(apacheBuilder.build()).thenReturn(apacheClient);
        configuration.setHttpClient(apacheBuilder);

        HttpSecureConnection secureConnection = mock(HttpSecureConnection.class);
        HttpClientConnectionManager connectionManager = mock(HttpClientConnectionManager.class);
        when(secureConnection.getClientConnectionManager()).thenReturn(connectionManager);

        endpointBuilder.restClient(RestClient.builder().build());
        endpointBuilder.disableRedirectHandling(true);
        endpointBuilder.secured(secureConnection);

        assertNotNull(configuration.getRestClient());
        verify(apacheBuilder, never()).build();

        assertNotNull(configuration.getRequestFactory());
        InOrder order = inOrder(apacheBuilder);
        order.verify(apacheBuilder).disableRedirectHandling();
        order.verify(apacheBuilder).setConnectionManager(connectionManager);
        order.verify(apacheBuilder).build();
    }

    @Test
    void testSecuredConnectionInvalidatesDefaultRequestFactory() {
        HttpClientBuilder endpointBuilder = new HttpClientBuilder();
        HttpEndpointConfiguration configuration = endpointBuilder.build().getEndpointConfiguration();
        org.apache.hc.client5.http.impl.classic.HttpClientBuilder apacheBuilder = mock(org.apache.hc.client5.http.impl.classic.HttpClientBuilder.class);
        when(apacheBuilder.build()).thenReturn(mock(CloseableHttpClient.class));
        configuration.setHttpClient(apacheBuilder);
        configuration.getRequestFactory();

        HttpSecureConnection secureConnection = mock(HttpSecureConnection.class);
        when(secureConnection.getClientConnectionManager()).thenReturn(mock(HttpClientConnectionManager.class));
        endpointBuilder.secured(secureConnection);

        assertNotNull(configuration.getRequestFactory());
        verify(apacheBuilder, times(2)).build();
    }

    @Test
    void testSuppliedRestClientHonorsRedirectSettingConfiguredAfterClient() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/redirect", exchange -> {
            exchange.getResponseHeaders().add("Location", "/target");
            exchange.sendResponseHeaders(HttpStatus.FOUND.value(), -1);
            exchange.close();
        });
        server.createContext("/target", exchange -> {
            byte[] body = "redirected".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(HttpStatus.OK.value(), body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();

        try {
            HttpEndpointConfiguration configuration = new HttpEndpointConfiguration();
            configuration.setRestClient(RestClient.builder().build());
            configuration.setDisableRedirectHandling(true);

            ResponseEntity<String> response = configuration.getRestClient()
                    .get()
                    .uri("http://localhost:" + server.getAddress().getPort() + "/redirect")
                    .retrieve()
                    .toEntity(String.class);

            assertEquals(HttpStatus.FOUND, response.getStatusCode());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void testCustomRestClientMergesInterceptorsOnce() {
        ClientHttpRequestInterceptor customInterceptor = mock(ClientHttpRequestInterceptor.class);
        RestClient suppliedClient = RestClient.builder()
                .requestInterceptor(customInterceptor)
                .build();
        HttpEndpointConfiguration configuration = new HttpEndpointConfiguration();
        configuration.setRestClient(suppliedClient);
        configuration.setRestClient(suppliedClient);

        AtomicReference<List<ClientHttpRequestInterceptor>> interceptors = new AtomicReference<>();
        configuration.getRestClient().mutate().requestInterceptors(interceptors::set);

        assertNotNull(interceptors.get());
        assertEquals(3, interceptors.get().size());
        assertSame(DefaultAcceptHeaderInterceptor.INSTANCE, interceptors.get().get(0));
        assertTrue(interceptors.get().get(1) instanceof LoggingClientInterceptor);
        assertSame(customInterceptor, interceptors.get().get(2));
    }

    @Test
    void testCustomRestClientInterceptorsSurviveClientInterceptors() {
        ClientHttpRequestInterceptor customInterceptor = mock(ClientHttpRequestInterceptor.class);
        ClientHttpRequestInterceptor endpointInterceptor = mock(ClientHttpRequestInterceptor.class);
        HttpEndpointConfiguration configuration = new HttpEndpointConfiguration();
        configuration.setRestClient(RestClient.builder().requestInterceptor(customInterceptor).build());
        configuration.setClientInterceptors(List.of(endpointInterceptor));

        AtomicReference<List<ClientHttpRequestInterceptor>> interceptors = new AtomicReference<>();
        configuration.getRestClient().mutate().requestInterceptors(interceptors::set);

        assertEquals(List.of(DefaultAcceptHeaderInterceptor.INSTANCE, endpointInterceptor, customInterceptor), interceptors.get());
        assertEquals(List.of(endpointInterceptor), configuration.getClientInterceptors());
    }

    @Test
    void testConcurrentGetRestClient() throws Exception {
        HttpEndpointConfiguration configuration = new HttpEndpointConfiguration();
        int threadCount = 32;
        CyclicBarrier barrier = new CyclicBarrier(threadCount);
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        try {
            List<Future<RestClient>> futures = new ArrayList<>();
            for (int i = 0; i < threadCount; i++) {
                futures.add(executor.submit(() -> {
                    barrier.await();
                    return configuration.getRestClient();
                }));
            }

            RestClient first = null;
            for (Future<RestClient> future : futures) {
                RestClient client = future.get();
                assertNotNull(client);
                AtomicReference<List<ClientHttpRequestInterceptor>> interceptors = new AtomicReference<>();
                client.mutate().requestInterceptors(interceptors::set);
                assertTrue(interceptors.get().stream().anyMatch(LoggingClientInterceptor.class::isInstance));
                if (first == null) {
                    first = client;
                } else {
                    assertSame(client, first);
                }
            }
        } finally {
            executor.shutdown();
        }
    }

    @Test
    void testDefaultAcceptHeader() {
        RecordingRequestFactory requestFactory = new RecordingRequestFactory();
        HttpEndpointConfiguration configuration = new HttpEndpointConfiguration();
        configuration.setRequestFactory(requestFactory);

        sendTextRequest(configuration);

        assertTrue(requestFactory.headers.getAccept().contains(MediaType.ALL));
    }

    @Test
    void testDefaultAcceptHeaderDisabled() {
        RecordingRequestFactory requestFactory = new RecordingRequestFactory();
        HttpEndpointConfiguration configuration = new HttpEndpointConfiguration();
        configuration.setRequestFactory(requestFactory);
        configuration.getRestClient();
        configuration.setDefaultAcceptHeader(false);

        sendTextRequest(configuration);

        assertFalse(requestFactory.headers.containsHeader(HttpHeaders.ACCEPT));
    }

    private static void sendTextRequest(HttpEndpointConfiguration configuration) {
        configuration.getRestClient()
                .post()
                .uri("http://localhost:8088/test")
                .contentType(MediaType.TEXT_PLAIN)
                .body("hello")
                .retrieve()
                .toEntity(String.class);
    }

    private static final class RecordingRequestFactory implements ClientHttpRequestFactory {

        private HttpHeaders headers = new HttpHeaders();
        private final HttpStatus responseStatus;
        private URI uri;
        private HttpMethod method;

        private RecordingRequestFactory() {
            this(HttpStatus.OK);
        }

        private RecordingRequestFactory(HttpStatus responseStatus) {
            this.responseStatus = responseStatus;
        }

        @Override
        public ClientHttpRequest createRequest(URI uri, HttpMethod method) throws IOException {
            this.headers = new HttpHeaders();
            this.uri = uri;
            this.method = method;

            ClientHttpRequest request = mock(ClientHttpRequest.class);
            ClientHttpResponse response = mock(ClientHttpResponse.class);
            when(request.getHeaders()).thenReturn(headers);
            when(request.getBody()).thenReturn(new ByteArrayOutputStream());
            when(request.getMethod()).thenReturn(method);
            when(request.getURI()).thenReturn(uri);
            doReturn(response).when(request).execute();

            when(response.getStatusCode()).thenReturn(responseStatus);
            when(response.getStatusText()).thenReturn("OK");
            HttpHeaders responseHeaders = new HttpHeaders();
            responseHeaders.setContentType(MediaType.TEXT_PLAIN);
            when(response.getHeaders()).thenReturn(responseHeaders);
            doReturn(new ByteArrayInputStream("ok".getBytes(StandardCharsets.UTF_8))).when(response).getBody();
            return request;
        }
    }
}
