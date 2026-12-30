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

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Random;
import java.util.function.Consumer;
import java.util.stream.Stream;

import org.mockito.Mockito;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.HttpOutputMessage;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.http.converter.HttpMessageNotWritableException;
import org.springframework.http.converter.StringHttpMessageConverter;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.when;

/**
 * @since 2.7.5
 */
public class DelegatingHttpEntityMessageConverterTest {

    private DelegatingHttpEntityMessageConverter messageConverter = new DelegatingHttpEntityMessageConverter();

    @ParameterizedTest
    @MethodSource("readProvider")
    public void testRead(InputStream bodyInput, Object expected, MediaType contentType) throws IOException {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(contentType);

        HttpInputMessage message = Mockito.mock(HttpInputMessage.class);

        when(message.getHeaders()).thenReturn(headers);
        when(message.getBody()).thenReturn(bodyInput);

        Object converted = messageConverter.read(Object.class, message);

        if (expected instanceof byte[] expectedBytes) {
            Assertions.assertArrayEquals(expectedBytes, (byte[]) converted);
        } else {
            Assertions.assertEquals(expected.getClass(), converted.getClass());
            Assertions.assertEquals(expected, converted);
        }
    }


    @Test
    public void testIsBinaryMediaType() {
        Assertions.assertTrue(DelegatingHttpEntityMessageConverter.isBinaryMediaType(MediaType.IMAGE_PNG));
        Assertions.assertTrue(DelegatingHttpEntityMessageConverter.isBinaryMediaType(MediaType.valueOf("image/tiff")));
        Assertions.assertTrue(DelegatingHttpEntityMessageConverter.isBinaryMediaType(MediaType.valueOf("video/mp4")));
        Assertions.assertTrue(DelegatingHttpEntityMessageConverter.isBinaryMediaType(MediaType.valueOf("audio/mpeg")));
        Assertions.assertFalse(DelegatingHttpEntityMessageConverter.isBinaryMediaType(MediaType.valueOf("image/svg+xml")));
        Assertions.assertFalse(DelegatingHttpEntityMessageConverter.isBinaryMediaType(MediaType.valueOf("application/custom")));
        Assertions.assertFalse(DelegatingHttpEntityMessageConverter.isBinaryMediaType(MediaType.TEXT_PLAIN));
        Assertions.assertFalse(DelegatingHttpEntityMessageConverter.isBinaryMediaType(MediaType.ALL));
        Assertions.assertFalse(DelegatingHttpEntityMessageConverter.isBinaryMediaType(null));
    }

    @Test
    public void testReadBinaryMediaTypeWithoutByteArrayConverterFailsFast() throws IOException {
        DelegatingHttpEntityMessageConverter converter = new DelegatingHttpEntityMessageConverter(
                List.of(new StringHttpMessageConverter()), List.of(new StringHttpMessageConverter()));

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.valueOf("image/tiff"));
        HttpInputMessage message = Mockito.mock(HttpInputMessage.class);
        when(message.getHeaders()).thenReturn(headers);
        when(message.getBody()).thenReturn(new ByteArrayInputStream(new byte[] { 1, 2, 3 }));

        Assertions.assertThrows(HttpMessageNotReadableException.class, () -> converter.read(Object.class, message));
    }

    @Test
    public void testWriteBinaryBodyWithoutByteArrayConverterFailsFast() throws IOException {
        DelegatingHttpEntityMessageConverter converter = new DelegatingHttpEntityMessageConverter(
                List.of(new StringHttpMessageConverter()), List.of(new StringHttpMessageConverter()));

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.valueOf("application/custom"));
        HttpOutputMessage message = Mockito.mock(HttpOutputMessage.class);
        when(message.getHeaders()).thenReturn(headers);
        when(message.getBody()).thenReturn(new ByteArrayOutputStream());

        Assertions.assertThrows(HttpMessageNotWritableException.class,
                () -> converter.write(new byte[] { 1, 2, 3 }, MediaType.valueOf("application/custom"), message));
    }

    static Stream<Arguments> readProvider() {
        MultiValueMap<String, Object> formData = new LinkedMultiValueMap<>();
        formData.add("message", "Hello Citrus!");
        formData.add("user", "Leonard");

        byte[] imageData = new byte[25];
        new Random().nextBytes(imageData);
        byte[] pdfData = new byte[25];
        new Random().nextBytes(pdfData);

        return Stream.of(
                Arguments.of(new ByteArrayInputStream("Hello Citrus!".getBytes()), "Hello Citrus!", MediaType.TEXT_PLAIN),
                Arguments.of(new ByteArrayInputStream("{ \"message\": \"Hello Citrus!\" }".getBytes()), "{ \"message\": \"Hello Citrus!\" }", MediaType.APPLICATION_JSON),
                Arguments.of(new ByteArrayInputStream("{ \"message\": \"Hello Citrus!\" }".getBytes()), "{ \"message\": \"Hello Citrus!\" }", new MediaType("application", "json", StandardCharsets.UTF_8)),
                Arguments.of(new ByteArrayInputStream("<message>Hello Citrus!</message>".getBytes()), "<message>Hello Citrus!</message>", MediaType.APPLICATION_XML),
                Arguments.of(new ByteArrayInputStream("message=Hello+Citrus%21&user=Leonard".getBytes()), formData, MediaType.APPLICATION_FORM_URLENCODED),
                Arguments.of(new ByteArrayInputStream(pdfData), pdfData, MediaType.APPLICATION_PDF),
                Arguments.of(new ByteArrayInputStream(imageData), imageData, MediaType.APPLICATION_OCTET_STREAM),
                Arguments.of(new ByteArrayInputStream(imageData), imageData, MediaType.IMAGE_PNG),
                Arguments.of(new ByteArrayInputStream(imageData), imageData, MediaType.valueOf("image/tiff")),
                Arguments.of(new ByteArrayInputStream("<svg xmlns=\"http://www.w3.org/2000/svg\"><text>Hello Citrus!</text></svg>".getBytes()), "<svg xmlns=\"http://www.w3.org/2000/svg\"><text>Hello Citrus!</text></svg>", MediaType.valueOf("image/svg+xml")),
                Arguments.of(new ByteArrayInputStream("Hello Citrus!".getBytes()), "Hello Citrus!", new MediaType("application", "custom", StandardCharsets.UTF_8))
        );
    }

    @ParameterizedTest
    @MethodSource("writeProvider")
    public void testWrite(Object bodyOutput, Consumer<ByteArrayOutputStream> verify, MediaType contentType) throws IOException {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(contentType);

        HttpOutputMessage message = Mockito.mock(HttpOutputMessage.class);

        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        when(message.getHeaders()).thenReturn(headers);
        when(message.getBody()).thenReturn(outputStream);

        messageConverter.write(bodyOutput, contentType, message);

        verify.accept(outputStream);
    }

    static Stream<Arguments> writeProvider() {
        MultiValueMap<String, Object> formData = new LinkedMultiValueMap<>();
        formData.add("message", "Hello Citrus!");
        formData.add("user", "Leonard");

        byte[] imageData = new byte[25];
        new Random().nextBytes(imageData);
        byte[] pdfData = new byte[25];
        new Random().nextBytes(pdfData);

        return Stream.of(
                Arguments.of("Hello Citrus!", (Consumer<ByteArrayOutputStream>) outStream -> Assertions.assertEquals("Hello Citrus!", new String(outStream.toByteArray())), MediaType.TEXT_PLAIN),
                Arguments.of("{ \"message\": \"Hello Citrus!\" }", (Consumer<ByteArrayOutputStream>) outStream -> Assertions.assertEquals("{ \"message\": \"Hello Citrus!\" }", new String(outStream.toByteArray())), MediaType.APPLICATION_JSON),
                Arguments.of("{ \"message\": \"Hello Citrus!\" }", (Consumer<ByteArrayOutputStream>) outStream -> Assertions.assertEquals("{ \"message\": \"Hello Citrus!\" }", new String(outStream.toByteArray())), new MediaType("application", "json", StandardCharsets.UTF_8)),
                Arguments.of("<message>Hello Citrus!</message>", (Consumer<ByteArrayOutputStream>) outStream -> Assertions.assertEquals("<message>Hello Citrus!</message>", new String(outStream.toByteArray())), MediaType.APPLICATION_XML),
                Arguments.of(formData, (Consumer<ByteArrayOutputStream>) outStream -> Assertions.assertEquals("message=Hello+Citrus%21&user=Leonard", new String(outStream.toByteArray())), MediaType.APPLICATION_FORM_URLENCODED),
                Arguments.of(pdfData, (Consumer<ByteArrayOutputStream>) outStream -> Assertions.assertArrayEquals(pdfData, outStream.toByteArray()), MediaType.APPLICATION_PDF),
                Arguments.of(imageData, (Consumer<ByteArrayOutputStream>) outStream -> Assertions.assertArrayEquals(imageData, outStream.toByteArray()), MediaType.APPLICATION_OCTET_STREAM),
                Arguments.of(imageData, (Consumer<ByteArrayOutputStream>) outStream -> Assertions.assertArrayEquals(imageData, outStream.toByteArray()), MediaType.IMAGE_PNG),
                Arguments.of(imageData, (Consumer<ByteArrayOutputStream>) outStream -> Assertions.assertArrayEquals(imageData, outStream.toByteArray()), MediaType.valueOf("image/tiff")),
                Arguments.of(imageData, (Consumer<ByteArrayOutputStream>) outStream -> Assertions.assertArrayEquals(imageData, outStream.toByteArray()), MediaType.valueOf("application/custom")),
                Arguments.of("<svg xmlns=\"http://www.w3.org/2000/svg\"><text>Hello Citrus!</text></svg>", (Consumer<ByteArrayOutputStream>) outStream -> Assertions.assertEquals("<svg xmlns=\"http://www.w3.org/2000/svg\"><text>Hello Citrus!</text></svg>", new String(outStream.toByteArray())), MediaType.valueOf("image/svg+xml")),
                Arguments.of(new ByteArrayInputStream(imageData), (Consumer<ByteArrayOutputStream>) outStream -> Assertions.assertArrayEquals(imageData, outStream.toByteArray()), MediaType.valueOf("image/tiff")),
                Arguments.of(new ByteArrayInputStream(imageData), (Consumer<ByteArrayOutputStream>) outStream -> Assertions.assertArrayEquals(imageData, outStream.toByteArray()), MediaType.valueOf("application/custom")),
                Arguments.of(new org.citrusframework.spi.Resources.ByteArrayResource(imageData), (Consumer<ByteArrayOutputStream>) outStream -> Assertions.assertArrayEquals(imageData, outStream.toByteArray()), MediaType.valueOf("image/tiff")),
                Arguments.of(new org.citrusframework.spi.Resources.ByteArrayResource(imageData), (Consumer<ByteArrayOutputStream>) outStream -> Assertions.assertArrayEquals(imageData, outStream.toByteArray()), MediaType.valueOf("application/custom")),
                Arguments.of(formData, (Consumer<ByteArrayOutputStream>) outStream -> {
                    String body = new String(outStream.toByteArray());
                    Assertions.assertTrue(body.contains("Content-Disposition: form-data; name=\"message\""));
                    Assertions.assertTrue(body.contains("Hello Citrus!"));
                }, MediaType.MULTIPART_FORM_DATA)
        );
    }
}
