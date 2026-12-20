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

package org.citrusframework.jbang.cli.version;

import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.jar.Attributes;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

public class JBangVersionTest {

    @Test
    public void shouldUseExplicitVersionPropertyAndEnvironment() {
        Assertions.assertEquals("0.130.0",
                JBangVersion.detect("0.130.0", Map.of("JBANG_VERSION", "0.140.0")));
        Assertions.assertEquals("0.140.0",
                JBangVersion.detect(null, Map.of("JBANG_VERSION", "0.140.0")));
    }

    @Test
    public void shouldDetectVersionFromLaunchCommandManifest(@TempDir Path tempDir) throws Exception {
        Path binDir = Files.createDirectories(tempDir.resolve("bin"));
        Files.writeString(binDir.resolve("jbang"), "#!/bin/sh\n");
        writeJbangJar(binDir.resolve("jbang.jar"), "0.145.0");

        String version = JBangVersion.detect(null,
                Map.of("JBANG_LAUNCH_CMD", binDir.resolve("jbang").toString()));

        Assertions.assertEquals("0.145.0", version);
    }

    @Test
    public void shouldIgnoreUpdateCheckCacheVersion(@TempDir Path tempDir) throws Exception {
        Path cacheDir = Files.createDirectories(tempDir.resolve(".jbang/cache"));
        Files.writeString(cacheDir.resolve("version.txt"), "0.145.0");

        String version = JBangVersion.detect(null, Map.of());

        Assertions.assertEquals("unknown", version);
    }

    private static void writeJbangJar(Path jar, String version) throws Exception {
        Manifest manifest = new Manifest();
        manifest.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
        manifest.getMainAttributes().putValue("JBang-Version", version);
        try (OutputStream out = Files.newOutputStream(jar);
             JarOutputStream jarOut = new JarOutputStream(out, manifest)) {
            jarOut.flush();
        }
    }
}
