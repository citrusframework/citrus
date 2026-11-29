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

import jakarta.annotation.Nullable;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.message.ErrorHandlingStrategy;
import org.springframework.core.log.LogFormatUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpRequest;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.util.FileCopyUtils;
import org.springframework.util.ObjectUtils;
import org.springframework.web.client.DefaultResponseErrorHandler;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.UnknownHttpStatusCodeException;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

/**
 * @since 2.7
 */
public class HttpResponseErrorHandler extends DefaultResponseErrorHandler implements RestClient.ResponseSpec.ErrorHandler {

    private final ErrorHandlingStrategy errorHandlingStrategy;

    /**
     * Default constructor using error handling strategy.
     */
    public HttpResponseErrorHandler(ErrorHandlingStrategy errorHandlingStrategy) {
        this.errorHandlingStrategy = errorHandlingStrategy;
    }

    @Override
    public void handle(HttpRequest request, ClientHttpResponse response) throws IOException {
        if (errorHandlingStrategy == ErrorHandlingStrategy.PROPAGATE) {
            throw new HttpErrorPropagatingException(response.getStatusCode(), response.getStatusText(), response.getHeaders(), readBody(response), getResponseCharset(response));
        } else if (errorHandlingStrategy == ErrorHandlingStrategy.THROWS_EXCEPTION) {
            HttpStatusCode statusCode = response.getStatusCode();
            String statusText = response.getStatusText();
            HttpHeaders headers = response.getHeaders();
            byte[] body = readBody(response);
            Charset charset = getResponseCharset(response);
            String message = getErrorMessage(statusCode, statusText, body, charset, request.getURI(), request.getMethod());

            if (statusCode.is4xxClientError()) {
                throw HttpClientErrorException.create(message, statusCode, statusText, headers, body, charset);
            } else if (statusCode.is5xxServerError()) {
                throw HttpServerErrorException.create(message, statusCode, statusText, headers, body, charset);
            } else {
                throw new UnknownHttpStatusCodeException(message, statusCode.value(), statusText, headers, body, charset);
            }
        } else {
            throw new CitrusRuntimeException("Unsupported error strategy: " + errorHandlingStrategy);
        }
    }

    private byte[] readBody(ClientHttpResponse response) {
        try {
            return FileCopyUtils.copyToByteArray(response.getBody());
        } catch (IOException ignored) {
            return new byte[0];
        }
    }

    private Charset getResponseCharset(ClientHttpResponse response) {
        MediaType contentType = response.getHeaders().getContentType();
        return contentType != null ? contentType.getCharset() : null;
    }

    private String getErrorMessage(HttpStatusCode statusCode, String statusText, byte[] body, @Nullable Charset charset,
                                   @Nullable URI uri, @Nullable HttpMethod method) {
        StringBuilder message = new StringBuilder(statusCode.value() + " " + statusText);
        if (method != null) {
            message.append(" on ").append(method).append(" request");
        }
        if (uri != null) {
            message.append(" for \"");
            String uriString = uri.toString();
            int queryIndex = uriString.indexOf('?');
            message.append(queryIndex != -1 ? uriString.substring(0, queryIndex) : uriString);
            message.append("\"");
        }
        message.append(": ");
        if (ObjectUtils.isEmpty(body)) {
            message.append("[no body]");
        } else {
            Charset bodyCharset = charset != null ? charset : StandardCharsets.UTF_8;
            message.append(LogFormatUtils.formatValue(new String(body, bodyCharset), -1, true));
        }
        return message.toString();
    }

    @Override
    protected void handleError(ClientHttpResponse response, HttpStatusCode statusCode, @Nullable URI url, @Nullable HttpMethod method) throws IOException {
        if (errorHandlingStrategy.equals(ErrorHandlingStrategy.PROPAGATE)) {
            throw new HttpErrorPropagatingException(response.getStatusCode(), response.getStatusText(), response.getHeaders(), getResponseBody(response), getCharset(response));
        } else if (errorHandlingStrategy.equals(ErrorHandlingStrategy.THROWS_EXCEPTION)) {
            super.handleError(response, statusCode, url, method);
        } else {
            throw new CitrusRuntimeException("Unsupported error strategy: " + errorHandlingStrategy);
        }
    }
}
