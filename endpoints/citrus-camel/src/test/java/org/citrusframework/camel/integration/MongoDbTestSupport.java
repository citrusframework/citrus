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
import com.mongodb.client.MongoClients;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.mongodb.MongoDBContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Shared lazily started Testcontainers MongoDB fixture for Camel MongoDB integration tests.
 * Uses one container and {@link MongoClient} per JVM so cached Camel {@code MongoDbEndpoint}
 * instances in suite-scoped contexts never point to a closed client.
 */
public final class MongoDbTestSupport {

    public static final String DATABASE = "citrus_camel_test";
    private static final String MONGO_IMAGE = "mongo:8.2.2";

    private static volatile MongoDBContainer container;
    private static volatile MongoClient mongoClient;

    private MongoDbTestSupport() {
        // utility class
    }

    public static boolean isDockerAvailable() {
        try {
            return DockerClientFactory.instance().isDockerAvailable();
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static MongoClient getMongoClient() {
        ensureStarted();
        return mongoClient;
    }

    public static String getConnectionString() {
        ensureStarted();
        return container.getConnectionString();
    }

    private static void ensureStarted() {
        if (mongoClient != null) {
            return;
        }
        synchronized (MongoDbTestSupport.class) {
            if (mongoClient == null) {
                MongoDBContainer started = new MongoDBContainer(DockerImageName.parse(MONGO_IMAGE));
                started.start();
                MongoClient client = MongoClients.create(started.getConnectionString());
                container = started;
                mongoClient = client;

                Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                    try {
                        client.close();
                    } catch (Exception ignored) {
                        // ignore shutdown cleanup errors
                    }
                    try {
                        started.stop();
                    } catch (Exception ignored) {
                        // ignore shutdown cleanup errors
                    }
                }, "citrus-camel-mongodb-testcontainers-shutdown"));
            }
        }
    }
}
