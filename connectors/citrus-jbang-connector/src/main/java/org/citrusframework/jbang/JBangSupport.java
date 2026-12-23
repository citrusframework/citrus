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

package org.citrusframework.jbang;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.util.FileUtils;
import org.citrusframework.util.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Support class prepares JBang executable and runs commands via spawned process using the JBang binary.
 */
public class JBangSupport implements ProcessLauncher {

    /** Logger */
    private static final Logger LOG = LoggerFactory.getLogger(JBangSupport.class);

    public static final int OK_EXIT_CODE = 0;

    private static Path installDir;

    private static final AtomicBoolean initialized = new AtomicBoolean(false);

    private static final Set<String> trustUrls = new HashSet<>();

    private final Map<String, String> systemProperties = new HashMap<>();

    private final List<String> classpathEntries = new ArrayList<>();

    private final Map<String, String> envVars = new HashMap<>();

    private ProcessOutputListener outputListener;

    private String app;

    private Path workingDir;

    /**
     * Prevent direct instantiation.
     */
    private JBangSupport() {
    }

    public static JBangSupport jbang() {
        JBangSupport jbang = new JBangSupport();

        if (!initialized.getAndSet(true)) {
            try {
                detectJBang(jbang);
                Arrays.stream(JBangSettings.getTrustUrls())
                        .forEach(jbang::trust);
            } catch (RuntimeException e) {
                // report the same problem again on next usage instead of running with a broken JBang setup
                initialized.set(false);
                throw e;
            }
        }

        return jbang;
    }

    /**
     * Get the JBang version.
     */
    public String version() {
        ProcessAndOutput p = execute(jBang("version"), null, null, null);
        return p.getOutput();
    }

    /**
     * Adds JBang trust for given URL. Synchronized on the shared set of trusted URLs so that
     * concurrent callers wait until the trust has been recorded before running any JBang script.
     */
    public JBangSupport trust(String url) {
        synchronized (trustUrls) {
            if (!trustUrls.contains(url)) {
                ProcessAndOutput result = execute(jBang("trust", "add", url), null, null, null);
                int exitValue = result.getProcess().exitValue();
                if (exitValue != OK_EXIT_CODE && exitValue != 1) {
                    throw new CitrusRuntimeException("Error while trusting JBang URLs. Exit code: " + exitValue);
                }
                trustUrls.add(url);
            }
        }
        return this;
    }

    /**
     * Adds system property to command line.
     */
    public JBangSupport withSystemProperty(String name, String value) {
        this.systemProperties.put(name, value);
        return this;
    }

    /**
     * Adds system properties to command line.
     */
    public JBangSupport withSystemProperties(Map<String, String> systemProperties) {
        this.systemProperties.putAll(systemProperties);
        return this;
    }

    /**
     * Adds environment variables to command line.
     */
    public JBangSupport withEnv(String name, String value) {
        this.envVars.put(name, value);
        return this;
    }

    /**
     * Adds environment variables to command line.
     */
    public JBangSupport withEnvs(Map<String, String> envVars) {
        this.envVars.putAll(envVars);
        return this;
    }

    /**
     * Adds classpath entries to the command line.
     */
    public JBangSupport withClasspathEntries(List<String> entries) {
        this.classpathEntries.addAll(entries);
        return this;
    }

    /**
     * Adds classpath entry to the command line.
     */
    public JBangSupport addToClasspath(String path) {
        this.classpathEntries.add(path);
        return this;
    }

    /**
     * Sets the output listener.
     */
    public JBangSupport withOutputListener(ProcessOutputListener outputListener) {
        this.outputListener = outputListener;
        return this;
    }

    /**
     * Sets the JBang application name to call.
     */
    public JBangSupport app(String name) {
        this.app = name;
        return this;
    }

    /**
     * Sets the working directory of the JBang process.
     */
    public JBangSupport workingDir(Path workingDir) {
        this.workingDir = workingDir;
        return this;
    }

    /**
     * Runs JBang command.
     */
    public ProcessAndOutput run(String command, String... args) {
        return run(command, Arrays.asList(args));
    }

    /**
     * Runs JBang command and waits for the command to complete.
     * Command can be a script file or an app command.
     */
    public ProcessAndOutput run(String command, List<String> args) {
        return execute(jBang(systemProperties, classpathEntries,
                constructAllArgs(command, args)), workingDir, envVars, outputListener);
    }

    /**
     * Runs JBang command - does not wait for the command to complete.
     * Command can be a script file or an app command.
     */
    public ProcessAndOutput runAsync(String command, String... args) {
        return runAsync(command, Arrays.asList(args));
    }

    /**
     * Runs JBang command - does not wait for the command to complete.
     * Command can be a script file or an app command.
     */
    public ProcessAndOutput runAsync(String command, List<String> args) {
        return executeAsync(jBang(systemProperties, classpathEntries,
                constructAllArgs(command, args)), workingDir, envVars, outputListener);
    }

    /**
     * Runs JBang command - does not wait for the command to complete.
     * Command can be a script file or an app command.
     * Redirect the process output to given file.
     */
    public ProcessAndOutput runAsync(String command, File output, String... args) {
        return runAsync(command, output, Arrays.asList(args));
    }

    /**
     * Runs JBang command - does not wait for the command to complete.
     * Command can be a script file or an app command.
     * Redirect the process output to given file.
     */
    public ProcessAndOutput runAsync(String command, File output, List<String> args) {
        return executeAsync(jBang(systemProperties, classpathEntries,
                constructAllArgs(command, args)), workingDir, output, envVars, outputListener);
    }

    private List<String> constructAllArgs(String command, List<String> args) {
        List<String> allArgs = new ArrayList<>();

        allArgs.addAll(JBangSettings.getArgs());

        if (app != null) {
            List<String> repos = JBangSettings.getRepos();
            if (!repos.isEmpty()) {
                allArgs.add("--repos=" + String.join(",", repos));
            }

            allArgs.add(app);
        }

        allArgs.add(command);
        allArgs.addAll(args);

        return allArgs;
    }

    private static void detectJBang(JBangSupport jbang) {
        ProcessAndOutput result = jbang.getVersion();
        if (result.getProcess().exitValue() == OK_EXIT_CODE) {
            LOG.debug("Found JBang v{}", result.getOutput());
        } else if (JBangSettings.isAutoDownload()){
            LOG.warn("JBang installation not found. Downloading ...");
            download();
            result = jbang.getVersion();
            if (result.getProcess().exitValue() == OK_EXIT_CODE) {
                LOG.debug("Using JBang v{}", result.getOutput());
            } else {
                throw new CitrusRuntimeException("Failed to run JBang after download. Exit code: %d, output: %s"
                        .formatted(result.getProcess().exitValue(), result.getOutput()));
            }
        } else {
            throw new CitrusRuntimeException("Missing JBang installation on host - make sure to install JBang");
        }
    }

    private static void download() {
        String homePath = "jbang";

        Path installPath = Paths.get(System.getProperty("user.home")).toAbsolutePath().resolve(".jbang").toAbsolutePath();

        if (isInstalled(installPath.resolve(homePath))) {
            LOG.info("Using local JBang in {}", installPath);
            installDir = installPath.resolve(homePath);
            return;
        }

        LOG.info("Downloading JBang from {} and installing in {}", JBangSettings.getJBangDownloadUrl(), installPath);

        try {
            Files.createDirectories(installPath);

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(new URI(JBangSettings.getJBangDownloadUrl()))
                    .GET()
                    .build();

            HttpClient client = HttpClient.newBuilder()
                    .followRedirects(HttpClient.Redirect.ALWAYS)
                    .build();
            HttpResponse<Path> response = client.send(request, HttpResponse.BodyHandlers.ofFileDownload(installPath,
                    StandardOpenOption.WRITE,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING));

            if (response.statusCode() != 200) {
                throw new CitrusRuntimeException(String.format("Failed to download JBang - response code %d", response.statusCode()));
            }

            unzip(response.body(), installPath);
        } catch (URISyntaxException | IOException | InterruptedException e) {
            throw new CitrusRuntimeException("Failed to download JBang", e);
        }

        installDir = installPath.resolve(homePath);
    }

    /**
     * Checks that the given JBang home directory provides the JBang executable.
     */
    static boolean isInstalled(Path jBangHome) {
        return isInstalled(jBangHome, IS_OS_WINDOWS, IS_OS_CYGWIN);
    }

    static boolean isInstalled(Path jBangHome, boolean windows, boolean cygwin) {
        return Files.isRegularFile(getInstalledExecutable(jBangHome, windows, cygwin));
    }

    private static Path getInstalledExecutable(Path jBangHome) {
        return getInstalledExecutable(jBangHome, IS_OS_WINDOWS, IS_OS_CYGWIN);
    }

    static Path getInstalledExecutable(Path jBangHome, boolean windows, boolean cygwin) {
        Path bin = jBangHome.resolve("bin");
        if (windows && !cygwin) {
            Path powerShellScript = bin.resolve("jbang.ps1");
            if (Files.isRegularFile(powerShellScript)) {
                return powerShellScript;
            }
            Path commandScript = bin.resolve("jbang.cmd");
            if (Files.isRegularFile(commandScript)) {
                return commandScript;
            }
            return powerShellScript;
        }
        return bin.resolve("jbang");
    }

    private ProcessAndOutput getVersion() {
        return execute(jBang("version"), null, null, null);
    }

    /**
     * @return JBang command with given arguments.
     */
    private static List<String> jBang(String... args) {
        return jBang(List.of(args));
    }

    /**
     * @return JBang command with given arguments.
     */
    private static List<String> jBang(List<String> args) {
        return jBang(Collections.emptyMap(), Collections.emptyList(), args);
    }

    /**
     * @return JBang command with given arguments.
     */
    private static List<String> jBang(Map<String, String> systemProperties, List<String> classpathEntries, List<String> args) {
        return getJBangCommand(getJBangExecutable(), systemProperties, classpathEntries, args, IS_OS_WINDOWS, IS_OS_CYGWIN);
    }

    static List<String> getJBangCommand(String jBangExecutable, Map<String, String> systemProperties,
            List<String> classpathEntries, List<String> args, boolean windows, boolean cygwin) {
        boolean quoted = isFullyQuoted(jBangExecutable);
        String path = quoted ? jBangExecutable.substring(1, jBangExecutable.length() - 1) : jBangExecutable;

        if (windows && !cygwin && path.toLowerCase(Locale.ENGLISH).endsWith(".ps1")) {
            List<String> arguments = new ArrayList<>();
            systemProperties.forEach((key, value) -> arguments.add("-D%s=%s".formatted(key, value)));
            classpathEntries.forEach(entry -> arguments.add("--cp=%s".formatted(entry)));
            arguments.addAll(args);

            StringBuilder wrapper = new StringBuilder("$global:ProgressPreference = 'SilentlyContinue'; try { & ");
            wrapper.append(quotePowerShellArgument(path));
            for (String argument : arguments) {
                wrapper.append(' ').append(quotePowerShellArgument(argument));
            }
            wrapper.append(" } catch { [Console]::Error.WriteLine($_); $global:LASTEXITCODE = 1 } finally { if ($null -ne $LASTEXITCODE) { exit $LASTEXITCODE } else { exit 1 } }");

            String encodedCommand = Base64.getEncoder().encodeToString(
                    wrapper.toString().getBytes(StandardCharsets.UTF_16LE));

            List<String> command = new ArrayList<>();
            command.add("powershell.exe");
            command.add("-NoLogo");
            command.add("-NoProfile");
            command.add("-NonInteractive");
            command.add("-ExecutionPolicy");
            command.add("Bypass");
            command.add("-EncodedCommand");
            command.add(encodedCommand);
            return command;
        }

        String jBangArgs = getSystemPropertyArgs(systemProperties) + getClasspathEntries(classpathEntries)
                + args.stream().map(JBangSupport::quoteArg).collect(Collectors.joining(" "));
        return getCommand(jBangExecutable, jBangArgs, windows, cygwin);
    }

    private static String escapePowerShellNativeArgument(String argument) {
        if (argument.isEmpty()) {
            return "\"\"";
        }

        StringBuilder escaped = new StringBuilder(argument.length());
        int backslashes = 0;
        for (int i = 0; i < argument.length(); i++) {
            char character = argument.charAt(i);
            if (character == '\\') {
                backslashes++;
            } else if (character == '"') {
                for (int j = 0; j < backslashes; j++) {
                    escaped.append("\\\\");
                }
                escaped.append("\\\"");
                backslashes = 0;
            } else {
                while (backslashes > 0) {
                    escaped.append('\\');
                    backslashes--;
                }
                escaped.append(character);
            }
        }
        while (backslashes > 0) {
            escaped.append('\\');
            backslashes--;
        }
        return escaped.toString();
    }

    private static String escapePowerShellSingleQuotes(String argument) {
        StringBuilder escaped = new StringBuilder(argument.length());
        for (int i = 0; i < argument.length(); i++) {
            char character = argument.charAt(i);
            if (character == '\'' || character == 0x2018 || character == 0x2019
                    || character == 0x201A || character == 0x201B) {
                escaped.append(character).append(character);
            } else {
                escaped.append(character);
            }
        }
        return escaped.toString();
    }

    private static String quotePowerShellArgument(String argument) {
        return "'" + escapePowerShellSingleQuotes(escapePowerShellNativeArgument(argument)) + "'";
    }

    /**
     * Gets the shell command that runs the given JBang executable. Quotes the executable when its path contains
     * whitespace, so the shell does not split the path. The arguments must be quoted already.
     */
    static List<String> getCommand(String jBangExecutable, String jBangArgs, boolean windows, boolean cygwin) {
        boolean quoted = isFullyQuoted(jBangExecutable);
        String path = quoted ? jBangExecutable.substring(1, jBangExecutable.length() - 1) : jBangExecutable;

        List<String> command = new ArrayList<>(getShellCommand(path, windows, cygwin));
        if (!quoted && path.chars().noneMatch(Character::isWhitespace)) {
            command.add(jBangExecutable + " " + jBangArgs);
        } else if (command.contains("cmd.exe")) {
            // cmd.exe removes the first and the last quote of a command that starts with a quote, so add an extra pair
            command.add("\"\"" + path + "\" " + jBangArgs + "\"");
        } else if (!windows && (quoted || path.contains("\\ "))) {
            // keep the quotes of the user, as the shell expands variables in double quotes
            command.add(jBangExecutable + " " + jBangArgs);
        } else {
            // use single quotes, so the shell takes the path literally
            command.add("'" + path.replace("'", "'\\''") + "' " + jBangArgs);
        }

        if (windows && !command.contains("cmd.exe")) {
            command.add(escapeForWindowsProcess(command.remove(command.size() - 1)));
        }

        return command;
    }

    /**
     * Escapes a shell command, so a shell on Windows (Git for Windows, MSYS2, Cygwin) receives it unchanged.
     * By default, Java does not escape double quotes inside a process argument on Windows. The shell then removes them
     * and splits the command at the spaces. These shells also read two backslashes inside an argument as one.
     */
    private static String escapeForWindowsProcess(String shellCommand) {
        if ("false".equalsIgnoreCase(System.getProperty("jdk.lang.Process.allowAmbiguousCommands"))) {
            // Java escapes double quotes in this mode
            return shellCommand;
        }

        // Java always doubles the backslashes at the end of the argument
        return shellCommand.replaceAll("\\\\(?!\\\\*\\z)", "\\\\\\\\").replace("\"", "\\\"");
    }

    /**
     * Gets the shell that is able to run the given JBang executable.
     */
    static List<String> getShellCommand(String jBangExecutable, boolean windows, boolean cygwin) {
        if (jBangExecutable.endsWith(".cmd")) {
            return List.of("cmd.exe", "/c");
        }

        if (windows && !cygwin) {
            // let cmd.exe resolve a plain command name, so it finds both jbang.exe and jbang.cmd on the PATH
            boolean plainName = !jBangExecutable.contains("/") && !jBangExecutable.contains("\\");
            if (plainName || jBangExecutable.toLowerCase(Locale.ENGLISH).matches(".*\\.(exe|cmd|bat)")) {
                return List.of("cmd.exe", "/c");
            }
        }

        if (jBangExecutable.contains("/cygdrive") || cygwin) {
            return List.of("/bin/bash", "-c");
        }

        return List.of("sh", "-c");
    }

    /**
     * Quotes a single command argument for the shell invocation, so that arguments containing whitespace
     * reach the JBang application as one single argument instead of being split by the shell. Arguments
     * that are already fully quoted are left unchanged. Characters that stay special inside double quotes
     * in a POSIX shell are escaped.
     */
    private static String quoteArg(String arg) {
        if (arg == null) {
            return "";
        }

        if (arg.isEmpty()) {
            return "\"\"";
        }

        if (isFullyQuoted(arg)) {
            return arg;
        }

        boolean needsQuoting = arg.chars().anyMatch(Character::isWhitespace);
        if (!needsQuoting) {
            return arg;
        }

        StringBuilder escaped = new StringBuilder();
        for (int i = 0; i < arg.length(); i++) {
            char c = arg.charAt(i);
            if (c == '\\' || c == '"' || c == '$' || c == '`') {
                escaped.append('\\');
            }
            escaped.append(c);
        }

        return "\"" + escaped.toString() + "\"";
    }

    private static boolean isFullyQuoted(String value) {
        return value.length() >= 2
                && ((value.startsWith("\"") && value.endsWith("\"")) || (value.startsWith("'") && value.endsWith("'")));
    }

    /**
     * Construct command line arguments from given map of system properties.
     */
    private static String getSystemPropertyArgs(Map<String, String> systemProperties) {
        if (systemProperties.isEmpty()) {
            return "";
        }

        return systemProperties.entrySet()
                .stream()
                .map(entry -> "-D%s=\"%s\"".formatted(entry.getKey(), entry.getValue()))
                .collect(Collectors.joining(" ")) + " ";
    }

    /**
     * Construct command line arguments from given list of classpath entries.
     */
    private static String getClasspathEntries(List<String> classpathEntries) {
        if (classpathEntries.isEmpty()) {
            return "";
        }

        return classpathEntries
                .stream()
                .map("--cp=%s"::formatted)
                .collect(Collectors.joining(" ")) + " ";
    }

    public ProcessAndOutput execute(List<String> command, Path workingDir,
                                            Map<String, String> envVars, ProcessOutputListener outputListener) {
        ProcessAndOutput pao = ProcessLauncher.super.execute(command, workingDir, envVars, outputListener);

        if (JBangSettings.isDumpProcessOutput()) {
            Path workDir = JBangSettings.getWorkDir();
            FileUtils.writeToFile(pao.getOutput(), workDir.resolve(String.format("%s-output.txt", pao.getProcess().pid())).toFile());
        }

        return pao;
    }

    /**
     * Gets the JBang executable name.
     */
    private static String getJBangExecutable() {
        String jBangExecutable = JBangSettings.getJBangExecutable();
        if (StringUtils.hasText(jBangExecutable)) {
            return jBangExecutable;
        }

        if (installDir != null) {
            return getInstalledExecutable(installDir).toString();
        }

        return "jbang";
    }

    /**
     * Extract JBang download.zip to install directory.
     */
    static void unzip(Path downloadZip, Path installPath) throws IOException {
        ZipInputStream zis = new ZipInputStream(new FileInputStream(downloadZip.toFile()));
        ZipEntry zipEntry = zis.getNextEntry();
        while (zipEntry != null) {
            Path filePath = newFile(installPath, zipEntry);
            File newFile = filePath.toFile();
            if (zipEntry.isDirectory()) {
                if (!newFile.isDirectory() && !newFile.mkdirs()) {
                    throw new IOException("Failed to create directory " + newFile);
                }
            } else {
                // fix for Windows-created archives
                File parent = newFile.getParentFile();
                if (!parent.isDirectory() && !parent.mkdirs()) {
                    throw new IOException("Failed to create directory " + parent);
                }

                // write file content
                Files.copy(zis, filePath, StandardCopyOption.REPLACE_EXISTING);

                // Windows file systems do not support Posix permissions
                if ("jbang".equals(filePath.getFileName().toString())
                        && Files.getFileAttributeView(filePath, PosixFileAttributeView.class) != null) {
                    Files.setPosixFilePermissions(filePath, PosixFilePermissions.fromString("rwxr--r--"));
                }
            }
            zipEntry = zis.getNextEntry();
        }

        zis.closeEntry();
        zis.close();
    }

    /**
     * Guards against writing files to the file system outside the target folder also known as Zip slip vulnerability.
     */
    private static Path newFile(Path destinationDir, ZipEntry zipEntry) throws IOException {
        Path destFile = destinationDir.resolve(zipEntry.getName());

        String destDirPath = destinationDir.toFile().getCanonicalPath();
        String destFilePath = destFile.toFile().getCanonicalPath();

        if (!destFilePath.startsWith(destDirPath + File.separator)) {
            throw new IOException("Entry is outside of the target dir: " + zipEntry.getName());
        }

        return destFile;
    }

    public Path getWorkingDir() {
        return workingDir;
    }
}
