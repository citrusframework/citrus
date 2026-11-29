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
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicReference;

import org.citrusframework.http.interceptor.LoggingClientInterceptor;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpRequest;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class HttpEndpointConfigurationTest {

    @Test
    void testCustomRestClientPreservesBuilderSettings() {
        RecordingRequestFactory requestFactory = new RecordingRequestFactory();
        RestClient suppliedClient = RestClient.builder()
                .defaultHeader("X-Custom", "kept")
                .build();
        HttpEndpointConfiguration configuration = new HttpEndpointConfiguration();
        configuration.setRestClient(suppliedClient);
        configuration.setRequestFactory(requestFactory);

        String body = configuration.getRestClient()
                .get()
                .uri("http://localhost:8088/test")
                .retrieve()
                .toEntity(String.class)
                .getBody();

        assertEquals("ok", body);
        assertEquals("kept", requestFactory.headers.getFirst("X-Custom"));
        assertEquals(URI.create("http://localhost:8088/test"), requestFactory.uri);
        assertEquals(HttpMethod.GET, requestFactory.method);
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
        assertEquals(2, interceptors.get().size());
        assertTrue(interceptors.get().get(0) instanceof LoggingClientInterceptor);
        assertSame(customInterceptor, interceptors.get().get(1));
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
    void testDefaultAcceptHeaderDisabled() {
        RecordingRequestFactory requestFactory = new RecordingRequestFactory();
        HttpEndpointConfiguration configuration = new HttpEndpointConfiguration();
        configuration.setDefaultAcceptHeader(false);
        configuration.setRequestFactory(requestFactory);

        configuration.getRestClient()
                .post()
                .uri("http://localhost:8088/test")
                .contentType(MediaType.TEXT_PLAIN)
                .body("hello")
                .retrieve()
                .toEntity(String.class);

        assertTrue(requestFactory.headers.getAcceptCharset().isEmpty());
    }

    private static final class RecordingRequestFactory implements ClientHttpRequestFactory {

        private final HttpHeaders headers = new HttpHeaders();
        private URI uri;
        private HttpMethod method;

        @Override
        public ClientHttpRequest createRequest(URI uri, HttpMethod method) throws IOException {
            this.uri = uri;
            this.method = method;

            ClientHttpRequest request = mock(ClientHttpRequest.class);
            ClientHttpResponse response = mock(ClientHttpResponse.class);
            when(request.getHeaders()).thenReturn(headers);
            when(request.getBody()).thenReturn(new ByteArrayOutputStream());
            when(request.getMethod()).thenReturn(method);
            when(request.getURI()).thenReturn(uri);
            doReturn(response).when(request).execute();

            when(response.getStatusCode()).thenReturn(HttpStatus.OK);
            when(response.getStatusText()).thenReturn("OK");
            HttpHeaders responseHeaders = new HttpHeaders();
            responseHeaders.setContentType(MediaType.TEXT_PLAIN);
            when(response.getHeaders()).thenReturn(responseHeaders);
            doReturn(new ByteArrayInputStream("ok".getBytes(StandardCharsets.UTF_8))).when(response).getBody();
            return request;
        }
    }
}
