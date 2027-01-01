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

package org.citrusframework.camel.cli;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

public class CamelLauncherSupportTest {

    public static final String CAMEL_CLI_JAR = "/opt/camel/camel-cli.jar";

    @Test
    public void shouldBuildBasicCommand() {
        CamelLauncherSupport launcher = new CamelLauncherSupport(CAMEL_CLI_JAR);

        List<String> command = launcher.buildCommand("run", List.of("route.yaml"));

        Assertions.assertEquals(5, command.size());
        Assertions.assertEquals(expectedDefaultJava(), command.get(0));
        Assertions.assertTrue(String.join(" ", command).endsWith("-jar %s run route.yaml".formatted(CAMEL_CLI_JAR)));
    }

    @Test
    public void shouldBuildCommandWithSystemProperties() {
        CamelLauncherSupport launcher = new CamelLauncherSupport(CAMEL_CLI_JAR);
        launcher.withSystemProperty("camel.cli.version", "4.10.0");

        List<String> command = launcher.buildCommand("run", List.of("route.yaml"));

        Assertions.assertEquals(6, command.size());
        Assertions.assertTrue(String.join(" ", command).contains("-Dcamel.cli.version=4.10.0"));
        Assertions.assertTrue(String.join(" ", command).contains("-jar %s".formatted(CAMEL_CLI_JAR)));
        Assertions.assertTrue(String.join(" ", command).endsWith("run route.yaml"));
    }

    @Test
    public void shouldBuildCommandWithMultipleArgs() {
        CamelLauncherSupport launcher = new CamelLauncherSupport(CAMEL_CLI_JAR);

        List<String> command = launcher.buildCommand("run", List.of("--name", "myIntegration", "route.yaml"));

        Assertions.assertEquals(7, command.size());
        Assertions.assertTrue(String.join(" ", command).endsWith("-jar %s run --name myIntegration route.yaml".formatted(CAMEL_CLI_JAR)));
    }

    @Test
    public void shouldKeepMessageBodyAsSingleArgument() {
        CamelLauncherSupport launcher = new CamelLauncherSupport(CAMEL_CLI_JAR);

        String body = "{\"greeting\": \"Hello World; <foo> & $bar\"}";
        List<String> command = launcher.buildCommand("cmd", List.of("send", "--body", body, "--reply"));

        // no shell is involved, so the body must neither be split nor quoted
        Assertions.assertEquals(List.of("cmd", "send", "--body", body, "--reply"), command.subList(3, command.size()));
    }

    @Test
    public void shouldBuildCommandWithNoArgs() {
        CamelLauncherSupport launcher = new CamelLauncherSupport(CAMEL_CLI_JAR);

        List<String> command = launcher.buildCommand("--version", List.of());

        Assertions.assertEquals(4, command.size());
        Assertions.assertTrue(String.join(" ", command).endsWith("-jar %s --version".formatted(CAMEL_CLI_JAR)));
    }

    @Test
    public void shouldBuildStopCommand() {
        CamelLauncherSupport launcher = new CamelLauncherSupport(CAMEL_CLI_JAR);

        List<String> command = launcher.buildCommand("stop", List.of("12345"));

        Assertions.assertEquals(5, command.size());
        Assertions.assertTrue(String.join(" ", command).endsWith("-jar %s stop 12345".formatted(CAMEL_CLI_JAR)));
    }

    @Test
    public void shouldNotUseShellWrapper() {
        CamelLauncherSupport launcher = new CamelLauncherSupport(CAMEL_CLI_JAR);

        List<String> command = launcher.buildCommand("ps", List.of());

        Assertions.assertEquals(4, command.size());
        Assertions.assertEquals(expectedDefaultJava(), command.get(0));
    }

    @Test
    public void shouldUseConfiguredJavaExecutable(@TempDir Path javaHome) {
        String customJava = javaHome.resolve("bin").resolve(javaExecutableName()).toString();
        CamelLauncherSupport launcher = new CamelLauncherSupport(CAMEL_CLI_JAR, customJava);

        Assertions.assertEquals(customJava, launcher.getJavaCommand());
        Assertions.assertEquals(customJava, launcher.buildCommand("ps", List.of()).get(0));
    }

    @Test
    public void shouldResolveRelativeJavaExecutableAgainstCurrentWorkingDir() {
        CamelLauncherSupport launcher = new CamelLauncherSupport(CAMEL_CLI_JAR, "tools/jdk/bin/java");

        String expected = Paths.get("tools/jdk/bin/java").toAbsolutePath().toString();
        Assertions.assertEquals(expected, launcher.getJavaCommand());
        Assertions.assertTrue(Paths.get(launcher.getJavaCommand()).isAbsolute());
    }

    @Test
    public void shouldKeepBareJavaCommandOnPath() {
        Assertions.assertEquals("java", new CamelLauncherSupport(CAMEL_CLI_JAR, "java").getJavaCommand());
        Assertions.assertEquals("java", new CamelLauncherSupport(CAMEL_CLI_JAR, " java ").getJavaCommand());
    }

    @Test
    public void shouldFallBackToJavaHomeWhenConfiguredJavaIsBlank() {
        Assertions.assertEquals(expectedDefaultJava(),
                new CamelLauncherSupport(CAMEL_CLI_JAR, "  ").getJavaCommand());
        Assertions.assertEquals(expectedDefaultJava(),
                new CamelLauncherSupport(CAMEL_CLI_JAR, null).getJavaCommand());
    }

    @Test
    public void shouldResolveJavaExecutableFromJavaHome(@TempDir Path javaHome) throws IOException {
        Path executable = Files.createDirectories(javaHome.resolve("bin"))
                .resolve(javaExecutableName());
        Files.createFile(executable);

        Assertions.assertEquals(executable.toString(), CamelLauncherSupport.resolveJavaCommand(javaHome.toString()));
    }

    @Test
    public void shouldFallBackToPathJavaWhenJavaHomeHasNoExecutable(@TempDir Path javaHome) {
        Assertions.assertEquals("java", CamelLauncherSupport.resolveJavaCommand(javaHome.toString()));
        Assertions.assertEquals("java", CamelLauncherSupport.resolveJavaCommand(null));
        Assertions.assertEquals("java", CamelLauncherSupport.resolveJavaCommand(""));
        Assertions.assertEquals("java", CamelLauncherSupport.resolveJavaCommand("  "));
    }

    private static String expectedDefaultJava() {
        Path candidate = Paths.get(System.getProperty("java.home"), "bin", javaExecutableName());
        return Files.isRegularFile(candidate) ? candidate.toString() : "java";
    }

    private static String javaExecutableName() {
        return CamelLauncherSupport.IS_OS_WINDOWS ? "java.exe" : "java";
    }

    @Test
    public void shouldSetWorkingDir() {
        CamelLauncherSupport launcher = new CamelLauncherSupport(CAMEL_CLI_JAR);

        launcher.workingDir(Path.of("/tmp/test"));

        Assertions.assertEquals(Path.of("/tmp/test"), launcher.getWorkingDir());
    }
}
