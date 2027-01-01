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

package org.citrusframework.spi;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

import org.citrusframework.exceptions.CitrusRuntimeException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PropertiesLoaderTest {

    private static final String ENTRY = "META-INF/citrus/test/builder";

    @Test
    void loadsFromJarWhileOtherClassLoadersClose(@TempDir Path tempDir) throws Exception {
        URL[] classpath = {createJar(tempDir).toUri().toURL()};

        AtomicBoolean done = new AtomicBoolean();
        CompletableFuture<Void> siblings = CompletableFuture.runAsync(() -> {
            while (!done.get()) {
                openAndCloseSibling(classpath);
            }
        });

        ClassLoader previous = Thread.currentThread().getContextClassLoader();
        try (var reader = new URLClassLoader(classpath, null)) {
            Thread.currentThread().setContextClassLoader(reader);
            for (int i = 0; i < 2000; i++) {
                assertEquals("org.citrusframework.Foo", PropertiesLoader.loadProperties(ENTRY).getProperty("type"));
            }
        } finally {
            Thread.currentThread().setContextClassLoader(previous);
            done.set(true);
            siblings.handle((result, error) -> null).join();
        }
    }

    @Test
    void failsOnMissingResource() {
        CitrusRuntimeException error = assertThrows(CitrusRuntimeException.class,
                () -> PropertiesLoader.loadProperties("META-INF/citrus/test/missing"));
        assertEquals("Failed to locate resource path 'META-INF/citrus/test/missing'!", error.getMessage());
    }

    private static Path createJar(Path dir) throws IOException {
        Path jar = dir.resolve("builders.jar");
        try (var out = new JarOutputStream(Files.newOutputStream(jar))) {
            out.putNextEntry(new JarEntry(ENTRY));
            out.write("type=org.citrusframework.Foo".getBytes(StandardCharsets.UTF_8));
        }
        return jar;
    }

    private static void openAndCloseSibling(URL[] classpath) {
        try (var sibling = new URLClassLoader(classpath, null);
             InputStream in = sibling.getResourceAsStream(ENTRY)) {
            if (in != null) {
                in.readAllBytes();
            }
        } catch (IOException | IllegalStateException e) {
            // siblings race each other for the cached jar, only the loader under test matters
        }
    }
}
