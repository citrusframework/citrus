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

package org.citrusframework.http.message;

import org.citrusframework.spi.Resource;
import org.springframework.core.ResolvableType;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.HttpOutputMessage;
import org.springframework.http.MediaType;
import org.springframework.http.converter.AbstractHttpMessageConverter;
import org.springframework.http.converter.ByteArrayHttpMessageConverter;
import org.springframework.http.converter.FormHttpMessageConverter;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.http.converter.HttpMessageNotWritableException;
import org.springframework.http.converter.StringHttpMessageConverter;
import org.springframework.http.converter.HttpMessageConverters;
import org.springframework.http.converter.multipart.MultipartHttpMessageConverter;
import org.springframework.util.MultiValueMap;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import static java.lang.String.format;
import static java.util.Arrays.asList;
import static org.citrusframework.util.TypeConversionUtils.convertIfNecessary;
import static org.springframework.http.MediaType.valueOf;

/**
 * @since 2.7.5
 */
public class DelegatingHttpEntityMessageConverter extends AbstractHttpMessageConverter<Object> {

    private final List<HttpMessageConverter<?>> requestMessageConverters;
    private final List<HttpMessageConverter<?>> responseMessageConverters;

    private HttpMessageConverter<?> defaultRequestMessageConverter;
    private HttpMessageConverter<?> defaultResponseMessageConverter;

    /**
     * Default constructor initializing default delegate message converters.
     */
    public DelegatingHttpEntityMessageConverter() {
        this(new ArrayList<>(), new ArrayList<>());
    }

    /**
     * Constructor using delegating message converters.
     * @param requestMessageConverters
     * @param responseMessageConverters
     */
    public DelegatingHttpEntityMessageConverter(List<HttpMessageConverter<?>> requestMessageConverters, List<HttpMessageConverter<?>> responseMessageConverters) {
        super(MediaType.ALL);

        ByteArrayHttpMessageConverter byteArrayHttpMessageConverter = new ByteArrayHttpMessageConverter();
        byteArrayHttpMessageConverter.setSupportedMediaTypes(
                asList(
                        MediaType.APPLICATION_OCTET_STREAM,
                        MediaType.APPLICATION_PDF,
                        MediaType.IMAGE_GIF,
                        MediaType.IMAGE_JPEG,
                        MediaType.IMAGE_PNG,
                        valueOf("application/zip")
                )
        );

        if (requestMessageConverters.isEmpty()) {
            requestMessageConverters.add(byteArrayHttpMessageConverter);
            requestMessageConverters.add(new StringHttpMessageConverter());
            requestMessageConverters.add(new FormHttpMessageConverter());
            requestMessageConverters.add(new MultipartHttpMessageConverter(defaultMultipartPartConverters()));
        }

        if (responseMessageConverters.isEmpty()) {
            responseMessageConverters.add(byteArrayHttpMessageConverter);
            StringHttpMessageConverter stringHttpMessageConverter = new StringHttpMessageConverter();
            stringHttpMessageConverter.setWriteAcceptCharset(false);
            responseMessageConverters.add(stringHttpMessageConverter);
            responseMessageConverters.add(new FormHttpMessageConverter());
            responseMessageConverters.add(new MultipartHttpMessageConverter(defaultMultipartPartConverters()));
        }

        this.requestMessageConverters = requestMessageConverters;
        this.responseMessageConverters = responseMessageConverters;

        this.defaultRequestMessageConverter = new StringHttpMessageConverter();
        this.defaultResponseMessageConverter = new StringHttpMessageConverter();
        ((StringHttpMessageConverter)this.defaultResponseMessageConverter).setWriteAcceptCharset(false);
    }

    @Override
    protected boolean supports(Class<?> clazz) {
        return true;
    }

    @Override
    protected Object readInternal(Class<?> clazz, HttpInputMessage inputMessage) throws IOException, HttpMessageNotReadableException {
        Optional<HttpMessageConverter<?>> matchingConverter = requestMessageConverters.stream()
                                .filter(converter -> converter.getSupportedMediaTypes()
                                                                .stream()
                                                                .filter(mediaType -> !mediaType.equals(MediaType.ALL))
                                                                .anyMatch(mediaType -> mediaType.equals(inputMessage.getHeaders().getContentType())))
                                .findFirst();

        HttpMessageConverter<?> delegate;
        if (matchingConverter.isPresent()) {
            delegate = matchingConverter.get();
        } else if (isBinaryMediaType(inputMessage.getHeaders().getContentType())) {
            delegate = findByteArrayConverter(requestMessageConverters)
                    .orElseThrow(() -> new HttpMessageNotReadableException(format("Failed to read binary content type '%s' - no ByteArrayHttpMessageConverter available", inputMessage.getHeaders().getContentType()), inputMessage));
        } else {
            delegate = defaultRequestMessageConverter;
        }

        if (delegate instanceof ByteArrayHttpMessageConverter) {
            return ((ByteArrayHttpMessageConverter)delegate).read(byte[].class, inputMessage);
        } else if (delegate instanceof StringHttpMessageConverter) {
            return ((StringHttpMessageConverter)delegate).read(String.class, inputMessage);
        } else if (delegate instanceof FormHttpMessageConverter) {
            return ((FormHttpMessageConverter)delegate).read(MultiValueMap.class, inputMessage);
        } else if (delegate instanceof MultipartHttpMessageConverter multipartHttpMessageConverter) {
            return multipartHttpMessageConverter.read(ResolvableType.forClass(MultiValueMap.class), inputMessage, null);
        } else {
            return delegate.read(null, inputMessage);
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    protected void writeInternal(Object responseBody, HttpOutputMessage outputMessage) throws IOException, HttpMessageNotWritableException {
        if (responseBody instanceof InputStream inputStream) {
            streamBody(inputStream, outputMessage);
            return;
        } else if (responseBody instanceof Resource resource) {
            try (InputStream inputStream = resource.getInputStream()) {
                streamBody(inputStream, outputMessage);
            }
            return;
        } else if (responseBody instanceof org.springframework.core.io.Resource springResource) {
            try (InputStream inputStream = springResource.getInputStream()) {
                streamBody(inputStream, outputMessage);
            }
            return;
        }

        Optional<HttpMessageConverter<?>> matchingConverter = responseMessageConverters.stream()
                .filter(converter -> converter.getSupportedMediaTypes()
                        .stream()
                        .filter(mediaType -> !mediaType.equals(MediaType.ALL))
                        .anyMatch(mediaType -> mediaType.equals(outputMessage.getHeaders().getContentType())))
                .findFirst();

        HttpMessageConverter<?> delegate;
        if (matchingConverter.isPresent()) {
            delegate = matchingConverter.get();
        } else if (isBinaryBody(responseBody)) {
            delegate = findByteArrayConverter(responseMessageConverters)
                    .orElseThrow(() -> new HttpMessageNotWritableException(format("Failed to write binary body for content type '%s' - no ByteArrayHttpMessageConverter available", outputMessage.getHeaders().getContentType())));
        } else {
            delegate = defaultResponseMessageConverter;
        }

        switch (delegate) {
            case ByteArrayHttpMessageConverter byteArrayHttpMessageConverter ->
                    byteArrayHttpMessageConverter.write(convertIfNecessary(responseBody, byte[].class), outputMessage.getHeaders().getContentType(), outputMessage);
            case StringHttpMessageConverter stringHttpMessageConverter ->
                    stringHttpMessageConverter.write(convertIfNecessary(responseBody, String.class), outputMessage.getHeaders().getContentType(), outputMessage);
            case FormHttpMessageConverter formHttpMessageConverter ->
                    formHttpMessageConverter.write(convertIfNecessary(responseBody, MultiValueMap.class), outputMessage.getHeaders().getContentType(), outputMessage);
            case MultipartHttpMessageConverter multipartHttpMessageConverter -> {
                Object multipartBody = convertIfNecessary(responseBody, MultiValueMap.class);
                if (!(multipartBody instanceof MultiValueMap<?, ?>)) {
                    throw new HttpMessageNotWritableException(format("Failed to convert body to multipart for contentType '%s'", outputMessage.getHeaders().getContentType()));
                }
                multipartHttpMessageConverter.write((MultiValueMap<String, ?>) multipartBody, outputMessage.getHeaders().getContentType(), outputMessage);
            }
            case null, default ->
                    throw new HttpMessageNotWritableException(format("Failed to find proper message converter for contentType '%s'", outputMessage.getHeaders().getContentType()));
        }
    }

    private static HttpMessageConverters defaultMultipartPartConverters() {
        return HttpMessageConverters.forClient().registerDefaults().build();
    }

    private static void streamBody(InputStream inputStream, HttpOutputMessage outputMessage) throws IOException {
        try (inputStream) {
            inputStream.transferTo(outputMessage.getBody());
        }
    }

    private static boolean isBinaryBody(Object responseBody) {
        return responseBody instanceof byte[] || responseBody instanceof InputStream || responseBody instanceof Resource;
    }

    private static java.util.Optional<HttpMessageConverter<?>> findByteArrayConverter(List<HttpMessageConverter<?>> converters) {
        return converters.stream()
                .filter(ByteArrayHttpMessageConverter.class::isInstance)
                .findFirst();
    }

    /**
     * Whether media type is inherently binary (image, audio or video), regardless of
     * explicit binary media type registration on the endpoint. Unknown application
     * types stay textual by default and need binary media type registration to be
     * treated as raw bytes. Textual types using a structured syntax suffix (such as
     * image/svg+xml) are not considered binary.
     */
    public static boolean isBinaryMediaType(MediaType mediaType) {
        if (mediaType == null) {
            return false;
        }
        String type = mediaType.getType();
        boolean binaryType = "image".equalsIgnoreCase(type) || "audio".equalsIgnoreCase(type) || "video".equalsIgnoreCase(type);
        String subtype = mediaType.getSubtype();
        return binaryType && (subtype == null || !subtype.toLowerCase(Locale.ROOT).endsWith("+xml"));
    }

    /**
     * Sets the binaryMediaTypes.
     *
     * @param binaryMediaTypes
     */
    public void setBinaryMediaTypes(List<MediaType> binaryMediaTypes) {
        requestMessageConverters.stream()
                                .filter(converter -> converter instanceof ByteArrayHttpMessageConverter)
                                .map(ByteArrayHttpMessageConverter.class::cast)
                                .forEach(converter -> converter.setSupportedMediaTypes(binaryMediaTypes));

        responseMessageConverters.stream()
                                .filter(converter -> converter instanceof ByteArrayHttpMessageConverter)
                                .map(ByteArrayHttpMessageConverter.class::cast)
                                .forEach(converter -> converter.setSupportedMediaTypes(binaryMediaTypes));
    }
}
