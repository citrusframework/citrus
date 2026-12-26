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

package org.citrusframework.jbang.cli;

import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.tools.ToolProvider;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

public class CitrusJBangScriptTest {

    private static final Path DIST_SCRIPT = Path.of(
            System.getProperty("citrus.jbang.app", "../dist/CitrusJBang.java")).toAbsolutePath();

    private static final Path SOURCE_SCRIPT = DIST_SCRIPT.getParent()
            .resolveSibling("src/main/java/main/CitrusJBang.java");

    @Test
    public void shouldRunEntryPointOfCurrentReleases(@TempDir Path tempDir) throws Exception {
        assertScriptRuns(DIST_SCRIPT, "org.citrusframework.jbang.cli", tempDir.resolve("dist"));
        assertScriptRuns(SOURCE_SCRIPT, "org.citrusframework.jbang.cli", tempDir.resolve("source"));
    }

    @Test
    public void shouldRunEntryPointOf4xReleases(@TempDir Path tempDir) throws Exception {
        assertScriptRuns(DIST_SCRIPT, "org.citrusframework.jbang", tempDir.resolve("dist"));
        assertScriptRuns(SOURCE_SCRIPT, "org.citrusframework.jbang", tempDir.resolve("source"));
    }

    private static void assertScriptRuns(Path script, String entryPointPackage, Path workDir) throws Exception {
        Path classes = Files.createDirectories(workDir.resolve("classes"));
        Path stub = Files.writeString(workDir.resolve("CitrusJBangMain.java"), """
                package %s;

                public class CitrusJBangMain {
                    public static String received;

                    public static void run(String... args) {
                        received = String.join(" ", args);
                    }

                    public static void run(CitrusJBangMain main, String... args) {
                        throw new UnsupportedOperationException();
                    }
                }
                """.formatted(entryPointPackage));

        int exitCode = ToolProvider.getSystemJavaCompiler().run(null, null, null,
                "-d", classes.toString(), "-classpath", classes.toString(),
                stub.toString(), script.toString());
        Assertions.assertEquals(0, exitCode, () -> "Failed to compile " + script);

        try (URLClassLoader classLoader = new URLClassLoader(new URL[] { classes.toUri().toURL() },
                ClassLoader.getPlatformClassLoader())) {
            classLoader.loadClass("main.CitrusJBang")
                    .getMethod("main", String[].class)
                    .invoke(null, (Object) new String[] { "run", "--help" });

            Assertions.assertEquals("run --help", classLoader.loadClass(entryPointPackage + ".CitrusJBangMain")
                    .getField("received")
                    .get(null));
        }
    }
}
