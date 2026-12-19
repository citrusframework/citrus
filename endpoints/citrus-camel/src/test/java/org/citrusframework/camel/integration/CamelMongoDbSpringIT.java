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

import com.mongodb.client.MongoClient;
import org.apache.camel.builder.endpoint.dsl.MongoDbEndpointBuilderFactory.MongoDbEndpointBuilder;
import org.apache.camel.component.mongodb.MongoDbConstants;
import org.citrusframework.TestCaseRunner;
import org.citrusframework.annotations.CitrusResource;
import org.citrusframework.annotations.CitrusTest;
import org.citrusframework.junit.jupiter.spring.CitrusSpringSupport;
import org.citrusframework.spring.config.CitrusSpringConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.EnabledIf;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.parallel.Isolated;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.context.ContextConfiguration;

import static org.apache.camel.builder.endpoint.StaticEndpointBuilders.mongodb;
import static org.citrusframework.actions.CreateVariablesAction.Builder.createVariable;
import static org.citrusframework.camel.dsl.CamelSupport.camel;
import static org.citrusframework.dsl.MessageSupport.MessageBodySupport.fromBody;
import static org.citrusframework.json.dsl.JsonPathSupport.jsonPath;

@CitrusSpringSupport
@ContextConfiguration(classes = { CitrusSpringConfig.class, CamelMongoDbSpringIT.MongoDbSpringConfig.class })
@Isolated("Uses shared Testcontainers MongoDB instance")
// Windows: MongoDB ITs need Linux containers via Testcontainers (tracked in #2323).
@DisabledOnOs(OS.WINDOWS)
@EnabledIf("org.citrusframework.camel.integration.MongoDbTestSupport#isDockerAvailable")
public class CamelMongoDbSpringIT {

    private static final String CONNECTION_BEAN = "springOrdersDb";

    @Configuration
    static class MongoDbSpringConfig {

        @Bean(destroyMethod = "")
        public MongoClient springOrdersDb() {
            return MongoDbTestSupport.getMongoClient();
        }
    }

    private final java.util.Set<String> cleanedCollections = new java.util.HashSet<>();

    private MongoDbEndpointBuilder mongoEndpoint(String collection, String operation) {
        if (cleanedCollections.add(collection)) {
            MongoDbTestSupport.getMongoClient().getDatabase(MongoDbTestSupport.DATABASE).getCollection(collection).drop();
        }
        return mongodb(CONNECTION_BEAN)
                .database(MongoDbTestSupport.DATABASE)
                .collection(collection)
                .operation(operation);
    }

    @Test
    @CitrusTest
    void shouldQueryAndModifyOrdersUsingSpringBeanMongoClient(@CitrusResource TestCaseRunner runner) {
        String collection = "orders_spring_bean";

        runner.given(
                createVariable("orderId", "SPRING-ORD-1001")
        );

        MongoDbEndpointBuilder insertEndpoint = mongoEndpoint(collection, "insert");
        MongoDbEndpointBuilder findOneEndpoint = mongoEndpoint(collection, "findOneByQuery");
        MongoDbEndpointBuilder countEndpoint = mongoEndpoint(collection, "count");
        MongoDbEndpointBuilder removeEndpoint = mongoEndpoint(collection, "remove");

        runner.when(
                camel().send()
                        .endpoint(insertEndpoint, true)
                        .message()
                        .body("""
                                { "orderId": "${orderId}", "status": "NEW", "total": 42 }
                                """)
        );

        runner.then(
                camel().receive()
                        .endpoint(insertEndpoint, true)
                        .message()
                        .validate(jsonPath()
                                .expression("$.orderId", "${orderId}")
                                .expression("$.status", "NEW"))
        );

        runner.when(
                camel().send()
                        .endpoint(findOneEndpoint, true)
                        .message()
                        .body("""
                                { "orderId": "${orderId}" }
                                """)
        );

        runner.then(
                camel().receive()
                        .endpoint(findOneEndpoint, true)
                        .message()
                        .body("""
                                { "_id": "@ignore@", "orderId": "${orderId}", "status": "NEW", "total": 42 }
                                """)
                        .validate(jsonPath()
                                .expression("$.orderId", "@startsWith('SPRING-ORD-')@")
                                .expression("$._id.$oid", "@notEmpty()@"))
                        .extract(fromBody().expression("$._id.$oid", "extractedOrderId"))
        );

        runner.when(
                camel().send()
                        .endpoint(countEndpoint, true)
                        .message()
                        .body("""
                                { "orderId": "${orderId}" }
                                """)
        );

        runner.then(
                camel().receive()
                        .endpoint(countEndpoint, true)
                        .message()
                        .body("1")
        );

        runner.when(
                camel().send()
                        .endpoint(removeEndpoint, true)
                        .message()
                        .body("""
                                { "orderId": "${orderId}" }
                                """)
        );

        runner.then(
                camel().receive()
                        .endpoint(removeEndpoint, true)
                        .message()
                        .header(MongoDbConstants.RECORDS_AFFECTED, 1L)
        );
    }
}
