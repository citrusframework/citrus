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

package org.citrusframework.camel.message;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.mongodb.bulk.BulkWriteResult;
import com.mongodb.client.result.DeleteResult;
import com.mongodb.client.result.UpdateResult;
import org.bson.BsonDocument;
import org.bson.Document;
import org.bson.types.Decimal128;
import org.bson.types.ObjectId;
import org.citrusframework.message.MessagePayloadUtils;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StructuredBodyJsonConverterTest {

    @Test
    void shouldConvertBsonDocumentWithObjectIdDecimal128NestedAndNull() {
        ObjectId id = new ObjectId("65f1a2b3c4d5e6f7a8b9c0d1");
        Document doc = new Document("_id", id)
                .append("price", Decimal128.parse("19.95"))
                .append("nested", new Document("ok", true))
                .append("note", null);

        Object result = StructuredBodyJsonConverter.convertIfStructured(doc);

        String json = assertInstanceOf(String.class, result);
        assertEquals(doc.toJson(), json);
        assertTrue(MessagePayloadUtils.isJson(json));
        assertTrue(json.contains("\"$oid\": \"65f1a2b3c4d5e6f7a8b9c0d1\""));
        assertTrue(json.contains("\"$numberDecimal\": \"19.95\""));
        assertTrue(json.contains("\"note\": null"));
    }

    @Test
    void shouldConvertBsonDocumentClass() {
        BsonDocument bsonDoc = BsonDocument.parse("{\"k\":\"v\",\"n\":7}");

        Object result = StructuredBodyJsonConverter.convertIfStructured(bsonDoc);

        String json = assertInstanceOf(String.class, result);
        assertEquals(bsonDoc.toJson(), json);
        assertTrue(MessagePayloadUtils.isJson(json));
    }

    @Test
    void shouldConvertListOfDocumentsAndEmptyList() {
        Document doc1 = new Document("orderId", "ORD-1").append("status", "NEW");
        Document doc2 = new Document("orderId", "ORD-2").append("status", "PAID");

        Object listResult = StructuredBodyJsonConverter.convertIfStructured(List.of(doc1, doc2));
        String listJson = assertInstanceOf(String.class, listResult);
        assertEquals("[" + doc1.toJson() + "," + doc2.toJson() + "]", listJson);
        assertTrue(MessagePayloadUtils.isJson(listJson));

        Object emptyResult = StructuredBodyJsonConverter.convertIfStructured(List.of());
        assertEquals("[]", emptyResult);

        Object stringsResult = StructuredBodyJsonConverter.convertIfStructured(List.of("NEW", "PAID"));
        assertEquals("[\"NEW\",\"PAID\"]", stringsResult);
    }

    @Test
    void shouldConvertJsonCompatibleMapWithEscaping() {
        Map<String, Object> nested = new LinkedHashMap<>();
        nested.put("text", "quote \" and\nnewline \\ slash");
        nested.put("count", 3);
        nested.put("active", true);
        nested.put("empty", null);
        nested.put("items", List.of(1, "two", false));
        nested.put("doc", new Document("a", 1));

        Object result = StructuredBodyJsonConverter.convertIfStructured(nested);
        String json = assertInstanceOf(String.class, result);
        assertTrue(MessagePayloadUtils.isJson(json));
        assertTrue(json.contains("\"text\":\"quote \\\" and\\nnewline \\\\ slash\""));
        assertTrue(json.contains("\"count\":3"));
        assertTrue(json.contains("\"active\":true"));
        assertTrue(json.contains("\"empty\":null"));
        assertTrue(json.contains("\"items\":[1,\"two\",false]"));
        assertTrue(json.contains("\"doc\":{\"a\": 1}"));

        assertEquals("{}", StructuredBodyJsonConverter.convertIfStructured(Map.of()));
    }

    @Test
    void shouldPreserveNonStructuredAndDriverResultObjects() {
        assertNull(StructuredBodyJsonConverter.convertIfStructured(null));

        String plain = "plain text";
        assertSame(plain, StructuredBodyJsonConverter.convertIfStructured(plain));

        Long count = 42L;
        assertSame(count, StructuredBodyJsonConverter.convertIfStructured(count));

        Boolean flag = Boolean.TRUE;
        assertSame(flag, StructuredBodyJsonConverter.convertIfStructured(flag));

        byte[] bytes = new byte[]{1, 2};
        assertSame(bytes, StructuredBodyJsonConverter.convertIfStructured(bytes));

        ByteArrayInputStream stream = new ByteArrayInputStream("abc".getBytes(StandardCharsets.UTF_8));
        assertSame(stream, StructuredBodyJsonConverter.convertIfStructured(stream));

        UpdateResult updateResult = UpdateResult.acknowledged(1, 1L, null);
        assertSame(updateResult, StructuredBodyJsonConverter.convertIfStructured(updateResult));

        DeleteResult deleteResult = DeleteResult.acknowledged(1);
        assertSame(deleteResult, StructuredBodyJsonConverter.convertIfStructured(deleteResult));

        BulkWriteResult bulkWriteResult = BulkWriteResult.unacknowledged();
        assertSame(bulkWriteResult, StructuredBodyJsonConverter.convertIfStructured(bulkWriteResult));
    }

    @Test
    void shouldPreserveMapWithNonStringKeysOrUnsupportedValues() {
        Map<Object, Object> nonStringKeyMap = Map.of(1, "a");
        assertSame(nonStringKeyMap, StructuredBodyJsonConverter.convertIfStructured(nonStringKeyMap));

        Map<String, Object> binaryValueMap = Map.of("bin", new byte[]{1});
        assertSame(binaryValueMap, StructuredBodyJsonConverter.convertIfStructured(binaryValueMap));

        List<Object> pojoList = List.of(new Object());
        assertSame(pojoList, StructuredBodyJsonConverter.convertIfStructured(pojoList));
    }

    @Test
    void shouldPreserveContainersWithNonFiniteNumbers() {
        Map<String, Object> nanMap = Map.of("v", Double.NaN);
        assertSame(nanMap, StructuredBodyJsonConverter.convertIfStructured(nanMap));

        Map<String, Object> infMap = Map.of("v", Double.POSITIVE_INFINITY);
        assertSame(infMap, StructuredBodyJsonConverter.convertIfStructured(infMap));

        List<Object> floatInfList = List.of(Float.NEGATIVE_INFINITY);
        assertSame(floatInfList, StructuredBodyJsonConverter.convertIfStructured(floatInfList));
    }

    @Test
    void shouldPreserveContainersWithNonJsonSafeNumberSubclasses() {
        Map<String, Object> nanDecimal = Map.of("v", Decimal128.NaN);
        Map<String, Object> infDecimal = Map.of("v", Decimal128.POSITIVE_INFINITY);
        List<Object> negInfDecimal = List.of(Decimal128.NEGATIVE_INFINITY);
        Map<String, Object> customNumber = Map.of("v", new Number() {
            @Override public int intValue() { return 1; }
            @Override public long longValue() { return 1L; }
            @Override public float floatValue() { return 1f; }
            @Override public double doubleValue() { return 1d; }
            @Override public String toString() { return "1/2"; }
        });

        assertSame(nanDecimal, StructuredBodyJsonConverter.convertIfStructured(nanDecimal));
        assertSame(infDecimal, StructuredBodyJsonConverter.convertIfStructured(infDecimal));
        assertSame(negInfDecimal, StructuredBodyJsonConverter.convertIfStructured(negInfDecimal));
        assertSame(customNumber, StructuredBodyJsonConverter.convertIfStructured(customNumber));
    }

    @Test
    void shouldPreserveSelfReferentialMapAndListWithoutStackOverflow() {
        Map<String, Object> cyclicMap = new HashMap<>();
        cyclicMap.put("self", cyclicMap);
        assertSame(cyclicMap, StructuredBodyJsonConverter.convertIfStructured(cyclicMap));

        List<Object> cyclicList = new ArrayList<>();
        cyclicList.add(cyclicList);
        assertSame(cyclicList, StructuredBodyJsonConverter.convertIfStructured(cyclicList));
    }

    public interface CustomJsonDocument {
        String toJson();
    }

    private enum SampleStatus {
        OPEN, CLOSED
    }

    private record CustomRow(String key, int score) {
    }

    @Test
    void shouldConvertAnyObjectExposingPublicZeroArgToJsonMethod() {
        CustomJsonDocument impl = new CustomJsonDocument() {
            @Override
            public String toJson() {
                return "{\"source\":\"generic\",\"ok\":true}";
            }
        };

        assertEquals("{\"source\":\"generic\",\"ok\":true}",
                StructuredBodyJsonConverter.convertIfStructured(impl));
        assertEquals("[{\"source\":\"generic\",\"ok\":true}]",
                StructuredBodyJsonConverter.convertIfStructured(List.of(impl)));
    }

    @Test
    void shouldPreserveObjectWhenToJsonReturnsNonJsonAtTopLevel() {
        CustomJsonDocument nonJson = () -> "plain-not-json";
        assertSame(nonJson, StructuredBodyJsonConverter.convertIfStructured(nonJson));

        List<CustomJsonDocument> nestedNonJsonList = List.of(nonJson);
        assertSame(nestedNonJsonList, StructuredBodyJsonConverter.convertIfStructured(nestedNonJsonList));

        Map<String, CustomJsonDocument> nestedNonJsonMap = Map.of("item", nonJson);
        assertSame(nestedNonJsonMap, StructuredBodyJsonConverter.convertIfStructured(nestedNonJsonMap));

        StructuredBodyJsonSerializer badNestedSerializer = new StructuredBodyJsonSerializer() {
            @Override
            public boolean supports(Object value) {
                return value instanceof CustomRow;
            }

            @Override
            public String toJson(Object value) {
                return "unquoted-invalid-json";
            }
        };
        List<CustomRow> badRowList = List.of(new CustomRow("r1", 1));
        assertSame(badRowList, StructuredBodyJsonConverter.convertIfStructured(badRowList, List.of(badNestedSerializer)));

        CustomJsonDocument nullJson = () -> null;
        assertSame(nullJson, StructuredBodyJsonConverter.convertIfStructured(nullJson));
    }

    @Test
    void shouldConvertStandardJdkValueTypesAndNonByteArrays() {
        UUID uuid = UUID.fromString("123e4567-e89b-12d3-a456-426614174000");
        Instant instant = Instant.parse("2026-12-06T12:30:00Z");

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("status", SampleStatus.OPEN);
        payload.put("id", uuid);
        payload.put("instant", instant);
        payload.put("date", Date.from(instant));
        payload.put("localDate", LocalDate.of(2026, 12, 6));
        payload.put("localTime", LocalTime.of(12, 30, 15));
        payload.put("localDateTime", LocalDateTime.of(2026, 12, 6, 12, 30, 15));
        payload.put("offsetDateTime", OffsetDateTime.of(2026, 12, 6, 12, 30, 0, 0, ZoneOffset.UTC));
        payload.put("zonedDateTime", ZonedDateTime.ofInstant(instant, ZoneOffset.UTC));
        payload.put("ints", new int[]{1, 2, 3});
        payload.put("bools", new boolean[]{true, false});
        payload.put("objs", new Object[]{"a", 5});
        payload.put("ctrl", "a\bb\fc\rd\te\u0007");

        String json = assertInstanceOf(String.class, StructuredBodyJsonConverter.convertIfStructured(payload));
        assertTrue(MessagePayloadUtils.isJson(json));
        assertTrue(json.contains("\"status\":\"OPEN\""));
        assertTrue(json.contains("\"id\":\"123e4567-e89b-12d3-a456-426614174000\""));
        assertTrue(json.contains("\"instant\":\"2026-12-06T12:30:00Z\""));
        assertTrue(json.contains("\"date\":\"2026-12-06T12:30:00Z\""));
        assertTrue(json.contains("\"localDate\":\"2026-12-06\""));
        assertTrue(json.contains("\"ints\":[1,2,3]"));
        assertTrue(json.contains("\"bools\":[true,false]"));
        assertTrue(json.contains("\"objs\":[\"a\",5]"));
        assertTrue(json.contains("\"ctrl\":\"a\\bb\\fc\\rd\\te\\u0007\""));

        assertEquals("[10,20]", StructuredBodyJsonConverter.convertIfStructured(new int[]{10, 20}));
        assertEquals("[\"x\",true]", StructuredBodyJsonConverter.convertIfStructured(new Object[]{"x", true}));

        double[] badDoubles = new double[]{1.0, Double.NaN};
        assertSame(badDoubles, StructuredBodyJsonConverter.convertIfStructured(badDoubles));
    }

    @Test
    void shouldUsePluggableSerializerAtTopLevelAndInsideContainersWithPriority() {
        StructuredBodyJsonSerializer lowPriority = new StructuredBodyJsonSerializer() {
            @Override
            public boolean supports(Object value) {
                return value instanceof CustomRow;
            }

            @Override
            public String toJson(Object value) {
                return "{\"winner\":\"low\"}";
            }

            @Override
            public int order() {
                return 10;
            }
        };

        StructuredBodyJsonSerializer highPriority = new StructuredBodyJsonSerializer() {
            @Override
            public boolean supports(Object value) {
                return value instanceof CustomRow;
            }

            @Override
            public String toJson(Object value) {
                CustomRow row = (CustomRow) value;
                return "{\"key\":\"" + row.key() + "\",\"score\":" + row.score() + "}";
            }

            @Override
            public int order() {
                return -5;
            }
        };

        CustomRow row = new CustomRow("r1", 99);
        assertSame(row, StructuredBodyJsonConverter.convertIfStructured(row));

        Object single = StructuredBodyJsonConverter.convertIfStructured(row, List.of(lowPriority, highPriority));
        assertEquals("{\"key\":\"r1\",\"score\":99}", single);

        Object nestedList = StructuredBodyJsonConverter.convertIfStructured(
                List.of(row, new CustomRow("r2", 42)), List.of(lowPriority, highPriority));
        assertEquals("[{\"key\":\"r1\",\"score\":99},{\"key\":\"r2\",\"score\":42}]", nestedList);
    }

    @Test
    void shouldFallBackWhenPluggableSerializerReturnsNull() {
        StructuredBodyJsonSerializer declining = new StructuredBodyJsonSerializer() {
            @Override
            public boolean supports(Object value) {
                return value instanceof Map<?, ?>;
            }

            @Override
            public String toJson(Object value) {
                return null;
            }
        };

        assertEquals("{\"k\":\"v\"}",
                StructuredBodyJsonConverter.convertIfStructured(Map.of("k", "v"), List.of(declining)));
    }

    @Test
    void shouldDiscoverSerializersFromResourcePathAndServiceLoaderSpi() {
        Object resourcePathResult = StructuredBodyJsonConverter.convertIfStructured(
                new TestSpiSerializers.ResourcePathPayload("alpha"));
        assertEquals("{\"via\":\"resourcePath\",\"name\":\"alpha\"}", resourcePathResult);

        Object serviceLoaderResult = StructuredBodyJsonConverter.convertIfStructured(
                List.of(new TestSpiSerializers.ServiceLoaderPayload(7)));
        assertEquals("[{\"via\":\"serviceLoader\",\"code\":7}]", serviceLoaderResult);
    }
}
