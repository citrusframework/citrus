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

package org.citrusframework.jbang.cli.doctor;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class HttpMavenCentralProbeTest {

    @Test
    public void shouldSucceedOnOkResponse() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/org/citrusframework/citrus-api/4.5.0/citrus-api-4.5.0.pom", exchange -> {
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.start();
        try {
            HttpMavenCentralProbe probe = new HttpMavenCentralProbe(
                    "http://127.0.0.1:" + server.getAddress().getPort(), Duration.ofSeconds(5));
            Assertions.assertTrue(probe.isReachable("org.citrusframework:citrus-api:4.5.0", false));
        } finally {
            server.stop(0);
        }
    }

    @Test
    public void shouldFailOnNotFoundResponse() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            exchange.sendResponseHeaders(404, -1);
            exchange.close();
        });
        server.start();
        try {
            HttpMavenCentralProbe probe = new HttpMavenCentralProbe(
                    "http://127.0.0.1:" + server.getAddress().getPort(), Duration.ofSeconds(5));
            Assertions.assertFalse(probe.isReachable("org.citrusframework:citrus-api:5.3.0-SNAPSHOT", true));
        } finally {
            server.stop(0);
        }
    }

    @Test
    public void shouldUseSnapshotRepositoryForSnapshotVersion() throws Exception {
        AtomicReference<String> requestedPath = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            requestedPath.set(exchange.getRequestURI().getPath());
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.start();
        try {
            String base = "http://127.0.0.1:" + server.getAddress().getPort();
            HttpMavenCentralProbe probe = new HttpMavenCentralProbe(
                    base + "/release", base + "/snapshot", Duration.ofSeconds(5));
            Assertions.assertTrue(probe.isReachable("org.citrusframework:citrus-api:5.3.0-SNAPSHOT", true));
            Assertions.assertEquals(
                    "/snapshot/org/citrusframework/citrus-api/5.3.0-SNAPSHOT/citrus-api-5.3.0-SNAPSHOT.pom",
                    requestedPath.get());
        } finally {
            server.stop(0);
        }
    }

    @Test
    public void shouldThrowOnUnreachableHost() {
        HttpMavenCentralProbe probe = new HttpMavenCentralProbe("http://127.0.0.1:1", Duration.ofMillis(500));
        Assertions.assertThrows(IOException.class,
                () -> probe.isReachable("org.citrusframework:citrus-api:4.5.0", false));
    }
}
