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

import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

import org.aesh.AeshRuntimeRunner;
import org.aesh.command.Command;
import org.aesh.command.CommandDefinition;
import org.aesh.command.CommandResult;
import org.aesh.command.GroupCommand;
import org.aesh.command.invocation.CommandInvocation;
import org.aesh.command.option.Option;
import org.citrusframework.CitrusSettings;
import org.citrusframework.CitrusVersion;
import org.citrusframework.jbang.cli.commands.Agent;
import org.citrusframework.jbang.cli.commands.Complete;
import org.citrusframework.jbang.cli.commands.Config;
import org.citrusframework.jbang.cli.commands.Doc;
import org.citrusframework.jbang.cli.commands.Doctor;
import org.citrusframework.jbang.cli.commands.Export;
import org.citrusframework.jbang.cli.commands.Init;
import org.citrusframework.jbang.cli.commands.Inspect;
import org.citrusframework.jbang.cli.commands.Lint;
import org.citrusframework.jbang.cli.commands.ListTests;
import org.citrusframework.jbang.cli.commands.Overview;
import org.citrusframework.jbang.cli.commands.Run;
import org.citrusframework.jbang.cli.commands.Transform;
import org.citrusframework.jbang.cli.commands.Version;
import org.citrusframework.jbang.cli.config.ConfigStore;
import org.citrusframework.jbang.cli.version.MavenCentralVersionClient;
import org.citrusframework.jbang.cli.version.VersionCache;

@CommandDefinition(name = "citrus", description = "Citrus JBang CLI", generateHelp = true,
        groupCommands = {Init.class, Inspect.class, Lint.class, Run.class, Export.class, ListTests.class, Transform.class, Overview.class, Agent.class, Complete.class, Doc.class, Doctor.class, Version.class, Config.class})
public class CitrusJBangMain implements GroupCommand<CommandInvocation> {

    private Printer out = new Printer.SystemOutPrinter();
    private ConfigStore configStore;

    @Option(name = "version", shortName = 'V', hasValue = false, description = "Display version information")
    boolean versionRequested;

    public static void run(String... args) {
        run(new CitrusJBangMain(), args);
    }

    public static void run(CitrusJBangMain main, String... args) {
        int exitCode = main.execute(args);
        main.quit(exitCode);
    }

    public int execute(String... args) {
        // Dispatch through a canonical root so subclasses (e.g. test doubles
        // overriding quit/getOut, which do not inherit @CommandDefinition)
        // still resolve command metadata. Mutable state is the printer and
        // the configuration store.
        CitrusJBangMain root = new CitrusJBangMain()
                .withPrinter(getOut())
                .withConfigStore(getConfigStore());
        CommandResult result = AeshRuntimeRunner.builder()
                .command(root)
                .args(args)
                .execute();
        return result.getExitCode();
    }

    @Override
    public CommandResult execute(CommandInvocation invocation) {
        if (versionRequested) {
            printer().println(CitrusVersion.version());
            return CommandResult.SUCCESS;
        }
        printer().println(invocation.getHelpInfo());
        return CommandResult.SUCCESS;
    }

    @Override
    public List<Command<CommandInvocation>> getCommands() {
        return List.of(
                new Init(this),
                new Inspect(this),
                new Lint(this),
                new Run(this),
                new Export(this),
                new ListTests(this),
                new Transform(this),
                new Overview(this),
                new Agent(this),
                new Complete(this),
                new Doc(this),
                new Doctor(this),
                new Version(this),
                new Config(this));
    }

    private Printer printer() {
        return out;
    }

    /**
     * Finish this main with given exit code. By default, uses system exit to terminate. Subclasses may want to
     * overwrite this exit behavior e.g. during unit tests.
     */
    protected void quit(int exitCode) {
        System.exit(exitCode);
    }

    /**
     * Uses this printer for writing command output.
     * @param out to use with this main.
     */
    public CitrusJBangMain withPrinter(Printer out) {
        this.out = out;
        return this;
    }

    public Printer getOut() {
        return out;
    }

    /**
     * Uses this configuration store for reading and writing user preferences.
     * @param store to use with this main.
     */
    public CitrusJBangMain withConfigStore(ConfigStore store) {
        this.configStore = store;
        return this;
    }

    public ConfigStore getConfigStore() {
        if (configStore == null) {
            return ConfigStore.defaultStore();
        }
        return configStore;
    }

    public static class Settings {
        private static final String JBANG_PROPERTY_PREFIX = "citrus.jbang.";
        private static final String JBANG_ENV_PREFIX = "CITRUS_JBANG_";

        private static final String JBANG_TEST_SOURCE_FILE_EXT_PROPERTY = JBANG_PROPERTY_PREFIX + "test.source.file.ext";
        private static final String JBANG_TEST_SOURCE_FILE_EXT_ENV = JBANG_ENV_PREFIX + "TEST_SOURCE_FILE_EXT";
        private static final String[] JBANG_TEST_SOURCE_FILE_EXT_DEFAULT = new String[] {
                ".citrus.groovy", ".citrus.test.groovy", ".citrus.it.groovy", ".citrus-test.groovy", ".citrus-it.groovy",
                ".citrus.yaml", ".citrus.test.yaml", ".citrus.it.yaml", ".citrus-test.yaml", ".citrus-it.yaml",
                ".citrus.xml", ".citrus.test.xml", ".citrus.it.xml", ".citrus-test.xml", ".citrus-it.xml",
                ".feature", ".citrus.feature",
                "Test.java", "IT.java", "TestCase.java", "ITCase.java",
                "Test.xml", "IT.xml"
        };

        private static final String WORK_DIR_PROPERTY = JBANG_PROPERTY_PREFIX + "work.dir";
        private static final String WORK_DIR_ENV = JBANG_ENV_PREFIX + "WORK_DIR";
        private static final String WORK_DIR_DEFAULT = ".citrus-jbang"; // must be in sync with JBangSettings in citrus-jbang-connector module

        private static final String CLIPBOARD_GENERATED_FILE_PROPERTY = JBANG_PROPERTY_PREFIX + "clipboard.generated.file";
        private static final String CLIPBOARD_GENERATED_FILE_ENV = JBANG_ENV_PREFIX + "CLIPBOARD_GENERATED_FILE";
        private static final String CLIPBOARD_GENERATED_FILE_DEFAULT = getWorkDir() + "/generated-clipboard";

        private static final String REPORT_DIRECTORY_PROPERTY = JBANG_PROPERTY_PREFIX + "report.directory";
        private static final String REPORT_DIRECTORY_ENV = JBANG_ENV_PREFIX + "REPORT_DIRECTORY";
        private static final String REPORT_DIRECTORY_DEFAULT = getWorkDir() + "/citrus-reports";

        private static final String CAMEL_VERSION_PROPERTY = "citrus.camel.jbang.version";
        private static final String CAMEL_VERSION_ENV = "CITRUS_CAMEL_JBANG_VERSION";
        public static final String CAMEL_VERSION_DEFAULT = "4.23.0";

        private static final String MODULES_PROPERTY = JBANG_PROPERTY_PREFIX + "modules";
        private static final String MODULES_ENV = JBANG_ENV_PREFIX + "MODULES";

        private static final String DEPENDENCIES_PROPERTY = JBANG_PROPERTY_PREFIX + "dependencies";
        private static final String DEPENDENCIES_ENV = JBANG_ENV_PREFIX + "DEPENDENCIES";

        private static final String VERSION_LIST_URL_PROPERTY = JBANG_PROPERTY_PREFIX + "version.list.url";
        private static final String VERSION_LIST_URL_ENV = JBANG_ENV_PREFIX + "VERSION_LIST_URL";
        public static final String VERSION_LIST_URL_DEFAULT = MavenCentralVersionClient.DEFAULT_URL;

        private static final String VERSION_CACHE_TTL_PROPERTY = JBANG_PROPERTY_PREFIX + "version.cache.ttl";
        private static final String VERSION_CACHE_TTL_ENV = JBANG_ENV_PREFIX + "VERSION_CACHE_TTL";
        public static final String VERSION_CACHE_TTL_DEFAULT = "24h";

        private static final String VERSION_CACHE_FILE_PROPERTY = JBANG_PROPERTY_PREFIX + "version.cache.file";
        private static final String VERSION_CACHE_FILE_ENV = JBANG_ENV_PREFIX + "VERSION_CACHE_FILE";

        private static final Pattern PACKAGE_PATTERN = Pattern.compile(
                "^\\s*package\\s+([a-zA-Z][\\.\\w]*)\\s*;.*$", Pattern.MULTILINE);

        private static final Pattern CLASS_PATTERN = Pattern.compile(
                "^\\s*public class\\s+([a-zA-Z0-9]*)[\\s+|;].*$", Pattern.MULTILINE);

        private Settings() {
            // prevent instantiation of utility class
        }

        /**
         * Gets the list of accepted file extensions for Citrus test source files.
         * Values may be set as a comma-delimited String of supported file name patterns.
         */
        public static String[] getTestSourceFileExt() {
            return Optional.ofNullable(System.getProperty(JBANG_TEST_SOURCE_FILE_EXT_PROPERTY, System.getenv(JBANG_TEST_SOURCE_FILE_EXT_ENV)))
                    .map(value -> value.replaceAll("\\s", "").split(","))
                    .orElse(JBANG_TEST_SOURCE_FILE_EXT_DEFAULT);
        }

        /**
         * Gets the current working directory for the JBang command.
         * File resources are read from this directory.
         */
        public static String getWorkDir() {
            return CitrusSettings.getPropertyEnvOrDefault(WORK_DIR_PROPERTY, WORK_DIR_ENV, WORK_DIR_DEFAULT);
        }

        /**
         * Test sources generated from clipboard are stored temporarily to this directory.
         */
        public static String getClipboardGeneratedFile() {
            return CitrusSettings.getPropertyEnvOrDefault(CLIPBOARD_GENERATED_FILE_PROPERTY, CLIPBOARD_GENERATED_FILE_ENV, CLIPBOARD_GENERATED_FILE_DEFAULT);
        }

        /**
         * The directory where Citrus generates test reports for the Citrus JBang test execution.
         */
        public static String getReportDirectory() {
            return CitrusSettings.getPropertyEnvOrDefault(REPORT_DIRECTORY_PROPERTY, REPORT_DIRECTORY_ENV, REPORT_DIRECTORY_DEFAULT);
        }

        /**
         * Gets Citrus modules that should be loaded as additional dependencies and added to the classpath.
         */
        public static String[] getModules() {
            return CitrusSettings.getPropertyEnvOrDefault(MODULES_PROPERTY, MODULES_ENV, "").split(",");
        }

        /**
         * Gets additional dependencies in the form of Maven GAVs that should be added to the classpath.
         */
        public static String[] getDependencies() {
            return CitrusSettings.getPropertyEnvOrDefault(DEPENDENCIES_PROPERTY, DEPENDENCIES_ENV, "").split(",");
        }

        public static Pattern getClassPattern() {
            return CLASS_PATTERN;
        }

        public static Pattern getPackagePattern() {
            return PACKAGE_PATTERN;
        }

        public static String getCamelVersion() {
            return CitrusSettings.getPropertyEnvOrDefault(CAMEL_VERSION_PROPERTY, CAMEL_VERSION_ENV,
                    CitrusSettings.getPropertyEnvOrDefault("camel.jbang.version", "CAMEL_JBANG_VERSION", CAMEL_VERSION_DEFAULT));
        }

        /**
         * Maven Central search API URL used to list published Citrus versions.
         */
        public static String getVersionListUrl() {
            return CitrusSettings.getPropertyEnvOrDefault(VERSION_LIST_URL_PROPERTY, VERSION_LIST_URL_ENV, VERSION_LIST_URL_DEFAULT);
        }

        /**
         * Time-to-live for the locally cached Maven Central version list response.
         */
        public static String getVersionCacheTtl() {
            return CitrusSettings.getPropertyEnvOrDefault(VERSION_CACHE_TTL_PROPERTY, VERSION_CACHE_TTL_ENV, VERSION_CACHE_TTL_DEFAULT);
        }

        /**
         * Path to the locally cached Maven Central version list response.
         */
        public static String getVersionCacheFile() {
            String fallback = VersionCache.defaultCacheFile().toString();
            return CitrusSettings.getPropertyEnvOrDefault(VERSION_CACHE_FILE_PROPERTY, VERSION_CACHE_FILE_ENV, fallback);
        }
    }
}
