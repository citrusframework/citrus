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
import java.util.Collections;
import java.util.concurrent.atomic.AtomicBoolean;

import com.sun.net.httpserver.HttpServer;
import org.apache.camel.tooling.maven.MavenArtifact;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class DefaultMavenCentralProbeTest {

    @Test
    public void shouldResolveReleaseAndDirectlyReachCentral() throws Exception {
        HttpServer server = startServer(200);
        try {
            DefaultMavenCentralProbe probe = new DefaultMavenCentralProbe(
                    (gav, snapshots, transitive) -> Collections.singletonList((MavenArtifact) null),
                    new HttpMavenCentralProbe(baseUrl(server), Duration.ofSeconds(5)));

            MavenCentralProbe.Result result = probe.probe("org.citrusframework:citrus-api:4.5.0", false);

            Assertions.assertTrue(result.resolved());
            Assertions.assertTrue(result.directlyReachable());
        } finally {
            server.stop(0);
        }
    }

    @Test
    public void shouldReportResolvedIndirectlyWhenDirectCentralMissing() throws Exception {
        HttpServer server = startServer(404);
        try {
            DefaultMavenCentralProbe probe = new DefaultMavenCentralProbe(
                    (gav, snapshots, transitive) -> Collections.singletonList((MavenArtifact) null),
                    new HttpMavenCentralProbe(baseUrl(server), Duration.ofSeconds(5)));

            MavenCentralProbe.Result result = probe.probe("org.citrusframework:citrus-api:4.5.0", false);

            Assertions.assertTrue(result.resolved());
            Assertions.assertFalse(result.directlyReachable());
        } finally {
            server.stop(0);
        }
    }

    @Test
    public void shouldSkipDirectProbeWhenReleaseCannotBeResolved() throws Exception {
        DefaultMavenCentralProbe probe = new DefaultMavenCentralProbe(
                (gav, snapshots, transitive) -> Collections.emptyList(),
                new HttpMavenCentralProbe("http://127.0.0.1:1", Duration.ofMillis(500)));

        MavenCentralProbe.Result result = probe.probe("org.citrusframework:citrus-api:4.5.0", false);

        Assertions.assertFalse(result.resolved());
        Assertions.assertFalse(result.directlyReachable());
    }

    @Test
    public void shouldProbeSnapshotRepositoryAndRequestSnapshots() throws Exception {
        AtomicBoolean snapshotsRequested = new AtomicBoolean();
        HttpServer server = startServer(404);
        try {
            DefaultMavenCentralProbe probe = new DefaultMavenCentralProbe((gav, snapshots, transitive) -> {
                snapshotsRequested.set(snapshots);
                return Collections.emptyList();
            }, new HttpMavenCentralProbe(baseUrl(server), Duration.ofSeconds(5)));

            MavenCentralProbe.Result result = probe.probe("org.citrusframework:citrus-api:5.3.0-SNAPSHOT", true);

            Assertions.assertTrue(snapshotsRequested.get());
            Assertions.assertFalse(result.resolved());
            Assertions.assertFalse(result.directlyReachable());
        } finally {
            server.stop(0);
        }
    }

    @Test
    public void shouldPropagateConnectivityFailureForUnresolvedSnapshot() {
        DefaultMavenCentralProbe probe = new DefaultMavenCentralProbe(
                (gav, snapshots, transitive) -> Collections.emptyList(),
                new HttpMavenCentralProbe("http://127.0.0.1:1", Duration.ofMillis(500)));

        Assertions.assertThrows(IOException.class,
                () -> probe.probe("org.citrusframework:citrus-api:5.3.0-SNAPSHOT", true));
    }

    private HttpServer startServer(int statusCode) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            exchange.sendResponseHeaders(statusCode, -1);
            exchange.close();
        });
        server.start();
        return server;
    }

    private String baseUrl(HttpServer server) {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }
}
