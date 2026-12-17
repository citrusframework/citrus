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

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.citrusframework.config.CitrusConfigProperties;
import org.citrusframework.config.CitrusConfigProperty;

@CitrusConfigProperties(prefix = "citrus.jbang", description = "JBang connector settings")
public final class JBangSettings {

    private static final String JBANG_PROPERTY_PREFIX = "citrus.jbang.";
    private static final String JBANG_ENV_PREFIX = "CITRUS_JBANG_";

    @CitrusConfigProperty(description = "Comma-separated list of JBang trust URLs.")
    private static final String TRUST_URLS_PROPERTY = JBANG_PROPERTY_PREFIX + "trust.urls";
    private static final String TRUST_URLS_ENV = JBANG_ENV_PREFIX + "TRUST_URLS";

    @CitrusConfigProperty(description = "Automatically download JBang binary when not present on host.", type = "java.lang.Boolean", defaultValue = "true")
    private static final String JBANG_AUTO_DOWNLOAD_PROPERTY = JBANG_PROPERTY_PREFIX + "auto.download";
    private static final String JBANG_AUTO_DOWNLOAD_ENV = JBANG_ENV_PREFIX + "AUTO_DOWNLOAD";
    private static final String JBANG_AUTO_DOWNLOAD_DEFAULT = "true";

    @CitrusConfigProperty(description = "URL for downloading the JBang binary.", defaultValue = "https://jbang.dev/releases/latest/download/jbang.zip")
    private static final String JBANG_DOWNLOAD_URL_PROPERTY = JBANG_PROPERTY_PREFIX + "download.url";
    private static final String JBANG_DOWNLOAD_URL_ENV = JBANG_ENV_PREFIX + "DOWNLOAD_URL";
    private static final String JBANG_DOWNLOAD_URL_DEFAULT = "https://jbang.dev/releases/latest/download/jbang.zip";

    @CitrusConfigProperty(description = "Automatically add Citrus JBang URL to the set of trust URLs.", type = "java.lang.Boolean", defaultValue = "true")
    private static final String JBANG_AUTO_TRUST_PROPERTY = JBANG_PROPERTY_PREFIX + "auto.trust";
    private static final String JBANG_AUTO_TRUST_ENV = JBANG_ENV_PREFIX + "AUTO_TRUST";
    private static final String JBANG_AUTO_TRUST_DEFAULT = "true";

    @CitrusConfigProperty(description = "Citrus JBang trust URL.", defaultValue = "https://github.com/citrusframework/citrus/")
    private static final String JBANG_CITRUS_TRUST_URL_PROPERTY = JBANG_PROPERTY_PREFIX + "trust.url";
    private static final String JBANG_CITRUS_TRUST_URL_ENV = JBANG_ENV_PREFIX + "TRUST_URL";
    private static final String JBANG_CITRUS_TRUST_URL_DEFAULT = "https://github.com/citrusframework/citrus/";

    @CitrusConfigProperty(description = "JBang local work directory.", defaultValue = ".citrus-jbang")
    private static final String WORK_DIR_PROPERTY = JBANG_PROPERTY_PREFIX + "work.dir";
    private static final String WORK_DIR_ENV = JBANG_ENV_PREFIX + "WORK_DIR";
    private static final String WORK_DIR_DEFAULT = ".citrus-jbang"; // must be in sync with CitrusJBangMain.Settings in citrus-jbang module

    @CitrusConfigProperty(description = "Redirect JBang process output to a file in the current working directory.", type = "java.lang.Boolean", defaultValue = "false")
    private static final String DUMP_PROCESS_OUTPUT_PROPERTY = JBANG_PROPERTY_PREFIX + "dump.process.output";
    private static final String DUMP_PROCESS_OUTPUT_ENV = JBANG_ENV_PREFIX + "DUMP_PROCESS_OUTPUT";
    private static final String DUMP_PROCESS_OUTPUT_DEFAULT = "false";

    @CitrusConfigProperty(description = "Citrus JBang app name.", defaultValue = "citrus@citrusframework/citrus")
    private static final String APP_PROPERTY = JBANG_PROPERTY_PREFIX + "app";
    private static final String APP_ENV = JBANG_ENV_PREFIX + "APP";
    private static final String APP_DEFAULT = "citrus@citrusframework/citrus";

    @CitrusConfigProperty(description = "Comma-separated list of Maven repositories for JBang dependency resolution (e.g. 'mavenlocal').")
    private static final String REPOS_PROPERTY = JBANG_PROPERTY_PREFIX + "repos";
    private static final String REPOS_ENV = JBANG_ENV_PREFIX + "REPOS";

    @CitrusConfigProperty(description = "JBang command arguments as comma-delimited key=value pairs.")
    private static final String ARGS_PROPERTY = JBANG_PROPERTY_PREFIX + "args";
    private static final String ARGS_ENV = JBANG_ENV_PREFIX + "ARGS";

    @CitrusConfigProperty(description = "Path to the JBang executable.")
    private static final String JBANG_EXECUTABLE_PROPERTY = JBANG_PROPERTY_PREFIX + "executable";
    private static final String JBANG_EXECUTABLE_ENV = JBANG_ENV_PREFIX + "EXECUTABLE";
    private static final String JBANG_EXECUTABLE_DEFAULT = "";

    private static final String JBANG_LAUNCH_CMD = "JBANG_LAUNCH_CMD";

    private JBangSettings() {
        // prevent instantiation of utility class
    }

    /**
     * JBang download url.
     */
    public static String getJBangDownloadUrl() {
        return System.getProperty(JBANG_DOWNLOAD_URL_PROPERTY,
                System.getenv(JBANG_DOWNLOAD_URL_ENV) != null ? System.getenv(JBANG_DOWNLOAD_URL_ENV) : JBANG_DOWNLOAD_URL_DEFAULT);
    }

    /**
     * JBang Citrus trust url.
     */
    public static String getCitrusTrustUrl() {
        return System.getProperty(JBANG_CITRUS_TRUST_URL_PROPERTY,
                System.getenv(JBANG_CITRUS_TRUST_URL_ENV) != null ? System.getenv(JBANG_CITRUS_TRUST_URL_ENV) : JBANG_CITRUS_TRUST_URL_DEFAULT);
    }

    /**
     * JBang local work dir.
     */
    public static Path getWorkDir() {
        String workDir = Optional.ofNullable(System.getProperty(WORK_DIR_PROPERTY, System.getenv(WORK_DIR_ENV))).orElse(WORK_DIR_DEFAULT);

        Path path = Paths.get(workDir);
        if (path.isAbsolute()) {
            return path.toAbsolutePath();
        } else {
            return Paths.get("").toAbsolutePath().resolve(workDir).toAbsolutePath();
        }
    }

    /**
     * JBang trust URLs.
     */
    public static String[] getTrustUrls() {
        List<String> trustUrls = Optional.ofNullable(System.getProperty(TRUST_URLS_PROPERTY, System.getenv(TRUST_URLS_ENV)))
                .map(urls -> urls.split(","))
                .map(Arrays::asList)
                .orElseGet(ArrayList::new);

        if (isAutoTrust() && !trustUrls.contains(getCitrusTrustUrl())) {
            trustUrls.add(getCitrusTrustUrl());
        }

        return trustUrls.toArray(new String[]{});
    }

    /**
     * When set to true the Citrus JBang URL is added automatically to the set of trust URLs.
     */
    public static boolean isAutoTrust() {
        return Boolean.parseBoolean(System.getProperty(JBANG_AUTO_TRUST_PROPERTY,
                System.getenv(JBANG_AUTO_TRUST_ENV) != null ? System.getenv(JBANG_AUTO_TRUST_ENV) : JBANG_AUTO_TRUST_DEFAULT));
    }

    /**
     * When set to true JBang binary is downloaded automatically when not present on host.
     */
    public static boolean isAutoDownload() {
        return Boolean.parseBoolean(System.getProperty(JBANG_AUTO_DOWNLOAD_PROPERTY,
                System.getenv(JBANG_AUTO_DOWNLOAD_ENV) != null ? System.getenv(JBANG_AUTO_DOWNLOAD_ENV) : JBANG_AUTO_DOWNLOAD_DEFAULT));
    }

    /**
     * When set to true JBang process output will be redirected to a file in the current working directory.
     */
    public static boolean isDumpProcessOutput() {
        return Boolean.parseBoolean(System.getProperty(DUMP_PROCESS_OUTPUT_PROPERTY,
                System.getenv(DUMP_PROCESS_OUTPUT_ENV) != null ? System.getenv(DUMP_PROCESS_OUTPUT_ENV) : DUMP_PROCESS_OUTPUT_DEFAULT));
    }

    /**
     * Citrus JBang app name.
     */
    public static String getApp() {
        return System.getProperty(APP_PROPERTY,
                System.getenv(APP_ENV) != null ? System.getenv(APP_ENV) : APP_DEFAULT);
    }

    /**
     * Gets the path to the JBang executable if set.
     * Checks for JBANG_LAUNCH_CMD environment variable first which is automatically set when a JBang script calls another JBang script.
     * If this is not set method checks for Citrus related JBANG_EXECUTABLE setting.
     * In case none of the above is set the default value is an empty string indicating that default OS related JBang executable should be used.
     */
    public static String getJBangExecutable() {
        return Optional.ofNullable(System.getenv(JBANG_LAUNCH_CMD))
                .or(() -> Optional.ofNullable(System.getProperty(JBANG_EXECUTABLE_PROPERTY, System.getenv(JBANG_EXECUTABLE_ENV))))
                .orElse(JBANG_EXECUTABLE_DEFAULT);
    }

    /**
     * Additional Maven repositories for JBang dependency resolution.
     * Values are specified as a comma-delimited list of repository identifiers or URLs.
     * JBang built-in aliases such as {@code mavenlocal} are supported.
     */
    public static List<String> getRepos() {
        return parseRepos(System.getProperty(REPOS_PROPERTY, System.getenv(REPOS_ENV)));
    }

    /**
     * JBang command arguments resolved from system property or environment variable.
     * Arguments are specified as comma-delimited key=value pairs. Repeated argument names
     * are merged into a single argument with comma-separated values.
     */
    public static List<String> getArgs() {
        return parseArgs(System.getProperty(ARGS_PROPERTY, System.getenv(ARGS_ENV)));
    }

    /**
     * Parses a comma-delimited list of Maven repository identifiers or URLs.
     */
    static List<String> parseRepos(String reposValue) {
        if (reposValue == null || reposValue.isBlank()) {
            return Collections.emptyList();
        }

        List<String> repos = new ArrayList<>();
        for (String part : reposValue.split(",")) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                repos.add(trimmed);
            }
        }
        return repos;
    }

    /**
     * Parses comma-delimited key=value argument pairs into a list of JBang command arguments.
     * Adds the "--" prefix to argument names when not already present.
     * Merges repeated argument names into a single "--arg=value1,value2" argument.
     * Empty values produce flag-only arguments (e.g., "fresh=" becomes "--fresh").
     */
    static List<String> parseArgs(String argsValue) {
        if (argsValue == null || argsValue.isBlank()) {
            return Collections.emptyList();
        }

        LinkedHashMap<String, List<String>> argMap = new LinkedHashMap<>();
        for (String part : argsValue.split(",")) {
            String trimmed = part.trim();
            if (trimmed.isEmpty()) {
                continue;
            }

            int eqIndex = trimmed.indexOf('=');
            String name;
            String value;
            if (eqIndex >= 0) {
                name = trimmed.substring(0, eqIndex).trim();
                value = trimmed.substring(eqIndex + 1).trim();
            } else {
                name = trimmed;
                value = "";
            }

            if (!name.startsWith("--")) {
                name = "--" + name;
            }

            argMap.computeIfAbsent(name, k -> new ArrayList<>());
            if (!value.isEmpty()) {
                argMap.get(name).add(value);
            }
        }

        List<String> result = new ArrayList<>();
        for (Map.Entry<String, List<String>> entry : argMap.entrySet()) {
            if (entry.getValue().isEmpty()) {
                result.add(entry.getKey());
            } else {
                result.add(entry.getKey() + "=" + String.join(",", entry.getValue()));
            }
        }

        return result;
    }
}
