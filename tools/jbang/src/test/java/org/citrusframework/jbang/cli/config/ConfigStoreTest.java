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

package org.citrusframework.jbang.cli.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.citrusframework.jbang.cli.config.ConfigKeys.DSL;
import static org.citrusframework.jbang.cli.config.ConfigKeys.LOGGING_LEVEL;
import static org.citrusframework.jbang.cli.config.ConfigKeys.REPOS;
import static org.citrusframework.jbang.cli.config.ConfigKeys.RUNTIME;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfigStoreTest {

    @TempDir
    Path tempDir;

    private Path globalFile;
    private Path localFile;
    private ConfigStore store;

    @BeforeEach
    void setup() {
        globalFile = tempDir.resolve("global/nested/citrus-cli.properties");
        localFile = tempDir.resolve("local/nested/citrus-cli.properties");
        store = new ConfigStore(globalFile, localFile);
    }

    @Test
    void shouldStoreAndLoadPropertiesCreatingParentDirectories() {
        Properties properties = new Properties();
        properties.setProperty(DSL, "yaml");

        store.store(ConfigScope.GLOBAL, properties);

        assertTrue(Files.exists(globalFile));
        assertEquals("yaml", store.load(ConfigScope.GLOBAL).getProperty(DSL));
        assertEquals(globalFile, store.file(ConfigScope.GLOBAL));
        assertEquals(localFile, store.file(ConfigScope.LOCAL));
    }

    @Test
    void shouldPreserveUnrelatedPropertiesWhenUpdating() {
        Properties properties = new Properties();
        properties.setProperty(DSL, "yaml");
        store.store(ConfigScope.GLOBAL, properties);

        Properties loaded = store.load(ConfigScope.GLOBAL);
        loaded.setProperty(RUNTIME, "quarkus");
        store.store(ConfigScope.GLOBAL, loaded);

        Properties reloaded = store.load(ConfigScope.GLOBAL);
        assertEquals("yaml", reloaded.getProperty(DSL));
        assertEquals("quarkus", reloaded.getProperty(RUNTIME));
    }

    @Test
    void shouldWriteSortedPropertiesWithoutLeavingTempFiles() throws IOException {
        Properties properties = new Properties();
        properties.setProperty(RUNTIME, "quarkus");
        properties.setProperty(DSL, "yaml");
        properties.setProperty(LOGGING_LEVEL, "DEBUG");

        store.store(ConfigScope.GLOBAL, properties);

        List<String> lines = Files.readAllLines(globalFile, StandardCharsets.UTF_8).stream()
                .filter(line -> !line.isBlank())
                .filter(line -> !line.startsWith("#"))
                .toList();
        assertEquals(List.of("dsl=yaml", "logging-level=DEBUG", "runtime=quarkus"), lines);
        try (var files = Files.list(globalFile.getParent())) {
            assertEquals(List.of("citrus-cli.properties"),
                    files.map(path -> path.getFileName().toString()).toList());
        }
    }

    @Test
    void shouldLetLocalOverrideGlobalInEffectiveProperties() {
        store.store(ConfigScope.GLOBAL, property(DSL, "yaml"));
        store.store(ConfigScope.GLOBAL, property(RUNTIME, "junit5"));
        store.store(ConfigScope.LOCAL, property(DSL, "xml"));

        Properties effective = store.loadEffective();

        assertEquals("xml", effective.getProperty(DSL));
        assertEquals("junit5", effective.getProperty(RUNTIME));
    }

    @Test
    void shouldReportScopeAndFileInLookup() {
        store.store(ConfigScope.GLOBAL, property(DSL, "yaml"));
        store.store(ConfigScope.LOCAL, property(DSL, "xml"));

        ConfigEntry local = store.lookup(DSL).orElseThrow();
        assertEquals(DSL, local.key());
        assertEquals("xml", local.value());
        assertEquals(ConfigScope.LOCAL, local.scope());
        assertEquals(localFile, local.file());

        store.store(ConfigScope.LOCAL, new Properties());
        ConfigEntry global = store.lookup(DSL).orElseThrow();
        assertEquals(ConfigScope.GLOBAL, global.scope());
        assertEquals(globalFile, global.file());
        assertEquals("yaml", global.value());
        assertTrue(store.lookup(RUNTIME).isEmpty());
    }

    @Test
    void shouldResolveInPrecedenceOrder() {
        store.store(ConfigScope.GLOBAL, property(DSL, "yaml"));
        store.store(ConfigScope.LOCAL, property(DSL, "xml"));

        assertEquals("groovy", store.resolve(DSL, "  groovy  ", "java"));
        assertEquals("xml", store.resolve(DSL, null, "java"));
        assertEquals("xml", store.resolve(DSL, "   ", "java"));

        store.store(ConfigScope.LOCAL, new Properties());
        assertEquals("yaml", store.resolve(DSL, null, "java"));
        assertEquals("junit5", store.resolve(RUNTIME, null, "junit5"));
    }

    @Test
    void shouldHandleMissingFiles() {
        assertTrue(store.load(ConfigScope.GLOBAL).isEmpty());
        assertTrue(store.load(ConfigScope.LOCAL).isEmpty());
        assertTrue(store.loadEffective().isEmpty());
        assertEquals("junit5", store.resolve(RUNTIME, null, "junit5"));
        assertFalse(Files.exists(globalFile));
    }

    @Test
    void shouldRoundTripValueContainingEquals() {
        store.store(ConfigScope.GLOBAL, property("custom.key", "a=b=c"));

        assertEquals("a=b=c", store.load(ConfigScope.GLOBAL).getProperty("custom.key"));
    }

    @Test
    void shouldWriteReadableUrlsWithoutEscapingColons() throws IOException {
        String value = "corp:https://repo.example.com/maven?a=b";
        store.store(ConfigScope.GLOBAL, property(REPOS, value));

        String content = Files.readString(globalFile, StandardCharsets.UTF_8);
        assertTrue(content.contains("repos=" + value), content);
        assertEquals(value, store.load(ConfigScope.GLOBAL).getProperty(REPOS));
    }

    @Test
    void shouldStripUtf8Bom() throws IOException {
        Files.createDirectories(globalFile.getParent());
        byte[] content = "dsl=yaml\n".getBytes(StandardCharsets.UTF_8);
        byte[] withBom = new byte[content.length + 3];
        withBom[0] = (byte) 0xEF;
        withBom[1] = (byte) 0xBB;
        withBom[2] = (byte) 0xBF;
        System.arraycopy(content, 0, withBom, 3, content.length);
        Files.write(globalFile, withBom);

        assertEquals("yaml", store.load(ConfigScope.GLOBAL).getProperty(DSL));
    }

    @Test
    void shouldFallbackToIso88591ForHandEditedFiles() throws IOException {
        Files.createDirectories(globalFile.getParent());
        String isoContent = "# J\u00f6rg's settings\ndsl=yaml\n";
        Files.write(globalFile, isoContent.getBytes(StandardCharsets.ISO_8859_1));

        assertEquals("yaml", store.load(ConfigScope.GLOBAL).getProperty(DSL));
    }

    @Test
    void shouldPreserveSymlinkWhenWriting() throws IOException {
        Path realTarget = tempDir.resolve("dotfiles/citrus-cli.properties");
        Files.createDirectories(realTarget.getParent());
        Files.writeString(realTarget, "dsl=xml\n", StandardCharsets.UTF_8);
        Files.createDirectories(globalFile.getParent());
        Files.createSymbolicLink(globalFile, realTarget);

        store.store(ConfigScope.GLOBAL, property(DSL, "yaml"));

        assertTrue(Files.isSymbolicLink(globalFile));
        assertEquals("yaml", store.load(ConfigScope.GLOBAL).getProperty(DSL));
        assertTrue(Files.readString(realTarget, StandardCharsets.UTF_8).contains("dsl=yaml"));
    }

    @Test
    void shouldPreserveExistingPosixPermissions() throws IOException {
        Assumptions.assumeTrue(Files.getFileStore(tempDir).supportsFileAttributeView("posix"));
        Files.createDirectories(globalFile.getParent());
        Files.writeString(globalFile, "dsl=xml\n", StandardCharsets.UTF_8);
        var permissions = PosixFilePermissions.fromString("rw-r--r--");
        Files.setPosixFilePermissions(globalFile, permissions);

        store.store(ConfigScope.GLOBAL, property(DSL, "yaml"));

        assertEquals(permissions, Files.getPosixFilePermissions(globalFile));
    }

    @Test
    void shouldAllowEmptyReposToClearInheritedValue() {
        store.store(ConfigScope.GLOBAL, property(REPOS, "https://repo.example.com/maven"));
        store.store(ConfigScope.LOCAL, property(REPOS, ""));

        assertEquals("", store.resolve(REPOS, null, "fallback"));
    }

    @Test
    void shouldUpdateConcurrentlyWithoutLosingEntries() throws Exception {
        int updates = 8;
        ExecutorService executor = Executors.newFixedThreadPool(updates);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<?>> futures = new java.util.ArrayList<>();
            for (int i = 0; i < updates; i++) {
                int index = i;
                futures.add(executor.submit(() -> {
                    start.await();
                    store.update(ConfigScope.GLOBAL, properties -> properties.setProperty("key" + index, "value" + index));
                    return null;
                }));
            }
            start.countDown();
            for (Future<?> future : futures) {
                future.get(10, TimeUnit.SECONDS);
            }
        } finally {
            executor.shutdownNow();
        }

        Properties properties = store.load(ConfigScope.GLOBAL);
        for (int i = 0; i < updates; i++) {
            assertEquals("value" + i, properties.getProperty("key" + i));
        }
    }

    @Test
    void shouldReportFilePathForMalformedFile() throws IOException {
        Files.createDirectories(globalFile.getParent());
        Files.writeString(globalFile, "dsl=\\uZZZZ\n", StandardCharsets.UTF_8);

        ConfigException exception = assertThrows(ConfigException.class, () -> store.load(ConfigScope.GLOBAL));

        assertTrue(exception.getMessage().contains(globalFile.toString()), exception.getMessage());
    }

    @Test
    void shouldReportFilePathForUnreadableFile() throws IOException {
        Assumptions.assumeTrue(Files.getFileStore(tempDir).supportsFileAttributeView("posix"));
        Files.createDirectories(globalFile.getParent());
        Files.writeString(globalFile, "dsl=yaml\n", StandardCharsets.UTF_8);
        Path lockedDirectory = globalFile.getParent();
        Files.setPosixFilePermissions(lockedDirectory, Set.of());
        try {
            Assumptions.assumeFalse(Files.isReadable(globalFile),
                    "Skipping unreadable file test because permissions do not block access");
            ConfigException exception = assertThrows(ConfigException.class, () -> store.load(ConfigScope.GLOBAL));
            assertTrue(exception.getMessage().contains(globalFile.toString()), exception.getMessage());
        } finally {
            Files.setPosixFilePermissions(lockedDirectory, PosixFilePermissions.fromString("rwx------"));
        }
    }

    @Test
    void shouldRejectInvalidConfiguredValueWithMetadata() {
        store.store(ConfigScope.GLOBAL, property(DSL, "cobol"));

        ConfigException exception = assertThrows(ConfigException.class, () -> store.resolve(DSL, null, null));

        assertTrue(exception.getMessage().contains("'cobol'"), exception.getMessage());
        assertTrue(exception.getMessage().contains("'dsl'"), exception.getMessage());
        assertTrue(exception.getMessage().contains(globalFile.toString()), exception.getMessage());
    }

    private static Properties property(String key, String value) {
        Properties properties = new Properties();
        properties.setProperty(key, value);
        return properties;
    }
}
