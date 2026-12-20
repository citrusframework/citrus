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

package org.citrusframework.jbang.cli.commands;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import com.sun.net.httpserver.HttpServer;
import org.citrusframework.CitrusVersion;
import org.citrusframework.jbang.cli.CitrusJBangMain;
import org.citrusframework.jbang.cli.JsonSupport;
import org.citrusframework.jbang.cli.version.VersionCache;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.ResourceLock;
import tools.jackson.databind.JsonNode;

@ResourceLock("citrus-jbang-version")
public class VersionCommandTest extends CommandTest {

    private static final String URL_PROPERTY = "citrus.jbang.version.list.url";
    private static final String CACHE_PROPERTY = "citrus.jbang.version.cache.file";
    private static final String TTL_PROPERTY = "citrus.jbang.version.cache.ttl";
    private static final String JBANG_VERSION_PROPERTY = "jbang.version";

    private String previousUrl;
    private String previousCache;
    private String previousTtl;
    private String previousJBangVersion;

    private HttpServer server;
    private final AtomicInteger requests = new AtomicInteger();

    @TempDir
    Path tempDir;

    @BeforeEach
    public void saveProperties() {
        previousUrl = System.getProperty(URL_PROPERTY);
        previousCache = System.getProperty(CACHE_PROPERTY);
        previousTtl = System.getProperty(TTL_PROPERTY);
        previousJBangVersion = System.getProperty(JBANG_VERSION_PROPERTY);
        System.setProperty(CACHE_PROPERTY, tempDir.resolve("version-list.json").toString());
        System.clearProperty(TTL_PROPERTY);
    }

    @AfterEach
    public void restoreProperties() {
        restore(URL_PROPERTY, previousUrl);
        restore(CACHE_PROPERTY, previousCache);
        restore(TTL_PROPERTY, previousTtl);
        restore(JBANG_VERSION_PROPERTY, previousJBangVersion);
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    public void shouldListVersionsInTableAndUseCache() throws Exception {
        startServer(200);

        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("version", "list");

        String output = printer.getOutput();
        Assertions.assertTrue(output.contains("VERSION"));
        Assertions.assertTrue(output.contains("RELEASE DATE"));
        Assertions.assertTrue(output.contains("JDK"));
        Assertions.assertTrue(output.contains("LTS"));
        Assertions.assertTrue(output.contains("4.5.0"));
        Assertions.assertTrue(output.contains("2024-12-11"));
        Assertions.assertTrue(output.contains("17+"));
        Assertions.assertTrue(output.contains("✓"));
        Assertions.assertTrue(output.indexOf("4.10.0") < output.indexOf("4.5.0"));
        Assertions.assertTrue(output.indexOf("4.5.0") < output.indexOf("4.4.2"));
        Assertions.assertEquals(1, requests.get());

        main.execute("version", "list");
        Assertions.assertEquals(1, requests.get(), "second call should use cache");

        main.execute("version", "list", "--fresh");
        Assertions.assertEquals(2, requests.get(), "--fresh should bypass cache");
    }

    @Test
    public void shouldFilterLtsVersions() throws Exception {
        startServer(200);

        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("version", "list", "--lts");

        String output = printer.getOutput();
        Assertions.assertTrue(output.contains("4.3.0"));
        Assertions.assertTrue(output.contains("4.5.0"));
        Assertions.assertFalse(output.contains("4.4.2"));
        Assertions.assertFalse(output.contains("5.2.0"));
    }

    @Test
    public void shouldFilterVersionRangeAndPrintJson() throws Exception {
        startServer(200);

        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("version", "list", "--from-version", "4.4.0", "--to-version", "4.5.0", "--json");

        JsonNode json = JsonSupport.json().readTree(printer.getOutput());
        Assertions.assertTrue(json.isArray());
        Assertions.assertEquals(2, json.size());
        Assertions.assertEquals("4.5.0", json.get(0).path("version").asString());
        Assertions.assertEquals("2024-12-11", json.get(0).path("releaseDate").asString());
        Assertions.assertEquals(17, json.get(0).path("minJdk").asInt());
        Assertions.assertEquals("17+", json.get(0).path("jdk").asString());
        Assertions.assertTrue(json.get(0).path("lts").asBoolean());
        Assertions.assertTrue(json.get(0).has("eol"));
        Assertions.assertEquals("4.4.2", json.get(1).path("version").asString());
        Assertions.assertTrue(json.get(1).has("lts"));
        Assertions.assertFalse(json.get(1).path("lts").asBoolean());
    }

    @Test
    public void shouldSortByDate() throws Exception {
        startServer(200);

        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("version", "list", "--sort", "date", "--json");

        JsonNode json = JsonSupport.json().readTree(printer.getOutput());
        Assertions.assertEquals("5.2.0", json.get(0).path("version").asString());
        Assertions.assertEquals("5.0.0", json.get(1).path("version").asString());
        Assertions.assertEquals("4.10.0", json.get(2).path("version").asString());
    }

    @Test
    public void shouldFallbackToStaleCacheWhenUnreachable() throws Exception {
        Path cacheFile = Path.of(System.getProperty(CACHE_PROPERTY));
        String fixture = fixtureResponse();
        new VersionCache(cacheFile, Duration.ofHours(24)).write(fixture);
        markExpired(cacheFile);

        startServer(500);

        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("version", "list");

        String output = printer.getOutput();
        Assertions.assertTrue(printer.getWarningOutput().contains("using cached version list"));
        Assertions.assertFalse(output.contains("using cached version list"));
        Assertions.assertTrue(output.contains("4.5.0"));
        Assertions.assertEquals(1, requests.get());
    }

    @Test
    public void shouldNotCacheMalformedResponse() throws Exception {
        startServer(200, "<html><body>login required</body></html>");

        CitrusJBangMain main = createCitrusJBangMain(1);
        main.execute("version", "list");

        Assertions.assertTrue(printer.getOutput().contains("Unexpected Maven Central metadata"));
        Assertions.assertFalse(Files.exists(Path.of(System.getProperty(CACHE_PROPERTY))));
    }

    @Test
    public void shouldTreatMalformedFreshCacheAsMiss() throws Exception {
        Path cacheFile = Path.of(System.getProperty(CACHE_PROPERTY));
        Files.writeString(cacheFile, "<html>not metadata</html>");
        startServer(200);

        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("version", "list");

        Assertions.assertEquals(1, requests.get());
        Assertions.assertTrue(printer.getOutput().contains("4.5.0"));
    }

    @Test
    public void shouldKeepJsonOutputCleanWhenCacheUnwritable() throws Exception {
        Path blocker = tempDir.resolve("not-a-directory");
        Files.writeString(blocker, "blocked");
        System.setProperty(CACHE_PROPERTY, blocker.resolve("version-list.json").toString());
        startServer(200);

        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("version", "list", "--json");

        JsonNode json = JsonSupport.json().readTree(printer.getOutput());
        Assertions.assertTrue(json.isArray());
        Assertions.assertTrue(printer.getWarningOutput().contains("unable to cache Citrus version list"));
    }

    @Test
    public void shouldWarnOnStderrForJsonWithStaleCache() throws Exception {
        Path cacheFile = Path.of(System.getProperty(CACHE_PROPERTY));
        new VersionCache(cacheFile, Duration.ofHours(24)).write(fixtureResponse());
        markExpired(cacheFile);
        startServer(500);

        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("version", "list", "--json");

        JsonNode json = JsonSupport.json().readTree(printer.getOutput());
        Assertions.assertTrue(json.isArray());
        Assertions.assertTrue(printer.getWarningOutput().contains("using cached version list"));
    }

    @Test
    public void shouldFailGracefullyWhenUnreachableWithoutCache() throws Exception {
        startServer(500);

        CitrusJBangMain main = createCitrusJBangMain(1);
        main.execute("version", "list");

        String output = printer.getOutput();
        Assertions.assertTrue(output.contains("Maven Central is unreachable"));
        Assertions.assertFalse(output.contains("Exception"));
    }

    @Test
    public void shouldFailFreshWhenUnreachableEvenWithStaleCache() throws Exception {
        Path cacheFile = Path.of(System.getProperty(CACHE_PROPERTY));
        new VersionCache(cacheFile, Duration.ofHours(24)).write(fixtureResponse());
        markExpired(cacheFile);

        startServer(500);

        CitrusJBangMain main = createCitrusJBangMain(1);
        main.execute("version", "list", "--fresh");

        Assertions.assertTrue(printer.getOutput().contains("Maven Central is unreachable"));
    }

    @Test
    public void shouldFailOnInvalidSortOption() throws Exception {
        startServer(200);

        CitrusJBangMain main = createCitrusJBangMain(1);
        main.execute("version", "list", "--sort", "invalid");

        Assertions.assertTrue(printer.getOutput().contains("Unsupported sort option"));
    }

    @Test
    public void shouldRespectConfiguredTtl() throws Exception {
        startServer(200);

        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("version", "list", "--ttl", "1s");
        Assertions.assertEquals(1, requests.get());

        Path cacheFile = Path.of(System.getProperty(CACHE_PROPERTY));
        cacheFile.toFile().setLastModified(System.currentTimeMillis() - 5_000);

        main.execute("version", "list", "--ttl", "1s");
        Assertions.assertEquals(2, requests.get());
    }

    @Test
    public void shouldGetCurrentVersion() {
        System.setProperty(JBANG_VERSION_PROPERTY, "0.130.0");

        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("version", "get");

        String output = printer.getOutput();
        Assertions.assertTrue(output.contains("Citrus version: " + CitrusVersion.version()));
        Assertions.assertTrue(output.contains("Java version: " + System.getProperty("java.version")));
        Assertions.assertTrue(output.contains("JBang version: 0.130.0"));
    }

    @Test
    public void shouldShowVersionCommandHelp() {
        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("version");
        Assertions.assertTrue(printer.getOutput().contains("version commands"));

        main.execute("version", "list", "--help");
        main.execute("version", "get", "--help");
    }

    private void startServer(int status) throws IOException {
        startServer(status, fixtureResponse());
    }

    private void startServer(int status, String body) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/maven-metadata.xml", exchange -> {
            requests.incrementAndGet();
            byte[] bytes = (status == 200 ? body : "<error>unavailable</error>").getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/xml");
            exchange.sendResponseHeaders(status, bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
        server.start();
        System.setProperty(URL_PROPERTY,
                "http://127.0.0.1:" + server.getAddress().getPort() + "/maven-metadata.xml");
    }

    private static void markExpired(Path file) throws IOException {
        java.nio.file.Files.setLastModifiedTime(file,
                FileTime.fromMillis(System.currentTimeMillis() - Duration.ofHours(25).toMillis()));
    }

    private static String fixtureResponse() {
        return "<metadata><versioning><versions>"
                + "<version>4.3.0</version>"
                + "<version>4.4.2</version>"
                + "<version>4.5.0</version>"
                + "<version>4.10.0</version>"
                + "<version>5.0.0</version>"
                + "<version>5.2.0</version>"
                + "</versions></versioning></metadata>";
    }

    private static void restore(String property, String value) {
        if (value == null) {
            System.clearProperty(property);
        } else {
            System.setProperty(property, value);
        }
    }
}
