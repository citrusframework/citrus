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
import java.io.InputStream;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import jakarta.servlet.http.Cookie;
import org.citrusframework.context.TestContext;
import org.citrusframework.http.client.HttpEndpointConfiguration;
import org.citrusframework.message.DefaultMessage;
import org.citrusframework.message.MessageType;
import org.citrusframework.spi.Resources;
import org.citrusframework.message.Message;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.integration.mapping.HeaderMapper;
import org.springframework.messaging.MessageHeaders;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class HttpMessageConverterTest {
    private CookieConverter cookieConverterMock;
    private HttpMessageConverter messageConverter;

    private HttpEndpointConfiguration endpointConfiguration;
    private TestContext testContext = new TestContext();
    private HttpMessage message;

    private final String payload = "Hello World!";

    @BeforeEach
    public void setUp() {
        cookieConverterMock = mock(CookieConverter.class);
        messageConverter = new HttpMessageConverter(cookieConverterMock);

        endpointConfiguration = new HttpEndpointConfiguration();
        testContext = new TestContext();
        message = new HttpMessage();
    }

    @Test
    public void testDefaultMessageIsConvertedOnOutbound() {
        // GIVEN
        Message message = new DefaultMessage(payload);

        // WHEN
        final HttpEntity<?> httpEntity = messageConverter.convertOutbound(message, endpointConfiguration, testContext);

        // THEN
        assertEquals(payload, httpEntity.getBody());
    }

    @Test
    public void testResourcePayloadIsConvertedOnOutbound() {
        // GIVEN
        byte[] binaryData = new byte[] {0x00, 0x01, 0x02, (byte) 0xFF};
        Message message = new DefaultMessage(new Resources.ByteArrayResource(binaryData));

        // WHEN
        final HttpEntity<?> httpEntity = messageConverter.convertOutbound(message, endpointConfiguration, testContext);

        // THEN
        Assertions.assertArrayEquals(binaryData, (byte[]) httpEntity.getBody());
    }

    @Test
    public void testBinaryMessageTypeConvertsStringPayloadToBytesOnOutbound() {
        // GIVEN
        Message message = new DefaultMessage("Hello Citrus!");
        message.setType(MessageType.BINARY.name());

        // WHEN
        final HttpEntity<?> httpEntity = messageConverter.convertOutbound(message, endpointConfiguration, testContext);

        // THEN
        Assertions.assertEquals(byte[].class, httpEntity.getBody().getClass());
    }

    @Test
    public void testStreamMessageTypeKeepsResourcePayloadOnOutbound() {
        // GIVEN
        byte[] binaryData = new byte[] {0x00, 0x01, 0x02, (byte) 0xFF};
        Resources.ByteArrayResource resource = new Resources.ByteArrayResource(binaryData);
        Message message = new DefaultMessage(resource);
        message.setType(MessageType.STREAM.name());

        // WHEN
        final HttpEntity<?> httpEntity = messageConverter.convertOutbound(message, endpointConfiguration, testContext);

        // THEN
        Assertions.assertSame(resource, httpEntity.getBody());
    }

    @Test
    public void testStreamMessageTypeKeepsInputStreamPayloadOnOutbound() throws Exception {
        // GIVEN
        byte[] binaryData = new byte[] {0x00, 0x01, 0x02, (byte) 0xFF};
        InputStream inputStream = new ByteArrayInputStream(binaryData);
        Message message = new DefaultMessage(inputStream);
        message.setType(MessageType.STREAM.name());

        // WHEN
        final HttpEntity<?> httpEntity = messageConverter.convertOutbound(message, endpointConfiguration, testContext);

        // THEN
        Assertions.assertEquals(InputStreamResource.class, httpEntity.getBody().getClass());
        Assertions.assertArrayEquals(binaryData, ((InputStreamResource) httpEntity.getBody()).getInputStream().readAllBytes());
    }

    @Test
    public void testNonStreamMessageResourcePayloadIsConvertedOnOutbound() {
        // GIVEN
        byte[] binaryData = new byte[] {0x00, 0x01, 0x02, (byte) 0xFF};
        Message message = new DefaultMessage(new Resources.ByteArrayResource(binaryData));
        message.setType(MessageType.JSON.name());

        // WHEN
        final HttpEntity<?> httpEntity = messageConverter.convertOutbound(message, endpointConfiguration, testContext);

        // THEN
        Assertions.assertArrayEquals(binaryData, (byte[]) httpEntity.getBody());
    }

    @Test
    public void testHttpMessageCookiesArePreservedOnOutbound() {
        // GIVEN
        Cookie cookie = new Cookie("foo", "bar");
        message.cookie(cookie);

        String expectedCookie = "foo=bar";

        // WHEN
        final HttpEntity<?> httpEntity = messageConverter.convertOutbound(message, endpointConfiguration, testContext);

        // THEN
        final List<String> cookies = httpEntity.getHeaders().get("Cookie");
        assert cookies != null;
        assertEquals(1, cookies.size());
        assertEquals(expectedCookie, cookies.get(0));
    }

    @Test
    public void testHttpMessageCookiesValuesAreReplacedOnOutbound() {
        // GIVEN
        Cookie cookie = new Cookie("foo", "${foobar}");
        message.cookie(cookie);

        testContext.setVariable("foobar", "bar");

        String expectedCookie = "foo=bar";

        // WHEN
        final HttpEntity<?> httpEntity = messageConverter.convertOutbound(message, endpointConfiguration, testContext);

        // THEN
        final List<String> cookies = httpEntity.getHeaders().get("Cookie");
        assert cookies != null;
        assertEquals(1, cookies.size());
        assertEquals(expectedCookie, cookies.get(0));
    }

    @Test
    public void testHttpMessageHeadersAreReplacedOnOutbound() {
        // GIVEN
        message.header("foo", "bar");

        // WHEN
        final HttpEntity<?> httpEntity = messageConverter.convertOutbound(message, endpointConfiguration, testContext);

        // THEN
        final List<String> fooHeader = httpEntity.getHeaders().get("foo");
        assert fooHeader != null;
        assertEquals(1, fooHeader.size());
        assertEquals("bar", fooHeader.get(0));
    }

    @Test
    public void testHttpContentTypeIsPresent() {
        // GIVEN
        endpointConfiguration.setContentType("foobar");

        // WHEN
        final HttpEntity<?> httpEntity = messageConverter.convertOutbound(message, endpointConfiguration, testContext);

        // THEN
        final List<String> contentTypeHeader = httpEntity.getHeaders().get(HttpMessageHeaders.HTTP_CONTENT_TYPE);
        assert contentTypeHeader != null;
        assertEquals(1, contentTypeHeader.size());
        assertEquals("foobar;charset=UTF-8", contentTypeHeader.get(0));
    }

    @Test
    public void testHttpContentTypeContainsAlteredCharsetIsPresent() {
        // GIVEN
        endpointConfiguration.setContentType("foobar");
        endpointConfiguration.setCharset("whatever");

        // WHEN
        final HttpEntity<?> httpEntity = messageConverter.convertOutbound(message, endpointConfiguration, testContext);

        // THEN
        final List<String> contentTypeHeader = httpEntity.getHeaders().get(HttpMessageHeaders.HTTP_CONTENT_TYPE);
        assert contentTypeHeader != null;
        assertEquals(1, contentTypeHeader.size());
        assertEquals("foobar;charset=whatever", contentTypeHeader.get(0));
    }

    @Test
    public void testHttpContentTypeCharsetIsMissingWhenEmptyIsPresent() {
        // GIVEN
        endpointConfiguration.setContentType("foobar");
        endpointConfiguration.setCharset("");

        // WHEN
        final HttpEntity<?> httpEntity = messageConverter.convertOutbound(message, endpointConfiguration, testContext);

        // THEN
        final List<String> contentTypeHeader = httpEntity.getHeaders().get(HttpMessageHeaders.HTTP_CONTENT_TYPE);
        assert contentTypeHeader != null;
        assertEquals(1, contentTypeHeader.size());
        assertEquals("foobar", contentTypeHeader.get(0));
    }

    static Stream<HttpMethod> bodylessRequestMethods() {
        return Stream.of(
            HttpMethod.GET,
            HttpMethod.HEAD,
            HttpMethod.OPTIONS,
            HttpMethod.TRACE
        );
    }

    static Stream<HttpMethod> bodyRequestMethods() {
        return Stream.of(
            HttpMethod.POST,
            HttpMethod.PUT,
            HttpMethod.DELETE,
            HttpMethod.PATCH
        );
    }

    @ParameterizedTest
    @MethodSource("bodylessRequestMethods")
    public void testHttpContentTypeIsNotSetForBodylessRequestMethodsOnOutbound(HttpMethod method) {
        // GIVEN
        message.setHeader(HttpMessageHeaders.HTTP_REQUEST_METHOD, method);
        message.setPayload(payload);

        // WHEN
        final HttpEntity<?> httpEntity = messageConverter.convertOutbound(message, endpointConfiguration, testContext);

        // THEN
        assertNull(httpEntity.getHeaders().getFirst(HttpMessageHeaders.HTTP_CONTENT_TYPE));
    }

    @ParameterizedTest
    @MethodSource("bodyRequestMethods")
    public void testHttpContentTypeIsSetForBodyRequestMethodsOnOutbound(HttpMethod method) {
        // GIVEN
        message.setHeader(HttpMessageHeaders.HTTP_REQUEST_METHOD, method);
        message.setPayload(payload);

        // WHEN
        final HttpEntity<?> httpEntity = messageConverter.convertOutbound(message, endpointConfiguration, testContext);

        // THEN
        assertEquals("text/plain;charset=UTF-8", httpEntity.getHeaders().getFirst(HttpMessageHeaders.HTTP_CONTENT_TYPE));
    }

    @Test
    public void testExplicitHttpContentTypeIsPreservedForGetOnOutbound() {
        // GIVEN
        message.setHeader(HttpMessageHeaders.HTTP_REQUEST_METHOD, HttpMethod.GET);
        message.setHeader(HttpMessageHeaders.HTTP_CONTENT_TYPE, "application/json");
        message.setPayload(payload);

        // WHEN
        final HttpEntity<?> httpEntity = messageConverter.convertOutbound(message, endpointConfiguration, testContext);

        // THEN
        assertEquals("application/json", httpEntity.getHeaders().getFirst(HttpMessageHeaders.HTTP_CONTENT_TYPE));
        assertNull(httpEntity.getBody());
    }

    @Test
    public void testHttpContentTypeIsSetForResponseWithoutExplicitContentType() {
        // GIVEN
        message.setHeader(HttpMessageHeaders.HTTP_STATUS_CODE, "200");
        message.setHeader(HttpMessageHeaders.HTTP_REQUEST_METHOD, HttpMethod.GET);

        // WHEN
        final HttpEntity<?> httpEntity = messageConverter.convertOutbound(message, endpointConfiguration, testContext);

        // THEN
        assertTrue(httpEntity instanceof ResponseEntity<?>);
        assertEquals("text/plain;charset=UTF-8", httpEntity.getHeaders().getFirst(HttpMessageHeaders.HTTP_CONTENT_TYPE));
    }

    @Test
    public void testHttpMethodBodyIsSetForPostOnOutbound() {
        // GIVEN
        message.setHeader(HttpMessageHeaders.HTTP_REQUEST_METHOD, HttpMethod.POST);
        message.setPayload(payload);

        // WHEN
        final HttpEntity<?> httpEntity = messageConverter.convertOutbound(message, endpointConfiguration, testContext);

        // THEN
        assertEquals(payload, httpEntity.getBody());
    }

    @Test
    public void testHttpMethodBodyIsSetForPutOnOutbound() {
        // GIVEN
        message.setHeader(HttpMessageHeaders.HTTP_REQUEST_METHOD, HttpMethod.PUT);
        message.setPayload(payload);

        // WHEN
        final HttpEntity<?> httpEntity = messageConverter.convertOutbound(message, endpointConfiguration, testContext);

        // THEN
        assertEquals(payload, httpEntity.getBody());
    }

    @Test
    public void testHttpMethodBodyIsSetForDeleteOnOutbound() {
        // GIVEN
        message.setHeader(HttpMessageHeaders.HTTP_REQUEST_METHOD, HttpMethod.DELETE);
        message.setPayload(payload);

        // WHEN
        final HttpEntity<?> httpEntity = messageConverter.convertOutbound(message, endpointConfiguration, testContext);

        // THEN
        assertEquals(payload, httpEntity.getBody());
    }

    @Test
    public void testHttpMethodBodyIsSetForPatchOnOutbound() {
        // GIVEN
        message.setHeader(HttpMessageHeaders.HTTP_REQUEST_METHOD, HttpMethod.PATCH);
        message.setPayload(payload);

        // WHEN
        final HttpEntity<?> httpEntity = messageConverter.convertOutbound(message, endpointConfiguration, testContext);

        // THEN
        assertEquals(payload, httpEntity.getBody());
    }

    @Test
    public void testHttpMethodBodyIsNotSetForGetOnOutbound() {
        // GIVEN
        message.setHeader(HttpMessageHeaders.HTTP_REQUEST_METHOD, HttpMethod.GET);
        message.setPayload(payload);

        // WHEN
        final HttpEntity<?> httpEntity = messageConverter.convertOutbound(message, endpointConfiguration, testContext);

        // THEN
        assertNull(httpEntity.getBody());
    }

    @Test
    public void testHttpMethodBodyIsNotSetForHeadOnOutbound() {
        // GIVEN
        message.setHeader(HttpMessageHeaders.HTTP_REQUEST_METHOD, HttpMethod.HEAD);
        message.setPayload(payload);

        // WHEN
        final HttpEntity<?> httpEntity = messageConverter.convertOutbound(message, endpointConfiguration, testContext);

        // THEN
        assertNull(httpEntity.getBody());
    }

    @Test
    public void testHttpMethodBodyIsNotSetForOptionsOnOutbound() {
        // GIVEN
        message.setHeader(HttpMessageHeaders.HTTP_REQUEST_METHOD, HttpMethod.OPTIONS);
        message.setPayload(payload);

        // WHEN
        final HttpEntity<?> httpEntity = messageConverter.convertOutbound(message, endpointConfiguration, testContext);

        // THEN
        assertNull(httpEntity.getBody());
    }

    @Test
    public void testHttpMethodBodyIsNotSetForTraceOnOutbound() {
        // GIVEN
        message.setHeader(HttpMessageHeaders.HTTP_REQUEST_METHOD, HttpMethod.TRACE);
        message.setPayload(payload);

        // WHEN
        final HttpEntity<?> httpEntity = messageConverter.convertOutbound(message, endpointConfiguration, testContext);

        // THEN
        assertNull(httpEntity.getBody());
    }

    @Test
    public void testHttpMessageWithStatusCodeContainsCookiesOnOutbound() {
        // GIVEN
        message.setHeader(HttpMessageHeaders.HTTP_STATUS_CODE, "200");

        Cookie cookie = new Cookie("foo", "bar");
        message.cookie(cookie);

        String expectedCookie = "foo=bar";

        // WHEN
        final HttpEntity<?> httpEntity = messageConverter.convertOutbound(message, endpointConfiguration, testContext);

        // THEN
        final List<String> cookies = httpEntity.getHeaders().get("Cookie");
        assert cookies != null;
        assertEquals(1, cookies.size());
        assertEquals(expectedCookie, cookies.get(0));
    }

    @Test
    public void testCustomStatusCodeIsSetOnOutbound() {
        // GIVEN
        message.setHeader(HttpMessageHeaders.HTTP_STATUS_CODE, "555");

        // WHEN
        final HttpEntity<?> httpEntity = messageConverter.convertOutbound(message, endpointConfiguration, testContext);

        // THEN
        assertEquals(HttpStatusCode.valueOf(555), ((ResponseEntity<?>) httpEntity).getStatusCode());
    }

    @Test
    public void testSpringIntegrationHeaderMapperIsUsedOnOutbound() {
        // GIVEN
        @SuppressWarnings("unchecked")
        HeaderMapper<HttpHeaders> headersHeaderMapperMock = (HeaderMapper<HttpHeaders>) mock(HeaderMapper.class);
        endpointConfiguration.setHeaderMapper(headersHeaderMapperMock);

        // WHEN
        messageConverter.convertOutbound(new HttpMessage(), endpointConfiguration, testContext);

        // THEN
        verify(headersHeaderMapperMock).fromHeaders(any(MessageHeaders.class), any(HttpHeaders.class));
    }

    @Test
    public void testSpringIntegrationHeaderMapperResultIsSetOnInbound() {
        // GIVEN
        final Map<String, Object> expectedHeaderMap = new HashMap<>();
        expectedHeaderMap.put("foo", "bar");

        @SuppressWarnings("unchecked")
        HeaderMapper<HttpHeaders> headersHeaderMapperMock = (HeaderMapper<HttpHeaders>) mock(HeaderMapper.class);
        when(headersHeaderMapperMock.toHeaders(any(HttpHeaders.class))).thenReturn(expectedHeaderMap);

        endpointConfiguration.setHeaderMapper(headersHeaderMapperMock);

        // WHEN
        final HttpMessage httpMessage = messageConverter.convertInbound(HttpEntity.EMPTY, endpointConfiguration, testContext);

        // THEN
        assertEquals("bar", httpMessage.getHeaders().get("foo"));
    }

    @Test
    public void testCorrelationIdHeaderIsCopiedOnOutbound() {
        // GIVEN
        message.setHeader("correlationId", "my-correlation-id");

        // WHEN
        final HttpEntity<?> httpEntity = messageConverter.convertOutbound(message, endpointConfiguration, testContext);

        // THEN
        assertEquals("my-correlation-id", httpEntity.getHeaders().getFirst("correlationId"));
    }

    @Test
    public void testCitrusDefaultHeaderAreSetOnInbound() {
        // WHEN
        final HttpMessage httpMessage = messageConverter.convertInbound(HttpEntity.EMPTY, endpointConfiguration, testContext);

        // THEN
        assertTrue(httpMessage.getHeaders().containsKey("citrus_message_id"));
        assertTrue(httpMessage.getHeaders().containsKey("citrus_message_timestamp"));
    }

    @Test
    public void testHttpEntityMessageBodyIsPreservedOnInbound() {
        // GIVEN
        final HttpEntity<String> httpEntity = new HttpEntity<>(payload);

        // WHEN
        final HttpMessage httpMessage = messageConverter.convertInbound(httpEntity, endpointConfiguration, testContext);

        // THEN
        assertEquals(payload, httpMessage.getPayload(String.class));
    }

    @Test
    public void testHttpEntityDefaultMessageBodyIsSetOnInbound() {
        // GIVEN
        final HttpEntity<String> httpEntity = new HttpEntity<>(HttpHeaders.EMPTY);

        // WHEN
        final HttpMessage httpMessage = messageConverter.convertInbound(httpEntity, endpointConfiguration, testContext);

        // THEN
        assertEquals("", httpMessage.getPayload(String.class));
    }

    @Test
    public void testCustomHeadersAreSetOnInbound() {
        // GIVEN
        final HttpHeaders expectedHttpHeader = new HttpHeaders();
        expectedHttpHeader.put("foo", Collections.singletonList("bar"));
        final HttpEntity<?> httpEntity = new HttpEntity<>(null, expectedHttpHeader);

        // WHEN
        final HttpMessage httpMessage = messageConverter.convertInbound(httpEntity, endpointConfiguration, testContext);

        // THEN
        assertEquals("bar", httpMessage.getHeaders().get("foo"));
    }

    @Test
    public void testCustomHeadersListsAreConvertedToStringOnInbound() {
        // GIVEN
        final HttpHeaders expectedHttpHeader = new HttpHeaders();
        expectedHttpHeader.put("foo", Arrays.asList("bar", "foobar", "foo"));
        final HttpEntity<?> httpEntity = new HttpEntity<>(null, expectedHttpHeader);

        // WHEN
        final HttpMessage httpMessage = messageConverter.convertInbound(httpEntity, endpointConfiguration, testContext);

        // THEN
        assertEquals("bar,foobar,foo", httpMessage.getHeaders().get("foo"));
    }

    @Test
    public void testStatusCodeIsSetOnInbound() {
        // GIVEN
        final ResponseEntity<?> responseEntity = new ResponseEntity<>(HttpStatus.FORBIDDEN);

        // WHEN
        final HttpMessage httpMessage = messageConverter.convertInbound(responseEntity, endpointConfiguration, testContext);

        // THEN
        assertEquals(HttpStatus.FORBIDDEN, httpMessage.getStatusCode());
    }

    @Test
    public void testCustomStatusCodeIsSetOnInbound() {
        // GIVEN
        final ResponseEntity<?> responseEntity = new ResponseEntity<>(null, HttpHeaders.EMPTY, 555);

        // WHEN
        final HttpMessage httpMessage = messageConverter.convertInbound(responseEntity, endpointConfiguration, testContext);

        // THEN
        assertEquals(HttpStatusCode.valueOf(555), httpMessage.getStatusCode());
    }

    @Test
    public void testHttpVersionIsSetOnInbound() {
        // GIVEN
        final ResponseEntity<?> responseEntity = new ResponseEntity<>(HttpStatus.OK);

        // WHEN
        final HttpMessage httpMessage = messageConverter.convertInbound(responseEntity, endpointConfiguration, testContext);

        // THEN
        assertEquals("HTTP/1.1", httpMessage.getVersion());
    }

    @Test
    public void testNoCookiesPreservedByDefaultOnInbound() {
        // GIVEN

        // WHEN
        messageConverter.convertInbound(ResponseEntity.EMPTY, endpointConfiguration, testContext);

        // THEN
        verify(cookieConverterMock, never()).convertCookies(any());
    }

    @Test
    public void testCookiesPreservedOnConfigurationOnInbound() {
        // GIVEN
        Cookie cookieMock = mock(Cookie.class);
        final ResponseEntity<?> responseEntity = ResponseEntity.ok("foobar");
        when(cookieConverterMock.convertCookies(responseEntity)).thenReturn(new Cookie[]{cookieMock});

        endpointConfiguration.setHandleCookies(true);

        // WHEN
        final HttpMessage httpMessage = messageConverter.convertInbound(responseEntity, endpointConfiguration, testContext);

        // THEN
        assertEquals(1, httpMessage.getCookies().size());
        assertEquals(cookieMock, httpMessage.getCookies().get(0));
    }

    @Test
    public void testSpringIntegrationHeaderMapperListResultIsConvertedOnInbound() {
        // GIVEN
        final Map<String, Object> mockedHeaderMap = new HashMap<>();
        mockedHeaderMap.put("foo", Arrays.asList("bar", "foobar"));

        @SuppressWarnings("unchecked")
        HeaderMapper<HttpHeaders> headersHeaderMapperMock = (HeaderMapper<HttpHeaders>) mock(HeaderMapper.class);
        when(headersHeaderMapperMock.toHeaders(any(HttpHeaders.class))).thenReturn(mockedHeaderMap);

        endpointConfiguration.setHeaderMapper(headersHeaderMapperMock);

        // WHEN
        final HttpMessage httpMessage = messageConverter.convertInbound(HttpEntity.EMPTY, endpointConfiguration, testContext);

        // THEN
        assertEquals("bar,foobar", httpMessage.getHeaders().get("foo"));
    }

    @Test
    public void testSpringIntegrationHeaderMapperMediaTypeResultIsConvertedOnInbound() {
        // GIVEN
        final Map<String, Object> mockedHeaderMap = new HashMap<>();
        mockedHeaderMap.put("foo", MediaType.APPLICATION_JSON);

        @SuppressWarnings("unchecked")
        HeaderMapper<HttpHeaders> headersHeaderMapperMock = (HeaderMapper<HttpHeaders>) mock(HeaderMapper.class);
        when(headersHeaderMapperMock.toHeaders(any(HttpHeaders.class))).thenReturn(mockedHeaderMap);

        endpointConfiguration.setHeaderMapper(headersHeaderMapperMock);

        // WHEN
        final HttpMessage httpMessage = messageConverter.convertInbound(HttpEntity.EMPTY, endpointConfiguration, testContext);

        // THEN
        assertEquals("application/json", httpMessage.getHeaders().get("foo"));
    }
}
