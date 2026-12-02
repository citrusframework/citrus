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

import java.io.IOException;
import java.util.List;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpRequest;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;

/**
 * Adds the default Accept header when neither the request nor the client defaults set one.
 * Runs as an interceptor because only then are the client's default headers merged into the request.
 */
final class DefaultAcceptHeaderInterceptor implements ClientHttpRequestInterceptor {

    static final DefaultAcceptHeaderInterceptor INSTANCE = new DefaultAcceptHeaderInterceptor();

    /** Request attribute telling whether the response is read as binary content */
    static final String BINARY_RESPONSE_ATTRIBUTE = DefaultAcceptHeaderInterceptor.class.getName() + ".binaryResponse";

    private static final List<MediaType> TEXT_MEDIA_TYPES = List.of(MediaType.APPLICATION_JSON,
            new MediaType("application", "*+json"), MediaType.TEXT_PLAIN, MediaType.ALL);

    private static final List<MediaType> BINARY_MEDIA_TYPES = List.of(MediaType.APPLICATION_OCTET_STREAM, MediaType.ALL);

    private DefaultAcceptHeaderInterceptor() {
    }

    @Override
    public ClientHttpResponse intercept(HttpRequest request, byte[] body, ClientHttpRequestExecution execution) throws IOException {
        if (!request.getHeaders().containsHeader(HttpHeaders.ACCEPT)) {
            boolean binaryResponse = Boolean.TRUE.equals(request.getAttributes().get(BINARY_RESPONSE_ATTRIBUTE));
            request.getHeaders().setAccept(binaryResponse ? BINARY_MEDIA_TYPES : TEXT_MEDIA_TYPES);
        }

        return execution.execute(request, body);
    }
}
