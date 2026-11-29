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
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;

import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.message.ErrorHandlingStrategy;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.http.HttpRequest;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.UnknownHttpStatusCodeException;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HttpResponseErrorHandlerTest {

    @Mock
    private HttpRequest request;

    @Mock
    private ClientHttpResponse response;

    @Test
    void testPropagatePreservesErrorResponse() throws IOException {
        HttpResponseErrorHandler handler = new HttpResponseErrorHandler(ErrorHandlingStrategy.PROPAGATE);
        byte[] body = "forbidden".getBytes(StandardCharsets.ISO_8859_1);
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-Error", "yes");
        headers.setContentType(new MediaType("text", "plain", StandardCharsets.ISO_8859_1));
        mockResponse(HttpStatus.FORBIDDEN, "FORBIDDEN", headers, body);

        HttpErrorPropagatingException exception = assertThrows(HttpErrorPropagatingException.class,
                () -> handler.handle(request, response));

        assertEquals(HttpStatus.FORBIDDEN, exception.getStatusCode());
        assertEquals("FORBIDDEN", exception.getStatusText());
        assertEquals("yes", exception.getResponseHeaders().getFirst("X-Error"));
        assertArrayEquals(body, exception.getResponseBodyAsByteArray());
        assertEquals("forbidden", exception.getResponseBodyAsString(StandardCharsets.ISO_8859_1));
    }

    @Test
    void testThrowsExceptionCreatesClientError() throws IOException {
        HttpResponseErrorHandler handler = new HttpResponseErrorHandler(ErrorHandlingStrategy.THROWS_EXCEPTION);
        byte[] body = "missing".getBytes(StandardCharsets.UTF_8);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.TEXT_PLAIN);
        mockRequest(HttpMethod.GET, URI.create("http://localhost/test?query=value"));
        mockResponse(HttpStatus.NOT_FOUND, "Not Found", headers, body);

        HttpClientErrorException exception = assertThrows(HttpClientErrorException.class,
                () -> handler.handle(request, response));

        assertInstanceOf(HttpClientErrorException.NotFound.class, exception);
        assertEquals("404 Not Found on GET request for \"http://localhost/test\": \"missing\"", exception.getMessage());
    }

    @Test
    void testThrowsExceptionCreatesServerError() throws IOException {
        HttpResponseErrorHandler handler = new HttpResponseErrorHandler(ErrorHandlingStrategy.THROWS_EXCEPTION);
        HttpHeaders headers = new HttpHeaders();
        mockRequest(HttpMethod.GET, URI.create("http://localhost/test"));
        mockResponse(HttpStatus.INTERNAL_SERVER_ERROR, "Internal Server Error", headers, new byte[0]);

        HttpServerErrorException exception = assertThrows(HttpServerErrorException.class,
                () -> handler.handle(request, response));

        assertInstanceOf(HttpServerErrorException.InternalServerError.class, exception);
        assertEquals("500 Internal Server Error on GET request for \"http://localhost/test\": [no body]", exception.getMessage());
    }

    @Test
    void testThrowsExceptionPreservesResponseMetadata() throws IOException {
        HttpResponseErrorHandler handler = new HttpResponseErrorHandler(ErrorHandlingStrategy.THROWS_EXCEPTION);
        byte[] body = "café".getBytes(StandardCharsets.ISO_8859_1);
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-Error", "yes");
        headers.setContentType(new MediaType("text", "plain", StandardCharsets.ISO_8859_1));
        mockRequest(HttpMethod.POST, URI.create("http://localhost/test"));
        mockResponse(HttpStatus.BAD_REQUEST, "Bad Request", headers, body);

        HttpClientErrorException exception = assertThrows(HttpClientErrorException.class,
                () -> handler.handle(request, response));

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        assertEquals("Bad Request", exception.getStatusText());
        assertEquals("yes", exception.getResponseHeaders().getFirst("X-Error"));
        assertArrayEquals(body, exception.getResponseBodyAsByteArray());
        assertEquals("café", exception.getResponseBodyAsString());
        assertEquals("café", exception.getResponseBodyAsString(StandardCharsets.ISO_8859_1));
        assertTrue(exception.getMessage().contains("café"));
    }

    @Test
    void testThrowsExceptionCreatesUnknownStatusError() throws IOException {
        HttpResponseErrorHandler handler = new HttpResponseErrorHandler(ErrorHandlingStrategy.THROWS_EXCEPTION);
        byte[] body = "redirect".getBytes(StandardCharsets.UTF_8);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.TEXT_PLAIN);
        mockRequest(HttpMethod.GET, URI.create("http://localhost/test"));
        mockResponse(HttpStatusCode.valueOf(302), "Found", headers, body);

        UnknownHttpStatusCodeException exception = assertThrows(UnknownHttpStatusCodeException.class,
                () -> handler.handle(request, response));

        assertEquals(302, exception.getStatusCode().value());
        assertEquals("Found", exception.getStatusText());
        assertArrayEquals(body, exception.getResponseBodyAsByteArray());
        assertEquals("302 Found on GET request for \"http://localhost/test\": \"redirect\"", exception.getMessage());
    }

    @Test
    void testBodyReadFailureUsesEmptyBody() throws IOException {
        HttpResponseErrorHandler handler = new HttpResponseErrorHandler(ErrorHandlingStrategy.THROWS_EXCEPTION);
        HttpHeaders headers = new HttpHeaders();
        mockRequest(HttpMethod.GET, URI.create("http://localhost/test"));
        when(response.getStatusCode()).thenReturn(HttpStatus.INTERNAL_SERVER_ERROR);
        when(response.getStatusText()).thenReturn("Internal Server Error");
        when(response.getHeaders()).thenReturn(headers);
        when(response.getBody()).thenThrow(new IOException("read failed"));

        HttpServerErrorException exception = assertThrows(HttpServerErrorException.class,
                () -> handler.handle(request, response));

        assertArrayEquals(new byte[0], exception.getResponseBodyAsByteArray());
        assertEquals("500 Internal Server Error on GET request for \"http://localhost/test\": [no body]", exception.getMessage());
    }

    @Test
    void testUnsupportedErrorStrategy() {
        HttpResponseErrorHandler handler = new HttpResponseErrorHandler(null);

        CitrusRuntimeException exception = assertThrows(CitrusRuntimeException.class,
                () -> handler.handle(request, response));

        assertEquals("Unsupported error strategy: null", exception.getMessage());
    }

    private void mockRequest(HttpMethod method, URI uri) {
        when(request.getMethod()).thenReturn(method);
        when(request.getURI()).thenReturn(uri);
    }

    private void mockResponse(HttpStatusCode status, String statusText, HttpHeaders headers, byte[] body) throws IOException {
        when(response.getStatusCode()).thenReturn(status);
        when(response.getStatusText()).thenReturn(statusText);
        when(response.getHeaders()).thenReturn(headers);
        when(response.getBody()).thenReturn(new ByteArrayInputStream(body));
    }
}
