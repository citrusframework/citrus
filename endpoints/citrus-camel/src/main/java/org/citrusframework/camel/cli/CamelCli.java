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

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.stream.Stream;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.json.JsonMapper;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.jbang.JBangSupport;
import org.citrusframework.jbang.ProcessAndOutput;
import org.citrusframework.jbang.ProcessLauncher;
import org.citrusframework.message.MessagePayloadUtils;
import org.citrusframework.util.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import static org.citrusframework.jbang.JBangSupport.OK_EXIT_CODE;

/**
 * Camel CLI app.
 */
public class CamelCli {

    /** Logger */
    private static final Logger logger = LoggerFactory.getLogger(CamelCli.class);

    // Camel CLI exit code for "not found" (integration already exited)
    private static final int NOT_FOUND_EXIT_CODE = 3;
    // Camel CLI exit code for "timeout" (integration did not stop in time)
    private static final int TIMEOUT_EXIT_CODE = 124;

    // JBang builds the Camel CLI jar on first use, concurrent builds corrupt that jar
    private static final Object VERSION_LOCK = new Object();

    private final ProcessLauncher app;

    private boolean dumpIntegrationOutput = CamelCliSettings.isDumpIntegrationOutput();

    private String version;

    public CamelCli() {
        this.app = CamelCliSettings.createLauncher();

        if (!"latest".equals(CamelCliSettings.getCamelVersion())) {
            app.withSystemProperty("camel.cli.version", CamelCliSettings.getCamelVersion());
            app.withSystemProperty("camel.jbang.version", CamelCliSettings.getCamelVersion());
        }

        if (!CamelCliSettings.getKameletsVersion().isBlank()) {
            app.withSystemProperty("camel-kamelets.version", CamelCliSettings.getKameletsVersion());
        }

        if (app instanceof JBangSupport jbangSupport) {
            for (String url : CamelCliSettings.getTrustUrl()) {
                jbangSupport.trust(url);
            }
        }

        String version = version();
        if (logger.isDebugEnabled()) {
            logger.debug("Camel CLI version: {}", version);
        }
    }

    /**
     * Constructor using the given process launcher as it is. Visible for testing.
     */
    CamelCli(ProcessLauncher app) {
        this.app = app;
    }

    /**
     * Static entrance method to retrieve instance of Camel CLI.
     */
    public static CamelCli camel() {
        return new CamelCli();
    }

    /**
     * Sets the current working directory.
     */
    public CamelCli workingDir(Path workingDir) {
        app.workingDir(workingDir);
        return this;
    }

    /**
     * Adds system property to command line.
     */
    public CamelCli withSystemProperty(String name, String value) {
        app.withSystemProperty(name, value);
        return this;
    }

    /**
     * Adds system properties to command line.
     */
    public CamelCli withSystemProperties(Map<String, String> systemProperties) {
        app.withSystemProperties(systemProperties);
        return this;
    }

    /**
     * Adds environment variables to command line.
     */
    public CamelCli withEnv(String name, String value) {
        app.withEnv(name, value);
        return this;
    }

    /**
     * Adds environment variables to command line.
     */
    public CamelCli withEnvs(Map<String, String> envVars) {
        app.withEnvs(envVars);
        return this;
    }

    /**
     * Run given integration with CLI Camel app.
     */
    public ProcessAndOutput run(String name, String file, List<String> resources, boolean skipPlugins, String... args) {
        List<String> runArgs = new ArrayList<>();
        runArgs.add("--name");
        runArgs.add(name);

        if (skipPlugins) {
            runArgs.add("--skip-plugins");
        }

        if (CamelCliSettings.getKameletsLocalDir() != null) {
            runArgs.add("--local-kamelet-dir");
            runArgs.add(CamelCliSettings.getKameletsLocalDir().toString());
        }

        runArgs.addAll(Arrays.asList(args));

        runArgs.add(file);
        runArgs.addAll(resources);

        if (dumpIntegrationOutput) {
            Path workDir = CamelCliSettings.getWorkDir();
            File outputFile = workDir.resolve(String.format("i-%s-output.txt", name)).toFile();

            if (Stream.of(args).noneMatch(it -> it.contains("--logging-color"))) {
                // disable logging colors when writing logs to file
                runArgs.add("--logging-color=false");
            }

            return app.runAsync("run", outputFile, runArgs);
        } else {
            return app.runAsync("run", runArgs);
        }
    }

    /**
     * Execute custom integration with CLI Camel app.
     */
    public ProcessAndOutput custom(String cmd, String workDir, List<String> integrations, List<String> resourcePaths, String... args) {
        List<String> runArgs = new ArrayList<>(integrations);

        if (CamelCliSettings.getKameletsLocalDir() != null) {
            runArgs.add("--local-kamelet-dir");
            runArgs.add(CamelCliSettings.getKameletsLocalDir().toString());
        }

        runArgs.addAll(resourcePaths);

        runArgs.addAll(Arrays.asList(args));

        if (dumpIntegrationOutput) {
            Path workDirP = Path.of(workDir);
            File outputFile = workDirP.resolve(String.format("i-%s-output.txt", integrations.get(0))).toFile();

            if (Stream.of(args).noneMatch(it -> it.contains("--logging-color"))) {
                // disable logging colors when writing logs to file
                runArgs.add("--logging-color=false");
            }

            return app.runAsync(cmd, outputFile, runArgs);
        } else {
            return app.runAsync(cmd, runArgs);
        }
    }

    /**
     * Stops all Camel integrations run via Came CLI.
     */
    public void stop() {
        ProcessAndOutput p = app.run("stop");
        checkStopExitCode(p.getProcess().exitValue(), null);
    }

    /**
     * Stops given Camel integration identified by its process id.
     */
    public void stop(Long pid) {
        ProcessAndOutput p = app.run("stop", String.valueOf(pid));
        checkStopExitCode(p.getProcess().exitValue(), pid);
    }

    private void checkStopExitCode(int exitValue, Long pid) {
        if (exitValue == OK_EXIT_CODE) {
            return;
        }

        if (exitValue == NOT_FOUND_EXIT_CODE) {
            if (pid != null) {
                logger.info("Camel integration (pid {}) had already exited", pid);
            }
            return;
        }

        if (exitValue == TIMEOUT_EXIT_CODE) {
            throw new CitrusRuntimeException(
                    "Camel integration%s did not stop within the timeout".formatted(pid != null ? " (pid %d)".formatted(pid) : ""));
        }

        throw new CitrusRuntimeException(String.format("Failed to stop Camel integration - exit code %d", exitValue));
    }

    /**
     * Get information on running integrations.
     */
    public String ps() {
        ProcessAndOutput p = app.run("ps");
        return p.getOutput();
    }

    /**
     * Get information on running integrations.
     */
    public String ps(String ... args) {
        ProcessAndOutput p = app.run("ps", args);
        return p.getOutput();
    }

    /**
     * Get Camel CLI version.
     */
    public String version() {
        if (!StringUtils.hasText(version)) {
            synchronized (VERSION_LOCK) {
                if (!StringUtils.hasText(version)) {
                    ProcessAndOutput p = app.run("--version");
                    String output = p.getOutput();
                    int exitValue = p.getProcess().exitValue();
                    if (exitValue != OK_EXIT_CODE) {
                        // do not cache the error output as version, the next call may succeed
                        logger.warn("Failed to get Camel CLI version - exit code {}:{}", exitValue, System.lineSeparator() + output);
                        return output;
                    }

                    version = output;
                }
            }
        }

        return version;
    }

    /**
     * Get details for integration previously run via CLI Camel app. Integration is identified by its process id.
     */
    public Map<String, String> get(Long pid) {
        // Check for process PID (1st column)
        return get(values -> Objects.equals(values.get("pid"), String.valueOf(pid)));
    }

    /**
     * Get details for integration previously run via CLI Camel app. Integration is identified by its process name.
     */
    public Map<String, String> get(String name) {
        // Check for process name (2nd column)
        return get(values -> Objects.equals(values.get("name"), name))  ;
    }

    /**
     * Get details for integration previously run via CLI Camel app. Integration is identified by given filter predicate on the process details.
     */
    private Map<String, String> get(Predicate<Map<String, String>> filter) {
        return getAll().stream()
                .filter(filter)
                .findAny()
                .orElse(Collections.emptyMap());
    }

    /**
     * Cleans {@code camel ps} output for parsing. Removes lines starting with unprintable characters
     * (happens on Fedora) and the "No running Camel integrations" diagnostic, which the CLI prints
     * when no integration is running yet. That diagnostic ends up in the captured process output
     * (stderr is merged into it), but it simply means that there are no integrations to list.
     */
    private String cleanPsOutput(String output) {
        // line breaks and tabs are excluded from the character class so that a blank line does not swallow the following line
        return output.replaceAll("(?m)^[\\p{C}&&[^\\r\\n\\t]].*\\R?", "")
                .replaceAll("(?m)^[ \t]*No running Camel.*\\R?", "")
                .trim();
    }

    /**
     * Get list of integrations previously run via CLI Camel app.
     */
    public List<Map<String, String>> getAll() {
        try {
            String output = cleanPsOutput(ps("--json"));

            if (!output.startsWith("[{") && output.contains("[{")) {
                // obviously some unexpected log output before the Json object - remove it
                output = output.substring(output.indexOf("[{"));
            }

            if (output.isBlank()) {
                // no Json output - fallback to extracting integration details from plaintext ascii table output
                return parseAll();
            }

            boolean emptyJsonArray = output.lines().map(String::trim)
                    .reduce((first, second) -> second)
                    .orElse("")
                    .equals("[]");
            if (emptyJsonArray) {
                // no integrations (yet) - e.g. while an integration is still starting up
                logger.debug("No Camel integrations running");
                return new ArrayList<>();
            }

            if (!MessagePayloadUtils.isJson(output)) {
                // no proper Json output
                // fallback to extracting integration details from plaintext ascii table output (used by older Camel versions)
                return parseAll();
            }

            return new JsonMapper().readValue(output, new TypeReference<>() {});
        } catch (JsonProcessingException e) {
            logger.warn("Failed to list integrations from Camel CLI");

            if (logger.isDebugEnabled()) {
                logger.debug("Failed to parse Camel CLI command Json output - caused by {}: {}", e.getClass(), e.getMessage());
            }

            // fallback to listing integration details from plaintext ascii table output
            return parseAll();
        }
    }

    /**
     * Get list of integrations previously run via CLI Camel app.
     * Parses the integration details from the default plaintext table output returned from the Camel ps command.
     */
    private List<Map<String, String>> parseAll() {
        List<Map<String, String>> integrations = new ArrayList<>();

        String output = cleanPsOutput(ps());
        if (output.isBlank()) {
            // no integrations (yet) - e.g. while an integration is still starting up
            logger.debug("No Camel integrations running");
            return integrations;
        }

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(new ByteArrayInputStream(output.getBytes(StandardCharsets.UTF_8))))) {
            final List<String> names = new ArrayList<>();
            String line;

            // Parse Ascii table headers 1st
            while ((line = reader.readLine()) != null) {
                if (line.trim().startsWith("PID")) {
                    names.addAll(Arrays.asList(line.trim().split("\\s+")));
                    break;
                }
            }

            if (names.isEmpty()) {
               logger.warn("Failed to list integrations from Camel CLI - no proper Ascii table command output");
               return integrations;
            }

            // Parse table rows and values
            while ((line = reader.readLine()) != null) {
                if (line.isBlank()) {
                    continue;
                }

                Map<String, String> properties = new HashMap<>();
                List<String> values = new ArrayList<>(Arrays.asList(line.trim().split("\\s+")));
                for (int i=0; i < names.size(); i++) {
                    if (i < values.size()) {
                        properties.put(names.get(i).toLowerCase(Locale.US), values.get(i));
                    } else {
                        properties.put(names.get(i).toLowerCase(Locale.US), "");
                    }
                }

                integrations.add(properties);
            }

            return integrations;
        } catch (IOException e) {
            throw new CitrusRuntimeException("Failed to list integrations from Camel CLI", e);
        }
    }

    public CamelCli dumpIntegrationOutput(boolean enabled) {
        this.dumpIntegrationOutput = enabled;
        return this;
    }

    public List<String> getPlugins() {
        ProcessAndOutput p = app.run("plugin","get");
        String output = p.getOutput();
        List<String> installedPlugins = new ArrayList<>();
        if (output.isBlank()) {
            return installedPlugins;
        }

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(new ByteArrayInputStream(output.getBytes(StandardCharsets.UTF_8))))) {
            reader.readLine();
            String line;
            while ((line = reader.readLine()) != null) {
                List<String> values = new ArrayList<>(Arrays.asList(line.trim().split("\\s+")));
                installedPlugins.add(values.get(0));
            }
            return installedPlugins;
        } catch (IOException e) {
            throw new CitrusRuntimeException("Failed to list plugins from CLI", e);
        }
    }

    public void addPlugin(String pluginName, String ... args) {
        List<String> fullArgs = new ArrayList<>();
        fullArgs.add("add");
        fullArgs.add(pluginName);
        fullArgs.addAll(Arrays.asList(args));

        ProcessAndOutput pao = app.run("plugin", fullArgs);
        int exitValue = pao.getProcess().exitValue();
        if (exitValue != OK_EXIT_CODE && exitValue != 1) {
            throw new CitrusRuntimeException("Error while adding Camel CLI plugin. Exit code: " + exitValue);
        }
    }

    public void deletePlugin(String pluginName) {
        List<String> fullArgs = new ArrayList<>();
        fullArgs.add("delete");
        fullArgs.add(pluginName);

        ProcessAndOutput pao = app.run("plugin", fullArgs);
        int exitValue = pao.getProcess().exitValue();
        if (exitValue != OK_EXIT_CODE && exitValue != 1) {
            throw new CitrusRuntimeException("Error while deleting Camel CLI plugin. Exit code: " + exitValue);
        }
    }

    public ProcessAndOutput send(String ... args) {
        List<String> fullArgs = new ArrayList<>();
        fullArgs.add("send");
        fullArgs.addAll(Arrays.asList(args));

        ProcessAndOutput pao = app.run("cmd", fullArgs);
        int exitValue = pao.getProcess().exitValue();
        if (exitValue != OK_EXIT_CODE && exitValue != 1) {
            logger.warn("Failed to send message via Camel CLI command:%n\t camel cmd %s".formatted(String.join(" ", fullArgs)));
            throw new CitrusRuntimeException("Error while sending message via Camel CLI: '%s' Exit code: %d"
                    .formatted(pao.getOutput(), exitValue));
        }

        String output = pao.getOutput();
        if (output.contains("Send timeout")) {
            throw new CamelCliTransientException("Send timeout while sending message via Camel CLI");
        }

        if (output.contains("matches 0 running Camel integrations")) {
            // the Camel CLI did not find the running integration - may happen when reading the integration status concurrently
            throw new CamelCliTransientException("Error while sending message via Camel CLI - no running Camel integration found: '%s'"
                    .formatted(output.trim()));
        }

        return pao;
    }

    public ProcessAndOutput receive(String ... args) {
        List<String> fullArgs = new ArrayList<>();
        fullArgs.add("receive");
        fullArgs.addAll(Arrays.asList(args));

        return app.runAsync("cmd", fullArgs);
    }

    /**
     * Provides logs from a running Camel integration identified by its name.
     */
    public ProcessAndOutput log(String name, String... args) {
        List<String> commandArgs = new ArrayList<>();
        commandArgs.add(name);
        commandArgs.addAll(Arrays.asList(args));
        return app.runAsync("log", commandArgs.toArray(String[]::new));
    }

    /**
     * Get platform-http server URL for a running Camel integration.
     * Returns the server base URL (e.g. "http://0.0.0.0:57381") or empty string if unavailable.
     */
    public String getPlatformHttpServer(String name) {
        try {
            ProcessAndOutput p = app.run("get", "platform-http", name, "--json");
            String output = p.getOutput().trim();

            if (output.isBlank() || !MessagePayloadUtils.isJson(output)) {
                return "";
            }

            List<Map<String, String>> endpoints = new JsonMapper().readValue(output, new TypeReference<>() {});
            if (endpoints.isEmpty()) {
                return "";
            }

            String url = endpoints.get(0).getOrDefault("url", "");
            if (url.isBlank()) {
                return "";
            }

            // Extract server base URL (scheme + host + port) from the first endpoint URL
            int schemeEnd = url.indexOf("://");
            if (schemeEnd < 0) {
                return "";
            }
            int pathStart = url.indexOf('/', schemeEnd + 3);
            return pathStart > 0 ? url.substring(0, pathStart) : url;
        } catch (Exception e) {
            logger.debug("Failed to get platform-http server URL for integration '{}': {}", name, e.getMessage());
            return "";
        }
    }

    public KubernetesPlugin kubernetes() {
        return new KubernetesPlugin(app);
    }

    public InfraPlugin infra() {
        return new InfraPlugin(app);
    }

}
