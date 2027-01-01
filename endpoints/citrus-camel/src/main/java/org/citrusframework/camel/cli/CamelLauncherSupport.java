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

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.citrusframework.jbang.ProcessAndOutput;
import org.citrusframework.jbang.ProcessLauncher;

/**
 * ProcessLauncher implementation that executes Camel CLI commands using the Camel Launcher jar.
 * Commands are constructed as: {@code <java> [-Dsysprop=val]... -jar <path-to-jar> <command> <args>},
 * where {@code <java>} defaults to the java executable of the running JVM ({@code java.home}),
 * falling back to {@code java} from the PATH.
 */
public class CamelLauncherSupport implements ProcessLauncher {

    private final String jarPath;
    private final String javaCommand;

    private final Map<String, String> systemProperties = new HashMap<>();
    private final Map<String, String> envVars = new HashMap<>();

    private Path workingDir;

    public CamelLauncherSupport(String jarPath) {
        this(jarPath, null);
    }

    /**
     * Creates a launcher using the given java executable. A null or blank value falls back to
     * the java executable of the running JVM ({@code java.home}), or {@code java} from the PATH
     * when {@code java.home} does not provide one.
     */
    public CamelLauncherSupport(String jarPath, String javaCommand) {
        this.jarPath = jarPath;
        this.javaCommand = normalizeJavaCommand((javaCommand != null && !javaCommand.isBlank())
                ? javaCommand.trim()
                : resolveJavaCommand(System.getProperty("java.home")));
    }

    /**
     * Makes a java command that contains a directory part absolute, so it stays valid when the
     * process is started in a different working directory. Bare command names without a directory
     * part (for example {@code java}) are left unchanged so they still resolve from the PATH.
     */
    private static String normalizeJavaCommand(String javaCommand) {
        Path javaPath = Paths.get(javaCommand.trim());
        return javaPath.getParent() != null ? javaPath.toAbsolutePath().toString() : javaPath.toString();
    }

    /**
     * Resolves the java executable for the given {@code java.home}: {@code <java.home>/bin/java}
     * ({@code java.exe} on Windows) when it exists as a regular file, otherwise {@code java}
     * from the PATH.
     */
    static String resolveJavaCommand(String javaHome) {
        if (javaHome == null || javaHome.isBlank()) {
            return "java";
        }

        Path candidate = Paths.get(javaHome.trim(), "bin", IS_OS_WINDOWS ? "java.exe" : "java");
        return Files.isRegularFile(candidate) ? candidate.toString() : "java";
    }

    public String getJavaCommand() {
        return javaCommand;
    }

    @Override
    public ProcessAndOutput run(String command, String... args) {
        return run(command, Arrays.asList(args));
    }

    @Override
    public ProcessAndOutput run(String command, List<String> args) {
        return execute(buildCommand(command, args), workingDir, envVars, null);
    }

    @Override
    public ProcessAndOutput runAsync(String command, String... args) {
        return runAsync(command, Arrays.asList(args));
    }

    @Override
    public ProcessAndOutput runAsync(String command, List<String> args) {
        return executeAsync(buildCommand(command, args), workingDir, envVars, null);
    }

    @Override
    public ProcessAndOutput runAsync(String command, File output, String... args) {
        return runAsync(command, output, Arrays.asList(args));
    }

    @Override
    public ProcessAndOutput runAsync(String command, File output, List<String> args) {
        return executeAsync(buildCommand(command, args), workingDir, output, envVars, null);
    }

    @Override
    public CamelLauncherSupport withSystemProperty(String name, String value) {
        this.systemProperties.put(name, value);
        return this;
    }

    @Override
    public CamelLauncherSupport withSystemProperties(Map<String, String> systemProperties) {
        this.systemProperties.putAll(systemProperties);
        return this;
    }

    @Override
    public CamelLauncherSupport withEnv(String name, String value) {
        this.envVars.put(name, value);
        return this;
    }

    @Override
    public CamelLauncherSupport withEnvs(Map<String, String> envVars) {
        this.envVars.putAll(envVars);
        return this;
    }

    @Override
    public CamelLauncherSupport workingDir(Path workingDir) {
        this.workingDir = workingDir;
        return this;
    }

    @Override
    public Path getWorkingDir() {
        return workingDir;
    }

    List<String> buildCommand(String command, List<String> args) {
        List<String> processCommand = new ArrayList<>();
        processCommand.add(javaCommand);

        for (var entry : systemProperties.entrySet()) {
            processCommand.add("-D%s=%s".formatted(entry.getKey(), entry.getValue()));
        }

        processCommand.add("-jar");
        processCommand.add(jarPath);
        processCommand.add(command);

        processCommand.addAll(args);

        return processCommand;
    }
}
