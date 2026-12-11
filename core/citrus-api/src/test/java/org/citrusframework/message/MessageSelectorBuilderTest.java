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
package org.citrusframework.message;

import java.util.Map;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class MessageSelectorBuilderTest {

    @Test
    public void testToKeyValueMap() {
        Map<String, String> headerMap = MessageSelectorBuilder.withString("foo = 'bar'").toKeyValueMap();

        Assertions.assertEquals(1L, headerMap.size());
        Assertions.assertTrue(headerMap.containsKey("foo"));
        Assertions.assertEquals("bar", headerMap.get("foo"));

        headerMap = MessageSelectorBuilder.withString("foo = 'bar' AND operation = 'foo'").toKeyValueMap();

        Assertions.assertEquals(2L, headerMap.size());
        Assertions.assertTrue(headerMap.containsKey("foo"));
        Assertions.assertEquals("bar", headerMap.get("foo"));
        Assertions.assertTrue(headerMap.containsKey("operation"));
        Assertions.assertEquals("foo", headerMap.get("operation"));

        headerMap = MessageSelectorBuilder.withString("foo='bar' AND operation='foo'").toKeyValueMap();

        Assertions.assertEquals(2L, headerMap.size());
        Assertions.assertTrue(headerMap.containsKey("foo"));
        Assertions.assertEquals("bar", headerMap.get("foo"));
        Assertions.assertTrue(headerMap.containsKey("operation"));
        Assertions.assertEquals("foo", headerMap.get("operation"));

        headerMap = MessageSelectorBuilder.withString("foo='bar' AND operation='foo' AND foobar='true'").toKeyValueMap();

        Assertions.assertEquals(3L, headerMap.size());
        Assertions.assertTrue(headerMap.containsKey("foo"));
        Assertions.assertEquals("bar", headerMap.get("foo"));
        Assertions.assertTrue(headerMap.containsKey("operation"));
        Assertions.assertEquals("foo", headerMap.get("operation"));
        Assertions.assertTrue(headerMap.containsKey("foobar"));
        Assertions.assertEquals("true", headerMap.get("foobar"));

        headerMap = MessageSelectorBuilder.withString("A='Avalue' AND B='Bvalue' AND N='Nvalue'").toKeyValueMap();

        Assertions.assertEquals(3L, headerMap.size());
        Assertions.assertTrue(headerMap.containsKey("A"));
        Assertions.assertEquals("Avalue", headerMap.get("A"));
        Assertions.assertTrue(headerMap.containsKey("B"));
        Assertions.assertEquals("Bvalue", headerMap.get("B"));
        Assertions.assertTrue(headerMap.containsKey("N"));
        Assertions.assertEquals("Nvalue", headerMap.get("N"));

        headerMap = MessageSelectorBuilder.withString("foo='OPERAND' AND bar='ANDROID'").toKeyValueMap();

        Assertions.assertEquals(2L, headerMap.size());
        Assertions.assertTrue(headerMap.containsKey("foo"));
        Assertions.assertEquals("OPERAND", headerMap.get("foo"));
        Assertions.assertTrue(headerMap.containsKey("bar"));
        Assertions.assertEquals("ANDROID", headerMap.get("bar"));

        headerMap = MessageSelectorBuilder.withString("foo='ANDROID'").toKeyValueMap();

        Assertions.assertEquals(1L, headerMap.size());
        Assertions.assertTrue(headerMap.containsKey("foo"));
        Assertions.assertEquals("ANDROID", headerMap.get("foo"));

        headerMap = MessageSelectorBuilder.withString("xpath://foo[@key='primary']/value='bar' AND operation='foo'").toKeyValueMap();

        Assertions.assertEquals(2L, headerMap.size());
        Assertions.assertTrue(headerMap.containsKey("xpath://foo[@key='primary']/value"));
        Assertions.assertEquals("bar", headerMap.get("xpath://foo[@key='primary']/value"));
        Assertions.assertTrue(headerMap.containsKey("operation"));
        Assertions.assertEquals("foo", headerMap.get("operation"));
    }

    @Test
    public void testToKeyValueMapWithKafkaSelector() {
        Map<String, String> headerMap = MessageSelectorBuilder.withString(
                "citrus_kafka_messageKey = 'ORD-2002' AND event-lookback-window = 'PT1M'").toKeyValueMap();

        Assertions.assertEquals(2L, headerMap.size());
        Assertions.assertEquals("ORD-2002", headerMap.get("citrus_kafka_messageKey"));
        Assertions.assertEquals("PT1M", headerMap.get("event-lookback-window"));
    }

    @Test
    public void testToKeyValueMapWithXpathSelectorThrows() {
        String selector = "//*[local-name()='orderId' and text()='ORD-2002']";

        CitrusRuntimeException exception = Assertions.assertThrows(CitrusRuntimeException.class,
                () -> MessageSelectorBuilder.withString(selector).toKeyValueMap());

        Assertions.assertTrue(exception.getMessage().contains(selector),
                "Exception message should quote the invalid selector: " + exception.getMessage());
        Assertions.assertTrue(exception.getMessage().contains("key = 'value'"),
                "Exception message should show the expected form: " + exception.getMessage());
    }

    @Test
    public void testToKeyValueMapWithBareKeyThrows() {
        String selector = "orderId";

        CitrusRuntimeException exception = Assertions.assertThrows(CitrusRuntimeException.class,
                () -> MessageSelectorBuilder.withString(selector).toKeyValueMap());

        Assertions.assertTrue(exception.getMessage().contains(selector),
                "Exception message should quote the invalid selector: " + exception.getMessage());
        Assertions.assertTrue(exception.getMessage().contains("key = 'value'"),
                "Exception message should show the expected form: " + exception.getMessage());
    }

    @Test
    public void testToKeyValueMapWithUnquotedValueThrows() {
        String selector = "foo = bar";

        CitrusRuntimeException exception = Assertions.assertThrows(CitrusRuntimeException.class,
                () -> MessageSelectorBuilder.withString(selector).toKeyValueMap());

        Assertions.assertTrue(exception.getMessage().contains(selector),
                "Exception message should quote the invalid selector: " + exception.getMessage());
        Assertions.assertTrue(exception.getMessage().contains("key = 'value'"),
                "Exception message should show the expected form: " + exception.getMessage());
    }

    @Test
    public void testToKeyValueMapWithInvalidAndChunkThrows() {
        String selector = "foo = 'bar' AND operation";

        CitrusRuntimeException exception = Assertions.assertThrows(CitrusRuntimeException.class,
                () -> MessageSelectorBuilder.withString(selector).toKeyValueMap());

        Assertions.assertTrue(exception.getMessage().contains(selector),
                "Exception message should quote the invalid selector: " + exception.getMessage());
        Assertions.assertTrue(exception.getMessage().contains("key = 'value'"),
                "Exception message should show the expected form: " + exception.getMessage());
    }

    @Test
    public void testToKeyValueMapWithEmptyKeyThrows() {
        String selector = " = 'bar'";

        CitrusRuntimeException exception = Assertions.assertThrows(CitrusRuntimeException.class,
                () -> MessageSelectorBuilder.withString(selector).toKeyValueMap());

        Assertions.assertTrue(exception.getMessage().contains(selector),
                "Exception message should quote the invalid selector: " + exception.getMessage());
    }

    @Test
    public void testToKeyValueMapWithEqualsInQuotedValue() {
        Map<String, String> headerMap = MessageSelectorBuilder.withString("foo = 'a=b'").toKeyValueMap();

        Assertions.assertEquals(1L, headerMap.size());
        Assertions.assertEquals("a=b", headerMap.get("foo"));
    }

    @Test
    public void testToKeyValueMapWithTrailingEqualsThrows() {
        String selector = "foo = 'bar' =";

        CitrusRuntimeException exception = Assertions.assertThrows(CitrusRuntimeException.class,
                () -> MessageSelectorBuilder.withString(selector).toKeyValueMap());

        Assertions.assertTrue(exception.getMessage().contains(selector),
                "Exception message should quote the invalid selector: " + exception.getMessage());
        Assertions.assertTrue(exception.getMessage().contains("key = 'value'"),
                "Exception message should show the expected form: " + exception.getMessage());
    }

    @Test
    public void testInvalidSelectorMessageUsesGenericExample() {
        String selector = "orderId";

        CitrusRuntimeException exception = Assertions.assertThrows(CitrusRuntimeException.class,
                () -> MessageSelectorBuilder.withString(selector).toKeyValueMap());

        Assertions.assertEquals(
                "Invalid message selector \"orderId\": expected key = 'value' pairs joined with AND, such as operation = 'getOrders' AND type = 'order'",
                exception.getMessage());
    }
}
