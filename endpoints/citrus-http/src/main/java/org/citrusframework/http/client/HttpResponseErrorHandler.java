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
import java.nio.charset.Charset;

import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.message.ErrorHandlingStrategy;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpRequest;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.util.FileCopyUtils;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.UnknownHttpStatusCodeException;

/**
 * @since 2.7
 */
public class HttpResponseErrorHandler implements RestClient.ResponseSpec.ErrorHandler {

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
            throw new HttpErrorPropagatingException(response.getStatusCode(), response.getStatusText(), response.getHeaders(), readBody(response), getCharset(response));
        } else if (errorHandlingStrategy == ErrorHandlingStrategy.THROWS_EXCEPTION) {
            throw createException(response);
        } else {
            throw new CitrusRuntimeException("Unsupported error strategy: " + errorHandlingStrategy);
        }
    }

    /**
     * Uses the RestClient exception factory when available, so the exception can convert its body
     * with the client message converters.
     */
    private RestClientResponseException createException(ClientHttpResponse response) throws IOException {
        if (response instanceof RestClient.RequestHeadersSpec.ConvertibleClientHttpResponse convertibleResponse) {
            return convertibleResponse.createException();
        }

        HttpStatusCode statusCode = response.getStatusCode();
        String statusText = response.getStatusText();
        HttpHeaders headers = response.getHeaders();
        byte[] body = readBody(response);
        Charset charset = getCharset(response);

        if (statusCode.is4xxClientError()) {
            return HttpClientErrorException.create(statusCode, statusText, headers, body, charset);
        } else if (statusCode.is5xxServerError()) {
            return HttpServerErrorException.create(statusCode, statusText, headers, body, charset);
        }
        return new UnknownHttpStatusCodeException(statusCode.value(), statusText, headers, body, charset);
    }

    private byte[] readBody(ClientHttpResponse response) {
        try {
            return FileCopyUtils.copyToByteArray(response.getBody());
        } catch (IOException e) {
            return new byte[0];
        }
    }

    private Charset getCharset(ClientHttpResponse response) {
        MediaType contentType = response.getHeaders().getContentType();
        return contentType != null ? contentType.getCharset() : null;
    }
}
