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

package org.citrusframework.launcher;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

public class CitrusLauncherIT {

    private static final Pattern ANSI_CODES = Pattern.compile("\\u001B\\[[0-9;]*m");

    @TempDir
    Path workDir;

    @Test
    void shouldPrintVersion() throws Exception {
        LauncherRun run = runLauncher("--version");

        assertEquals(0, run.exitCode(), plainOutput(run));
        assertTrue(plainOutput(run).contains(launcherVersion()));
    }

    @Test
    void shouldRunYamlTest() throws Exception {
        Path sample = Paths.get(System.getProperty("user.dir"))
                .resolve("src")
                .resolve("test")
                .resolve("resources")
                .resolve("launcher-sample.citrus.it.yaml");

        LauncherRun run = runLauncher("run", sample.toString(), "--offline=true");

        assertEquals(0, run.exitCode(), plainOutput(run));
        assertTrue(plainOutput(run).contains("Citrus rocks! With the launcher jar!"));
    }

    private String plainOutput(LauncherRun run) {
        String plain = ANSI_CODES.matcher(run.output()).replaceAll("");
        System.out.println(plain);
        return plain;
    }

    private String launcherVersion() {
        String name = findLauncherJar().getFileName().toString();
        return name.substring("citrus-launcher-".length(), name.length() - ".jar".length());
    }

    private LauncherRun runLauncher(String... args) throws Exception {
        Path jar = findLauncherJar();

        List<String> command = new ArrayList<>();
        command.add(Paths.get(System.getProperty("java.home"), "bin", "java").toString());
        command.add("-Dcitrus.jbang.work.dir=" + workDir.resolve(".citrus-jbang"));
        command.add("-jar");
        command.add(jar.toAbsolutePath().toString());
        command.addAll(Arrays.asList(args));

        ProcessBuilder builder = new ProcessBuilder(command);
        builder.directory(workDir.toFile());
        builder.redirectErrorStream(true);

        Process process = builder.start();
        String output;
        try (InputStream in = process.getInputStream()) {
            output = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }

        if (!process.waitFor(5, TimeUnit.MINUTES)) {
            process.destroyForcibly();
            fail("Citrus launcher did not terminate within timeout");
        }

        return new LauncherRun(process.exitValue(), output);
    }

    private Path findLauncherJar() {
        Path target = Paths.get(System.getProperty("user.dir")).resolve("target");
        try (Stream<Path> files = Files.list(target)) {
            return files.map(Path::getFileName)
                    .map(Path::toString)
                    .filter(name -> name.matches("citrus-launcher-.+\\.jar"))
                    .filter(name -> !name.endsWith("-sources.jar")
                            && !name.endsWith("-javadoc.jar")
                            && !name.endsWith("-tests.jar"))
                    .findFirst()
                    .map(target::resolve)
                    .orElseThrow(() -> new IllegalStateException("Launcher jar not found in " + target + " - run 'mvn package' first"));
        } catch (IOException e) {
            throw new IllegalStateException("Failed to lookup launcher jar in " + target, e);
        }
    }

    private record LauncherRun(int exitCode, String output) {
    }
}
