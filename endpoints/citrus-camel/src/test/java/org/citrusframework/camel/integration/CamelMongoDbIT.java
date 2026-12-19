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

package org.citrusframework.camel.integration;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.model.DeleteOneModel;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.InsertOneModel;
import com.mongodb.client.model.ReturnDocument;
import com.mongodb.client.model.UpdateOneModel;
import com.mongodb.client.model.Updates;
import com.mongodb.client.model.WriteModel;
import com.mongodb.bulk.BulkWriteResult;
import org.apache.camel.builder.EndpointProducerBuilder;
import org.apache.camel.component.mongodb.MongoDbConstants;
import org.bson.Document;
import org.bson.types.Decimal128;
import org.bson.types.ObjectId;
import org.citrusframework.TestCaseRunner;
import org.citrusframework.annotations.CitrusResource;
import org.citrusframework.annotations.CitrusTest;
import org.citrusframework.camel.message.CamelMessageHeaders;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.json.dsl.JsonPathSupport;
import org.citrusframework.junit.jupiter.CitrusSupport;
import org.citrusframework.message.DefaultMessage;
import org.citrusframework.spi.BindToRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.EnabledIf;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.parallel.Isolated;

import static org.apache.camel.builder.endpoint.StaticEndpointBuilders.mongodb;
import static org.citrusframework.actions.CreateVariablesAction.Builder.createVariable;
import static org.citrusframework.camel.dsl.CamelSupport.camel;
import static org.citrusframework.camel.integration.MongoDbTestSupport.DATABASE;
import static org.citrusframework.container.Assert.Builder.assertException;
import static org.citrusframework.container.FinallySequence.Builder.doFinally;
import static org.citrusframework.container.RepeatOnErrorUntilTrue.Builder.repeatOnError;
import static org.citrusframework.dsl.MessageSupport.MessageBodySupport.fromBody;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * User-oriented integration tests verifying full MongoDB operation coverage via {@code citrus-camel}
 * with transparent JSON / JsonPath validation and variable extraction.
 */
@CitrusSupport
@Isolated("Uses shared Testcontainers MongoDB instance")
// Windows: MongoDB ITs need Linux containers via Testcontainers (tracked in #2323).
@DisabledOnOs(OS.WINDOWS)
@EnabledIf("org.citrusframework.camel.integration.MongoDbTestSupport#isDockerAvailable")
class CamelMongoDbIT {

    @BindToRegistry
    private final MongoClient ordersDb = MongoDbTestSupport.getMongoClient();

    private final Set<String> cleanedCollections = ConcurrentHashMap.newKeySet();

    private EndpointProducerBuilder mongoEndpoint(String collection, String operation) {
        if (cleanedCollections.add(collection)) {
            ordersDb.getDatabase(DATABASE).getCollection(collection).drop();
        }
        return mongodb("ordersDb")
                .database(DATABASE)
                .collection(collection)
                .operation(operation);
    }

    @Test
    @CitrusTest
    void shouldInsertAndFindOneByQueryWithJsonAndJsonPathValidation(@CitrusResource TestCaseRunner runner) {
        String collection = "orders_basic_crud";
        EndpointProducerBuilder insertEndpoint = mongoEndpoint(collection, "insert");
        EndpointProducerBuilder findOneEndpoint = mongoEndpoint(collection, "findOneByQuery");

        runner.given(
                createVariable("orderId", "ORD-1001")
        );

        runner.when(
                camel().send()
                        .endpoint(insertEndpoint, true)
                        .message()
                        .body("{ \"orderId\": \"${orderId}\", \"status\": \"NEW\", \"customer\": \"alice\" }")
        );

        runner.then(
                camel().receive()
                        .endpoint(insertEndpoint, true)
                        .message()
                        .validate(JsonPathSupport.jsonPath()
                                .expression("$.orderId", "${orderId}")
                                .expression("$._id.$oid", "@notEmpty()@"))
        );

        runner.when(
                camel().send()
                        .endpoint(findOneEndpoint, true)
                        .message()
                        .body("{ \"orderId\": \"${orderId}\" }")
        );

        runner.then(
                camel().receive()
                        .endpoint(findOneEndpoint, true)
                        .message()
                        .body("{ \"_id\": \"@ignore@\", \"orderId\": \"${orderId}\", \"status\": \"NEW\", \"customer\": \"alice\" }")
                        .validate(JsonPathSupport.jsonPath()
                                .expression("$.orderId", "@startsWith(ORD-)@")
                                .expression("$.status", "NEW"))
                        .extract(fromBody()
                                .expression("$._id.$oid", "extractedOid")
                                .expression("$.status", "extractedStatus"))
        );

        runner.then(context -> {
            assertNotNull(context.getVariable("extractedOid"));
            assertEquals("NEW", context.getVariable("extractedStatus"));
        });
    }

    @Test
    @CitrusTest
    void shouldInsertBatchAndFindAllWithCriteriaSortLimitSkipProjection(@CitrusResource TestCaseRunner runner) {
        String collection = "orders_batch_query";
        EndpointProducerBuilder insertEndpoint = mongoEndpoint(collection, "insert");
        EndpointProducerBuilder findAllEndpoint = mongoEndpoint(collection, "findAll");

        List<Document> docs = List.of(
                new Document("orderId", "B-1").append("status", "PAID").append("seq", 1).append("secret", "s1"),
                new Document("orderId", "B-2").append("status", "PAID").append("seq", 2).append("secret", "s2"),
                new Document("orderId", "B-3").append("status", "PAID").append("seq", 3).append("secret", "s3"),
                new Document("orderId", "B-4").append("status", "PAID").append("seq", 4).append("secret", "s4"),
                new Document("orderId", "B-5").append("status", "CANCELLED").append("seq", 5).append("secret", "s5")
        );

        runner.when(
                camel().send()
                        .endpoint(insertEndpoint, true)
                        .message(new DefaultMessage(docs))
        );

        runner.then(
                camel().receive()
                        .endpoint(insertEndpoint, true)
                        .message()
                        .validate(JsonPathSupport.jsonPath()
                                .expression("$.length()", 5))
        );

        runner.when(
                camel().send()
                        .endpoint(findAllEndpoint, true)
                        .message()
                        .header(MongoDbConstants.CRITERIA, "{ \"status\": \"PAID\" }")
                        .header(MongoDbConstants.SORT_BY, "{ \"seq\": -1 }")
                        .header(MongoDbConstants.NUM_TO_SKIP, 1)
                        .header(MongoDbConstants.LIMIT, 2)
                        .header(MongoDbConstants.FIELDS_PROJECTION, "{ \"_id\": 0, \"orderId\": 1, \"seq\": 1 }")
                        .body("")
        );

        runner.then(
                camel().receive()
                        .endpoint(findAllEndpoint, true)
                        .message()
                        .header(MongoDbConstants.RESULT_PAGE_SIZE, 2)
                        .body("[ { \"orderId\": \"B-3\", \"seq\": 3 }, { \"orderId\": \"B-2\", \"seq\": 2 } ]")
                        .validate(JsonPathSupport.jsonPath()
                                .expression("$.length()", 2)
                                .expression("$[0].orderId", "B-3")
                                .expression("$[1].orderId", "B-2"))
        );
    }

    @Test
    @CitrusTest
    void shouldFindByIdAndFindDistinctAndCount(@CitrusResource TestCaseRunner runner) {
        String collection = "orders_id_distinct_count";
        EndpointProducerBuilder insertEndpoint = mongoEndpoint(collection, "insert");
        EndpointProducerBuilder findByIdEndpoint = mongoEndpoint(collection, "findById");
        EndpointProducerBuilder findDistinctEndpoint = mongoEndpoint(collection, "findDistinct");
        EndpointProducerBuilder countEndpoint = mongoEndpoint(collection, "count");

        runner.when(
                camel().send()
                        .endpoint(insertEndpoint, false)
                        .message(new DefaultMessage(List.of(
                                new Document("_id", "id-1").append("category", "books").append("status", "PAID"),
                                new Document("_id", "id-2").append("category", "music").append("status", "PAID"),
                                new Document("_id", "id-3").append("category", "books").append("status", "NEW")
                        )))
        );

        // findById
        runner.when(
                camel().send()
                        .endpoint(findByIdEndpoint, true)
                        .message()
                        .body("id-2")
        );

        runner.then(
                camel().receive()
                        .endpoint(findByIdEndpoint, true)
                        .message()
                        .body("{ \"_id\": \"id-2\", \"category\": \"music\", \"status\": \"PAID\" }")
                        .validate(JsonPathSupport.jsonPath()
                                .expression("$.category", "music"))
        );

        // findDistinct
        runner.when(
                camel().send()
                        .endpoint(findDistinctEndpoint, true)
                        .message()
                        .header(MongoDbConstants.DISTINCT_QUERY_FIELD, "category")
                        .body("")
        );

        runner.then(
                camel().receive()
                        .endpoint(findDistinctEndpoint, true)
                        .message()
                        .validate(JsonPathSupport.jsonPath()
                                .expression("$.length()", 2))
        );

        // count
        runner.when(
                camel().send()
                        .endpoint(countEndpoint, true)
                        .message()
                        .body("{ \"status\": \"PAID\" }")
        );

        runner.then(
                camel().receive()
                        .endpoint(countEndpoint, true)
                        .message()
                        .body("2")
        );
    }

    @Test
    @CitrusTest
    void shouldSaveUpdateAndRemoveDocuments(@CitrusResource TestCaseRunner runner) {
        String collection = "orders_save_update_remove";
        EndpointProducerBuilder saveEndpoint = mongoEndpoint(collection, "save");
        EndpointProducerBuilder updateEndpoint = mongoEndpoint(collection, "update");
        EndpointProducerBuilder removeEndpoint = mongoEndpoint(collection, "remove");
        EndpointProducerBuilder findByIdEndpoint = mongoEndpoint(collection, "findById");
        EndpointProducerBuilder countEndpoint = mongoEndpoint(collection, "count");

        // save (insert new)
        runner.when(
                camel().send()
                        .endpoint(saveEndpoint, true)
                        .message()
                        .body("{ \"_id\": \"save-1\", \"status\": \"DRAFT\", \"tier\": \"std\" }")
        );

        runner.then(
                camel().receive()
                        .endpoint(saveEndpoint, true)
                        .message()
                        .header(MongoDbConstants.OID, "save-1")
        );

        // save (replace existing)
        runner.when(
                camel().send()
                        .endpoint(saveEndpoint, true)
                        .message()
                        .body("{ \"_id\": \"save-1\", \"status\": \"NEW\", \"tier\": \"gold\" }")
        );

        runner.then(
                camel().receive()
                        .endpoint(saveEndpoint, true)
                        .message()
                        .header(MongoDbConstants.OID, "save-1")
        );

        // save second doc for multi-update
        runner.when(
                camel().send()
                        .endpoint(saveEndpoint, false)
                        .message()
                        .body("{ \"_id\": \"save-2\", \"status\": \"NEW\", \"tier\": \"std\" }")
        );

        // update single with $set
        runner.when(
                camel().send()
                        .endpoint(updateEndpoint, true)
                        .message()
                        .header(MongoDbConstants.CRITERIA, "{ \"_id\": \"save-1\" }")
                        .body("{ \"$set\": { \"status\": \"CONFIRMED\" } }")
        );

        runner.then(
                camel().receive()
                        .endpoint(updateEndpoint, true)
                        .message()
                        .header(MongoDbConstants.RECORDS_MATCHED, 1L)
                        .header(MongoDbConstants.RECORDS_AFFECTED, 1L)
        );

        // update multi
        runner.when(
                camel().send()
                        .endpoint(updateEndpoint, true)
                        .message()
                        .header(MongoDbConstants.CRITERIA, "{ \"status\": { \"$in\": [\"CONFIRMED\", \"NEW\"] } }")
                        .header(MongoDbConstants.MULTIUPDATE, true)
                        .body("{ \"$set\": { \"status\": \"SHIPPED\" } }")
        );

        runner.then(
                camel().receive()
                        .endpoint(updateEndpoint, true)
                        .message()
                        .header(MongoDbConstants.RECORDS_MATCHED, 2L)
                        .header(MongoDbConstants.RECORDS_AFFECTED, 2L)
        );

        // update upsert
        runner.when(
                camel().send()
                        .endpoint(updateEndpoint, true)
                        .message()
                        .header(MongoDbConstants.CRITERIA, "{ \"_id\": \"save-3\" }")
                        .header(MongoDbConstants.UPSERT, true)
                        .body("{ \"$set\": { \"status\": \"SHIPPED\" } }")
        );

        runner.then(
                camel().receive()
                        .endpoint(updateEndpoint, true)
                        .message()
                        .header(MongoDbConstants.RECORDS_MATCHED, 0L)
        );

        runner.when(
                camel().send()
                        .endpoint(findByIdEndpoint, true)
                        .message()
                        .body("save-3")
        );

        runner.then(
                camel().receive()
                        .endpoint(findByIdEndpoint, true)
                        .message()
                        .validate(JsonPathSupport.jsonPath()
                                .expression("$._id", "save-3")
                                .expression("$.status", "SHIPPED"))
        );

        // remove all shipped
        runner.when(
                camel().send()
                        .endpoint(removeEndpoint, true)
                        .message()
                        .body("{ \"status\": \"SHIPPED\" }")
        );

        runner.then(
                camel().receive()
                        .endpoint(removeEndpoint, true)
                        .message()
                        .header(MongoDbConstants.RECORDS_AFFECTED, 3L)
        );

        // count == 0
        runner.when(
                camel().send()
                        .endpoint(countEndpoint, true)
                        .message()
                        .body("{}")
        );

        runner.then(
                camel().receive()
                        .endpoint(countEndpoint, true)
                        .message()
                        .body("0")
        );
    }

    @Test
    @CitrusTest
    void shouldExecuteFindOneAndUpdateReplaceDelete(@CitrusResource TestCaseRunner runner) {
        String collection = "orders_find_one_and_ops";
        EndpointProducerBuilder insertEndpoint = mongoEndpoint(collection, "insert");
        EndpointProducerBuilder findOneAndUpdateEndpoint = mongoEndpoint(collection, "findOneAndUpdate");
        EndpointProducerBuilder findOneAndReplaceEndpoint = mongoEndpoint(collection, "findOneAndReplace");
        EndpointProducerBuilder findOneAndDeleteEndpoint = mongoEndpoint(collection, "findOneAndDelete");

        runner.when(
                camel().send()
                        .endpoint(insertEndpoint, false)
                        .message()
                        .body("{ \"_id\": \"foa-1\", \"status\": \"NEW\", \"version\": 1 }")
        );

        // findOneAndUpdate returning AFTER document
        runner.when(
                camel().send()
                        .endpoint(findOneAndUpdateEndpoint, true)
                        .message()
                        .header(MongoDbConstants.CRITERIA, "{ \"_id\": \"foa-1\" }")
                        .header(MongoDbConstants.RETURN_DOCUMENT, ReturnDocument.AFTER)
                        .body("{ \"$set\": { \"status\": \"PROCESSING\", \"version\": 2 } }")
        );

        runner.then(
                camel().receive()
                        .endpoint(findOneAndUpdateEndpoint, true)
                        .message()
                        .validate(JsonPathSupport.jsonPath()
                                .expression("$._id", "foa-1")
                                .expression("$.status", "PROCESSING")
                                .expression("$.version", 2))
        );

        // findOneAndReplace returning AFTER document
        runner.when(
                camel().send()
                        .endpoint(findOneAndReplaceEndpoint, true)
                        .message()
                        .header(MongoDbConstants.CRITERIA, "{ \"_id\": \"foa-1\" }")
                        .header(MongoDbConstants.RETURN_DOCUMENT, ReturnDocument.AFTER)
                        .body("{ \"_id\": \"foa-1\", \"status\": \"REPLACED\", \"version\": 3 }")
        );

        runner.then(
                camel().receive()
                        .endpoint(findOneAndReplaceEndpoint, true)
                        .message()
                        .validate(JsonPathSupport.jsonPath()
                                .expression("$._id", "foa-1")
                                .expression("$.status", "REPLACED")
                                .expression("$.version", 3))
        );

        // findOneAndDelete returning deleted document
        runner.when(
                camel().send()
                        .endpoint(findOneAndDeleteEndpoint, true)
                        .message()
                        .body("{ \"_id\": \"foa-1\" }")
        );

        runner.then(
                camel().receive()
                        .endpoint(findOneAndDeleteEndpoint, true)
                        .message()
                        .validate(JsonPathSupport.jsonPath()
                                .expression("$._id", "foa-1")
                                .expression("$.status", "REPLACED"))
        );
    }

    @Test
    @CitrusTest
    void shouldExecuteBulkWrite(@CitrusResource TestCaseRunner runner) {
        String collection = "orders_bulk_write";
        EndpointProducerBuilder bulkWriteEndpoint = mongoEndpoint(collection, "bulkWrite");
        EndpointProducerBuilder findAllEndpoint = mongoEndpoint(collection, "findAll");

        List<WriteModel<Document>> bulkOps = List.of(
                new InsertOneModel<>(new Document("_id", "bw-1").append("status", "NEW")),
                new InsertOneModel<>(new Document("_id", "bw-2").append("status", "TEMP")),
                new UpdateOneModel<>(Filters.eq("_id", "bw-1"), Updates.set("status", "DONE")),
                new DeleteOneModel<>(Filters.eq("_id", "bw-2"))
        );

        runner.when(
                camel().send()
                        .endpoint(bulkWriteEndpoint, true)
                        .message(new DefaultMessage(bulkOps)
                                .setHeader(MongoDbConstants.BULK_ORDERED, true))
        );

        runner.then(
                camel().receive()
                        .endpoint(bulkWriteEndpoint, true)
                        .validate((message, context) -> {
                            BulkWriteResult result = assertInstanceOf(BulkWriteResult.class, message.getPayload());
                            assertEquals(2, result.getInsertedCount());
                            assertEquals(1, result.getModifiedCount());
                            assertEquals(1, result.getDeletedCount());
                        })
        );

        runner.when(
                camel().send()
                        .endpoint(findAllEndpoint, true)
                        .message()
                        .body("")
        );

        runner.then(
                camel().receive()
                        .endpoint(findAllEndpoint, true)
                        .message()
                        .body("[ { \"_id\": \"bw-1\", \"status\": \"DONE\" } ]")
        );
    }

    @Test
    @CitrusTest
    void shouldExecuteAggregatePipeline(@CitrusResource TestCaseRunner runner) {
        String collection = "orders_aggregate";
        EndpointProducerBuilder insertEndpoint = mongoEndpoint(collection, "insert");
        EndpointProducerBuilder aggregateEndpoint = mongoEndpoint(collection, "aggregate");

        runner.when(
                camel().send()
                        .endpoint(insertEndpoint, false)
                        .message(new DefaultMessage(List.of(
                                new Document("region", "EU").append("status", "PAID").append("amount", 100),
                                new Document("region", "EU").append("status", "PAID").append("amount", 50),
                                new Document("region", "US").append("status", "PAID").append("amount", 75),
                                new Document("region", "US").append("status", "CANCELLED").append("amount", 999)
                        )))
        );

        String pipeline = """
                [
                  { "$match": { "status": "PAID" } },
                  { "$group": { "_id": "$region", "total": { "$sum": "$amount" }, "count": { "$sum": 1 } } },
                  { "$sort": { "_id": 1 } }
                ]
                """.trim();

        runner.when(
                camel().send()
                        .endpoint(aggregateEndpoint, true)
                        .message()
                        .body(pipeline)
        );

        runner.then(
                camel().receive()
                        .endpoint(aggregateEndpoint, true)
                        .message()
                        .validate(JsonPathSupport.jsonPath()
                                .expression("$.length()", 2)
                                .expression("$[0]._id", "EU")
                                .expression("$[0].total", 150)
                                .expression("$[0].count", 2)
                                .expression("$[1]._id", "US")
                                .expression("$[1].total", 75))
                        .extract(fromBody()
                                .expression("$[0].total", "euTotal"))
        );

        runner.then(context -> assertEquals("150", context.getVariable("euTotal")));
    }

    @Test
    @CitrusTest
    void shouldExecuteDbStatsColStatsAndCommand(@CitrusResource TestCaseRunner runner) {
        String collection = "orders_stats_cmd";
        EndpointProducerBuilder insertEndpoint = mongoEndpoint(collection, "insert");
        EndpointProducerBuilder dbStatsEndpoint = mongoEndpoint(collection, "getDbStats");
        EndpointProducerBuilder colStatsEndpoint = mongoEndpoint(collection, "getColStats");
        EndpointProducerBuilder commandEndpoint = mongoEndpoint(collection, "command");

        // Ensure collection exists for colStats
        runner.when(
                camel().send()
                        .endpoint(insertEndpoint, false)
                        .message()
                        .body("{ \"_id\": \"stats-1\" }")
        );

        // getDbStats
        runner.when(
                camel().send()
                        .endpoint(dbStatsEndpoint, true)
                        .message()
                        .body("")
        );

        runner.then(
                camel().receive()
                        .endpoint(dbStatsEndpoint, true)
                        .message()
                        .validate(JsonPathSupport.jsonPath()
                                .expression("$.db", DATABASE)
                                .expression("$.ok", 1.0))
        );

        // getColStats
        runner.when(
                camel().send()
                        .endpoint(colStatsEndpoint, true)
                        .message()
                        .body("")
        );

        runner.then(
                camel().receive()
                        .endpoint(colStatsEndpoint, true)
                        .message()
                        .validate(JsonPathSupport.jsonPath()
                                .expression("$.ns", DATABASE + "." + collection)
                                .expression("$.ok", 1.0))
        );

        // command (ping)
        runner.when(
                camel().send()
                        .endpoint(commandEndpoint, true)
                        .message()
                        .body("{ \"ping\": 1 }")
        );

        runner.then(
                camel().receive()
                        .endpoint(commandEndpoint, true)
                        .message()
                        .validate(JsonPathSupport.jsonPath()
                                .expression("$.ok", 1.0))
        );
    }

    @Test
    @CitrusTest
    void shouldSerializeBsonTypesAndEdgePayloads(@CitrusResource TestCaseRunner runner) {
        String collection = "orders_bson_types";
        EndpointProducerBuilder insertEndpoint = mongoEndpoint(collection, "insert");
        EndpointProducerBuilder findOneEndpoint = mongoEndpoint(collection, "findOneByQuery");
        EndpointProducerBuilder findAllEndpoint = mongoEndpoint(collection, "findAll");

        ObjectId oid = new ObjectId();
        Document richDoc = new Document("_id", oid)
                .append("orderId", "BSON-1")
                .append("amount", Decimal128.parse("123.45"))
                .append("shipping", new Document("city", "Chisinau").append("express", true))
                .append("tags", List.of("vip", "priority"))
                .append("coupon", null);

        runner.when(
                camel().send()
                        .endpoint(insertEndpoint, false)
                        .message(new DefaultMessage(richDoc))
        );

        runner.when(
                camel().send()
                        .endpoint(findOneEndpoint, true)
                        .message()
                        .body("{ \"orderId\": \"BSON-1\" }")
        );

        runner.then(
                camel().receive()
                        .endpoint(findOneEndpoint, true)
                        .message()
                        .validate(JsonPathSupport.jsonPath()
                                .expression("$._id.$oid", oid.toHexString())
                                .expression("$.amount.$numberDecimal", "123.45")
                                .expression("$.shipping.city", "Chisinau")
                                .expression("$.shipping.express", true)
                                .expression("$.tags[0]", "vip")
                                .expression("$.tags.length()", 2)
                                .expression("$.coupon", null))
        );

        // Empty findAll -> "[]"
        runner.when(
                camel().send()
                        .endpoint(findAllEndpoint, true)
                        .message()
                        .header(MongoDbConstants.CRITERIA, "{ \"orderId\": \"DOES-NOT-EXIST\" }")
                        .body("")
        );

        runner.then(
                camel().receive()
                        .endpoint(findAllEndpoint, true)
                        .message()
                        .body("[]")
        );

        // Miss on findOneByQuery -> null/empty body
        runner.when(
                camel().send()
                        .endpoint(findOneEndpoint, true)
                        .message()
                        .body("{ \"orderId\": \"DOES-NOT-EXIST\" }")
        );

        runner.then(
                camel().receive()
                        .endpoint(findOneEndpoint, true)
                        .validate((message, context) -> {
                            Object payload = message.getPayload();
                            assertTrue(payload == null || "".equals(payload),
                                    () -> "Expected null or empty payload on findOneByQuery miss, got: " + payload);
                        })
        );
    }

    @Test
    @CitrusTest
    void shouldPollEventuallyConsistentDocumentWithRepeatOnError(@CitrusResource TestCaseRunner runner) {
        String collection = "orders_eventual_consistency";
        EndpointProducerBuilder findOneEndpoint = mongoEndpoint(collection, "findOneByQuery");

        CompletableFuture<Void> delayedInsert = CompletableFuture.runAsync(() -> {
            try {
                TimeUnit.MILLISECONDS.sleep(350);
                ordersDb.getDatabase(DATABASE)
                        .getCollection(collection)
                        .insertOne(new Document("orderId", "ASYNC-1").append("status", "READY"));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });

        runner.given(doFinally().actions(context -> delayedInsert.cancel(true)));

        runner.then(
                repeatOnError()
                        .until("i = 15")
                        .autoSleep(Duration.ofMillis(150))
                        .actions(
                                camel().send()
                                        .endpoint(findOneEndpoint, true)
                                        .message()
                                        .body("{ \"orderId\": \"ASYNC-1\" }"),
                                camel().receive()
                                        .endpoint(findOneEndpoint, true)
                                        .message()
                                        .validate(JsonPathSupport.jsonPath()
                                                .expression("$.orderId", "ASYNC-1")
                                                .expression("$.status", "READY"))
                        )
        );

        runner.then(context -> delayedInsert.join());
    }

    @Test
    @CitrusTest
    void shouldHandleErrorsForInvalidOperationAndUnreachableMongoDb(@CitrusResource TestCaseRunner runner) {
        String collection = "orders_errors";
        EndpointProducerBuilder findOneEndpoint = mongoEndpoint(collection, "findOneByQuery");

        // Invalid JSON query on inOut sync endpoint -> EXCHANGE_FAILED=true
        runner.when(
                camel().send()
                        .endpoint(findOneEndpoint, true)
                        .message()
                        .body("{ invalid json")
        );

        runner.then(
                camel().receive()
                        .endpoint(findOneEndpoint, true)
                        .message()
                        .header(CamelMessageHeaders.EXCHANGE_FAILED, true)
                        .header(CamelMessageHeaders.EXCHANGE_EXCEPTION, "@notEmpty()@")
        );

        // Invalid CamelMongoDbOperation header -> EXCHANGE_FAILED=true
        EndpointProducerBuilder invalidOpEndpoint = mongoEndpoint(collection, "count");

        runner.when(
                camel().send()
                        .endpoint(invalidOpEndpoint, true)
                        .message()
                        .header(MongoDbConstants.OPERATION_HEADER, "nonExistentOperation")
                        .body("{}")
        );

        runner.then(
                camel().receive()
                        .endpoint(invalidOpEndpoint, true)
                        .message()
                        .header(CamelMessageHeaders.EXCHANGE_FAILED, true)
                        .header(CamelMessageHeaders.EXCHANGE_EXCEPTION, "@notEmpty()@")
        );

        // Unreachable MongoDB client -> inOnly throws CitrusRuntimeException, inOut sets EXCHANGE_FAILED=true
        MongoClient unreachableClient = MongoClients.create(
                "mongodb://127.0.0.1:1/?serverSelectionTimeoutMS=500&connectTimeoutMS=500");
        runner.given(doFinally().actions(context -> unreachableClient.close()));
        runner.given(camel().bind("unreachableMongo", unreachableClient));

        EndpointProducerBuilder unreachableEndpoint = mongodb("unreachableMongo")
                .mongoConnection("#unreachableMongo")
                .database(DATABASE)
                .collection(collection)
                .operation("count");

        runner.then(
                assertException()
                        .exception(CitrusRuntimeException.class)
                        .when(
                                camel().send()
                                        .endpoint(unreachableEndpoint, false)
                                        .message()
                                        .body("{}")
                        )
        );

        runner.when(
                camel().send()
                        .endpoint(unreachableEndpoint, true)
                        .message()
                        .body("{}")
        );

        runner.then(
                camel().receive()
                        .endpoint(unreachableEndpoint, true)
                        .message()
                        .header(CamelMessageHeaders.EXCHANGE_FAILED, true)
                        .header(CamelMessageHeaders.EXCHANGE_EXCEPTION, "@notEmpty()@")
        );
    }

    @Test
    @CitrusTest
    void shouldExposeRawDocumentAndJsonOnSameMessage(@CitrusResource TestCaseRunner runner) {
        String collection = "orders_lazy_json";
        EndpointProducerBuilder insertEndpoint = mongoEndpoint(collection, "insert");
        EndpointProducerBuilder findOneEndpoint = mongoEndpoint(collection, "findOneByQuery");

        runner.when(
                camel().send()
                        .endpoint(insertEndpoint, true)
                        .message()
                        .body("{ \"orderId\": \"LAZY-1\", \"status\": \"NEW\" }")
        );

        runner.then(
                camel().receive()
                        .endpoint(insertEndpoint, true)
                        .message()
        );

        runner.when(
                camel().send()
                        .endpoint(findOneEndpoint, true)
                        .message()
                        .body("{ \"orderId\": \"LAZY-1\" }")
        );

        runner.then(
                camel().receive()
                        .endpoint(findOneEndpoint, true)
                        .message()
                        .body("{ \"orderId\": \"LAZY-1\", \"status\": \"NEW\" }")
                        .validate((message, context) -> {
                            Document doc = assertInstanceOf(Document.class, message.getPayload());
                            assertEquals("LAZY-1", doc.getString("orderId"));
                            assertEquals(doc.toJson(), message.getPayload(String.class));
                        })
        );
    }

    @Test
    @CitrusTest
    void shouldPreserveRawDocumentWhenConvertStructuredBodyToJsonIsDisabled(@CitrusResource TestCaseRunner runner) {
        String collection = "orders_raw_opt_out";
        EndpointProducerBuilder insertEndpoint = mongoEndpoint(collection, "insert");
        String rawFindOneUri = "camel:sync:mongodb:ordersDb?database=" + DATABASE
                + "&collection=" + collection
                + "&operation=findOneByQuery&convertStructuredBodyToJson=false";

        runner.when(
                camel().send()
                        .endpoint(insertEndpoint, false)
                        .message()
                        .body("{ \"orderId\": \"RAW-1\", \"status\": \"RAW\" }")
        );

        runner.when(
                camel().send()
                        .endpoint(rawFindOneUri)
                        .message()
                        .body("{ \"orderId\": \"RAW-1\" }")
        );

        runner.then(
                camel().receive()
                        .endpoint(rawFindOneUri)
                        .validate((message, context) -> {
                            Document doc = assertInstanceOf(Document.class, message.getPayload());
                            assertEquals("RAW-1", doc.getString("orderId"));
                            assertEquals("RAW", doc.getString("status"));
                        })
        );
    }
}
