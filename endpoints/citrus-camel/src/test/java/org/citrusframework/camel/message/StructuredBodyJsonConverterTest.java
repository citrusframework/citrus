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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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
}