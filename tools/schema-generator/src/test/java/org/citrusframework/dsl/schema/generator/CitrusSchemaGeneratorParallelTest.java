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

package org.citrusframework.dsl.schema.generator;


import java.io.InputStream;
import java.net.URL;
import java.net.URLClassLoader;
import java.net.URLConnection;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class CitrusSchemaGeneratorParallelTest {

    private static final String ENTRY = "schemas/test.json";

    /** Libraries read their resources directly from the class loader, like the JSON schema validator does. */
    @Test
    void libraryReadsSurviveAnotherGeneratorClosingItsClassLoader(@TempDir Path tempDir) throws Exception {
        URL[] classpath = {createJar(tempDir).toUri().toURL()};
        boolean useCaches = URLConnection.getDefaultUseCaches("jar");
        try {
            URLConnection.setDefaultUseCaches("jar", true);
            CitrusSchemaGenerator.main(new String[]{tempDir.resolve("catalog").toString(), "1.0.0"});

            try (var reader = new URLClassLoader(classpath, null);
                 InputStream schema = reader.getResourceAsStream(ENTRY)) {
                assertNotNull(schema);
                try (var sibling = new URLClassLoader(classpath, null)) {
                    assertNotNull(sibling.getResourceAsStream(ENTRY));
                }
                assertEquals("{}", new String(schema.readAllBytes(), StandardCharsets.UTF_8));
            }
        } finally {
            URLConnection.setDefaultUseCaches("jar", useCaches);
        }
    }

    private static Path createJar(Path dir) throws Exception {
        Path jar = dir.resolve("schemas.jar");
        try (var out = new JarOutputStream(Files.newOutputStream(jar))) {
            out.putNextEntry(new JarEntry(ENTRY));
            out.write("{}".getBytes(StandardCharsets.UTF_8));
        }
        return jar;
    }
}
