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

package org.citrusframework.jbang.cli.commands;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

import org.aesh.AeshRuntimeRunner;
import org.aesh.command.CommandDefinition;
import org.aesh.command.CommandResult;
import org.aesh.command.invocation.CommandInvocation;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.citrusframework.CitrusInstanceManager;
import org.citrusframework.CitrusVersion;
import org.citrusframework.jbang.cli.CitrusJBangMain;
import org.citrusframework.jbang.cli.LoggingSupport;
import org.citrusframework.jbang.cli.config.ConfigKeys;
import org.citrusframework.jbang.cli.config.ConfigScope;
import org.citrusframework.spi.Resources;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;

@ResourceLock("citrus-jbang-run")
public class RunTest extends CommandTest {

    @Test
    public void shouldExposeOptionsToSubclasses() {
        RecordingRun run = new RecordingRun();

        CommandResult result = AeshRuntimeRunner.builder()
                .command(run)
                .args("--logging=false", "--logging-level=debug", "--logging-color=false", "--clear")
                .execute();

        Assertions.assertEquals(CommandResult.SUCCESS, result);
        Assertions.assertTrue(run.executed, "Expected command to be executed");
        Assertions.assertFalse(run.observedLogging, "Expected logging option to be readable by subclasses");
        Assertions.assertEquals("debug", run.observedLoggingLevel, "Expected logging level option to be readable by subclasses");
        Assertions.assertFalse(run.observedLoggingColor, "Expected logging color option to be readable by subclasses");
        Assertions.assertTrue(run.observedClear, "Expected clear option to be readable by subclasses");

        Assertions.assertTrue(run.loggingColorAfterSet, "Expected logging color option to be writable by subclasses");
        Assertions.assertFalse(run.clearAfterSet, "Expected clear option to be writable by subclasses");
    }

    @CommandDefinition(name = "run", description = "Recording run")
    public static class RecordingRun extends Run {
        boolean executed;
        boolean observedLogging;
        String observedLoggingLevel;
        boolean observedLoggingColor;
        boolean observedClear;
        boolean loggingColorAfterSet;
        boolean clearAfterSet;

        RecordingRun() {
            super(null);
        }

        @Override
        public CommandResult execute(CommandInvocation invocation) {
            executed = true;
            observedLogging = isLogging();
            observedLoggingLevel = getLoggingLevel();
            observedLoggingColor = isLoggingColor();
            observedClear = isClear();

            setLoggingColor(!observedLoggingColor);
            setClear(!observedClear);

            loggingColorAfterSet = isLoggingColor();
            clearAfterSet = isClear();
            return CommandResult.SUCCESS;
        }
    }

    @Test
    public void shouldRunJavaTest() {
        Path source = Resources.fromClasspath("runnable/SampleIT.java").file().toPath();

        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("run", source.toString());
    }

    @Test
    public void shouldRunYamlTest() {
        Path source = Resources.fromClasspath("runnable/yaml-sample.citrus.it.yaml").file().toPath();

        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("run", source.toString());
    }

    @Test
    public void shouldRunXmlTest() {
        Path source = Resources.fromClasspath("runnable/xml-sample.citrus.it.xml").file().toPath();

        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("run", source.toString());
    }

    @Test
    public void shouldRunGroovyTest() {
        Path source = Resources.fromClasspath("runnable/groovy-sample.citrus.it.groovy").file().toPath();

        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("run", source.toString());
    }

    @Test
    public void shouldRunCucumberTest() {
        Path source = Resources.fromClasspath("runnable/cucumber-sample.citrus.it.feature").file().toPath();

        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("run", source.toString());
    }

    @Test
    public void shouldRunMultiTestYamlFile() {
        useNewCitrusInstance();

        Path source = Resources.fromClasspath("multi/multi-sample.citrus.it.yaml").file().toPath();

        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("run", source.toString());
    }

    @Test
    public void shouldRunMultiTestXmlFile() {
        useNewCitrusInstance();

        Path source = Resources.fromClasspath("multi/multi-sample.citrus.it.xml").file().toPath();

        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("run", source.toString());
    }

    @Test
    public void shouldFailWhenTestOfMultiTestXmlFileFails() {
        useNewCitrusInstance();

        Path source = Resources.fromClasspath("multi/multi-failing-test.citrus.it.xml").file().toPath();

        CitrusJBangMain main = createCitrusJBangMain(1);
        main.execute("run", source.toString());
    }

    @Test
    public void shouldFailWhenAfterAllOfMultiTestXmlFileFails() {
        useNewCitrusInstance();

        Path source = Resources.fromClasspath("multi/multi-failing-after-all.citrus.it.xml").file().toPath();

        CitrusJBangMain main = createCitrusJBangMain(1);
        main.execute("run", source.toString());
    }

    @Test
    public void shouldRunValidXmlFileNextToBrokenMultiTestFile() {
        useNewCitrusInstance();

        Path valid = Resources.fromClasspath("multi/multi-sample.citrus.it.xml").file().toPath();
        Path broken = Resources.fromClasspath("multi/multi-empty.citrus.it.xml").file().toPath();

        CitrusJBangMain main = createCitrusJBangMain(1);
        main.execute("run", valid.toString(), broken.toString());
    }

    @Test
    public void shouldFailWhenTestOfMultiTestFileFails() {
        useNewCitrusInstance();

        Path source = Resources.fromClasspath("multi/multi-failing-test.citrus.it.yaml").file().toPath();

        CitrusJBangMain main = createCitrusJBangMain(1);
        main.execute("run", source.toString());
    }

    @Test
    public void shouldFailWhenAfterAllOfMultiTestFileFails() {
        useNewCitrusInstance();

        Path source = Resources.fromClasspath("multi/multi-failing-after-all.citrus.it.yaml").file().toPath();

        CitrusJBangMain main = createCitrusJBangMain(1);
        main.execute("run", source.toString());
    }

    @Test
    public void shouldRunValidFileNextToBrokenMultiTestFile() {
        useNewCitrusInstance();

        Path valid = Resources.fromClasspath("multi/multi-sample.citrus.it.yaml").file().toPath();
        Path broken = Resources.fromClasspath("multi/multi-empty.citrus.it.yaml").file().toPath();

        CitrusJBangMain main = createCitrusJBangMain(1);
        main.execute("run", valid.toString(), broken.toString());
    }

    @Test
    public void shouldRunAllTest() {
        Path source = Resources.fromClasspath("runnable").file().toPath();

        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("run", source.toString());
    }

    @Test
    public void shouldKeepWorkDirectoryAcrossRuns() throws IOException {
        Path source = Resources.fromClasspath("runnable/yaml-sample.citrus.it.yaml").file().toPath();
        Path workDir = workingDir.resolve("keep-work-dir");
        Path reportDirectory = workDir.resolve("citrus-reports");

        deleteRecursively(workDir);

        String previousWorkDir = System.getProperty("citrus.jbang.work.dir");
        String previousReportDirectory = System.getProperty("citrus.jbang.report.directory");
        String previousCitrusReportDirectory = System.getProperty("citrus.report.directory");

        try {
            System.setProperty("citrus.jbang.work.dir", workDir.toString());
            System.setProperty("citrus.jbang.report.directory", reportDirectory.toString());
            System.setProperty("citrus.report.directory", reportDirectory.toString());

            CitrusJBangMain main = createCitrusJBangMain();
            main.execute("run", source.toString());

            List<Path> flowReports = listFlowReports(reportDirectory);
            Assertions.assertFalse(flowReports.isEmpty(), "Expected at least one flow report after the first run");
            int firstRunCount = flowReports.size();

            Path sentinel = Files.writeString(workDir.resolve("sentinel.txt"), "sentinel");

            main = createCitrusJBangMain();
            main.execute("run", source.toString());

            Assertions.assertTrue(Files.exists(sentinel), "Expected the work directory to be kept intact between runs");

            List<Path> flowReportsAfterSecondRun = listFlowReports(reportDirectory);
            Assertions.assertTrue(flowReportsAfterSecondRun.size() > firstRunCount, "Expected additional flow reports after the second run");
        } finally {
            restoreProperty("citrus.jbang.work.dir", previousWorkDir);
            restoreProperty("citrus.jbang.report.directory", previousReportDirectory);
            restoreProperty("citrus.report.directory", previousCitrusReportDirectory);
        }
    }

    @Test
    public void shouldClearWorkDirectoryWithClearOption() throws IOException {
        Path source = Resources.fromClasspath("runnable/yaml-sample.citrus.it.yaml").file().toPath();
        Path workDir = workingDir.resolve("clear-work-dir");
        Path reportDirectory = workDir.resolve("citrus-reports");

        deleteRecursively(workDir);

        String previousWorkDir = System.getProperty("citrus.jbang.work.dir");
        String previousReportDirectory = System.getProperty("citrus.jbang.report.directory");
        String previousCitrusReportDirectory = System.getProperty("citrus.report.directory");

        try {
            System.setProperty("citrus.jbang.work.dir", workDir.toString());
            System.setProperty("citrus.jbang.report.directory", reportDirectory.toString());
            System.setProperty("citrus.report.directory", reportDirectory.toString());

            CitrusJBangMain main = createCitrusJBangMain();
            main.execute("run", source.toString());

            List<Path> flowReports = listFlowReports(reportDirectory);
            Assertions.assertFalse(flowReports.isEmpty(), "Expected at least one flow report after the first run");

            Path sentinel = Files.writeString(workDir.resolve("sentinel.txt"), "sentinel");

            main = createCitrusJBangMain();
            main.execute("run", "--clear", source.toString());

            Assertions.assertFalse(Files.exists(sentinel), "Expected --clear to remove the work directory");
        } finally {
            restoreProperty("citrus.jbang.work.dir", previousWorkDir);
            restoreProperty("citrus.jbang.report.directory", previousReportDirectory);
            restoreProperty("citrus.report.directory", previousCitrusReportDirectory);
        }
    }

    /**
     * The exit status reporter of a run attaches to new Citrus instances only. A run in a fresh JVM always creates
     * one; in this shared test JVM an earlier run may have left its instance behind.
     */
    private static void useNewCitrusInstance() {
        CitrusInstanceManager.reset();
    }

    private static List<Path> listFlowReports(Path reportDirectory) throws IOException {
        if (!Files.isDirectory(reportDirectory)) {
            return List.of();
        }

        try (var paths = Files.list(reportDirectory)) {
            return paths.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString()
                            .matches(".*-flow-\\d+(-\\d+)?\\.(json|yaml)"))
                    .sorted().toList();
        }
    }

    private static void deleteRecursively(Path path) throws IOException {
        if (Files.notExists(path)) {
            return;
        }

        try (var files = Files.walk(path)) {
            for (Path file : files.sorted(Comparator.reverseOrder()).toList()) {
                Files.delete(file);
            }
        }
    }

    private static void restoreProperty(String propertyName, String previousValue) {
        if (previousValue == null) {
            System.clearProperty(propertyName);
        } else {
            System.setProperty(propertyName, previousValue);
        }
    }

    @AfterEach
    void resetLoggingLevel() {
        LoggingSupport.setRootLoggingLevel("INFO");
    }

    @Test
    public void shouldParseRepositoryUrlsWithoutSplittingProtocol() {
        Assertions.assertEquals(Map.of("custom", "https://repo.example.com/maven"),
                Run.parseRepositories(List.of("https://repo.example.com/maven")));
        Assertions.assertEquals(Map.of("corp", "https://repo.example.com/maven"),
                Run.parseRepositories(List.of("corp:https://repo.example.com/maven")));

        Map<String, String> twoBareUrls = Run.parseRepositories(List.of(
                "https://a.example.com/maven",
                "https://b.example.com/maven"));
        Assertions.assertEquals(List.of("custom", "custom-2"), List.copyOf(twoBareUrls.keySet()));
        Assertions.assertEquals("https://a.example.com/maven", twoBareUrls.get("custom"));
        Assertions.assertEquals("https://b.example.com/maven", twoBareUrls.get("custom-2"));

        Map<String, String> bareThenNamedCustom = Run.parseRepositories(List.of(
                "https://a.example.com/maven",
                "custom:https://b.example.com/maven"));
        Assertions.assertEquals(Map.of(
                "custom", "https://b.example.com/maven",
                "custom-2", "https://a.example.com/maven"), bareThenNamedCustom);

        Assertions.assertEquals(Map.of("custom", "repo.local:8081/maven"),
                Run.parseRepositories(List.of("repo.local:8081/maven")));
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> Run.parseRepositories(List.of("corp:")));
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> Run.parseRepositories(List.of("corp:https://a.example.com/maven",
                        "corp:https://b.example.com/maven")));
    }

    @Test
    public void shouldResolveRepositoriesFromConfigAndReplaceWithCommandLineOption() throws Exception {
        storeGlobal(ConfigKeys.REPOS,
                " https://a.example.com/maven , https://a.example.com/maven , corp:https://b.example.com/maven ");

        Run run = new Run(createCitrusJBangMain());
        Assertions.assertEquals(List.of("https://a.example.com/maven", "corp:https://b.example.com/maven"),
                run.resolveRepositories(configStore));

        run.repositories = List.of("https://c.example.com/maven");
        Assertions.assertEquals(List.of("https://c.example.com/maven"), run.resolveRepositories(configStore));

        run.repositories = null;
        configStore.store(ConfigScope.GLOBAL, new Properties());
        Assertions.assertTrue(run.resolveRepositories(configStore).isEmpty());
    }

    @Test
    public void shouldResolveLoggingLevelFromConfigAndCommandLineOption() throws Exception {
        storeGlobal(ConfigKeys.LOGGING_LEVEL, "DEBUG");

        Run run = new Run(createCitrusJBangMain());
        Assertions.assertEquals("DEBUG", run.resolveLoggingLevel(configStore));

        run.loggingLevel = "warn";
        Assertions.assertEquals("WARN", run.resolveLoggingLevel(configStore));

        run.loggingLevel = null;
        configStore.store(ConfigScope.GLOBAL, new Properties());
        Assertions.assertEquals("INFO", run.resolveLoggingLevel(configStore));
    }

    @Test
    public void shouldApplyConfiguredLoggingLevelWhenOptionOmitted() throws Exception {
        storeGlobal(ConfigKeys.LOGGING_LEVEL, "DEBUG");
        Path source = Resources.fromClasspath("runnable/SampleIT.java").file().toPath();

        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("run", source.toString());

        Assertions.assertEquals(Level.DEBUG, LogManager.getRootLogger().getLevel());
    }

    @Test
    public void shouldWarnWhenConfiguredCitrusVersionDiffersFromCurrentVersion() throws Exception {
        storeGlobal(ConfigKeys.CITRUS_VERSION, "99.0.0");
        Path source = Resources.fromClasspath("runnable/SampleIT.java").file().toPath();

        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("run", source.toString());

        String warnings = printer.getWarningOutput();
        Assertions.assertTrue(warnings.contains("99.0.0"), warnings);
        Assertions.assertTrue(warnings.contains(CitrusVersion.version()), warnings);
        Assertions.assertTrue(warnings.contains(
                "jbang \"-Dcitrus.jbang.version=99.0.0\" citrus@citrusframework/citrus run"), warnings);
    }

    @Test
    public void shouldNotWarnWhenConfiguredCitrusVersionMatchesCurrentVersion() throws Exception {
        storeGlobal(ConfigKeys.CITRUS_VERSION, CitrusVersion.version());
        Path source = Resources.fromClasspath("runnable/SampleIT.java").file().toPath();

        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("run", source.toString());

        Assertions.assertFalse(printer.getWarningOutput().contains("Configured Citrus version"),
                printer.getWarningOutput());
    }

    @Test
    public void shouldNotWarnWhenRunningCitrusVersionIsUnknown() throws Exception {
        storeGlobal(ConfigKeys.CITRUS_VERSION, "5.2.1");
        Run run = new Run(createCitrusJBangMain());
        run.warnOnCitrusVersionMismatch(configStore, "");

        Assertions.assertEquals("", printer.getWarningOutput());
    }

    @Test
    public void shouldOmitRelaunchCommandForLegacyCitrusVersion() throws Exception {
        storeGlobal(ConfigKeys.CITRUS_VERSION, "4.5.0");
        Run run = new Run(createCitrusJBangMain());
        run.warnOnCitrusVersionMismatch(configStore, "5.3.0");

        String warnings = printer.getWarningOutput();
        Assertions.assertTrue(warnings.contains("4.5.0"), warnings);
        Assertions.assertTrue(warnings.contains("5.0.0"), warnings);
        Assertions.assertFalse(warnings.contains("-Dcitrus.jbang.version"), warnings);
    }

    @Test
    public void shouldFailCleanlyOnInvalidCommandLineRepository() throws Exception {
        Path source = Resources.fromClasspath("runnable/SampleIT.java").file().toPath();

        CitrusJBangMain main = createCitrusJBangMain(1);
        main.execute("run", source.toString(), "--repository", "corp:");

        Assertions.assertTrue(printer.getOutput().contains("missing a URL"), printer.getOutput());
    }

    @Test
    public void shouldFailCleanlyOnInvalidConfiguredLoggingLevel() throws Exception {
        Path configFile = configStore.file(ConfigScope.GLOBAL);
        Files.createDirectories(configFile.getParent());
        Files.writeString(configFile, "logging-level=loud\n");
        Path source = Resources.fromClasspath("runnable/SampleIT.java").file().toPath();

        CitrusJBangMain main = createCitrusJBangMain(1);
        main.execute("run", source.toString());

        Assertions.assertTrue(printer.getOutput().contains(configFile.toString()), printer.getOutput());
    }

    private void storeGlobal(String key, String value) throws IOException {
        Properties properties = configStore.load(ConfigScope.GLOBAL);
        properties.setProperty(key, value);
        configStore.store(ConfigScope.GLOBAL, properties);
    }

    @Test
    public void shouldPreferDependencyFromCommandLineOverScannedVersion() {
        Set<String> declared = Set.of("org.apache.camel:camel-kafka:4.8.5");
        Set<String> dependencies = new HashSet<>(declared);

        Run.addScannedDependencies(dependencies, declared, new String[] {
                "org.apache.camel:camel-kafka:4.18.0",
                "org.apache.camel:camel-test-infra-kafka:4.18.0"
        });

        Assertions.assertEquals(Set.of("org.apache.camel:camel-kafka:4.8.5", "org.apache.camel:camel-test-infra-kafka:4.18.0"),
                dependencies);
    }

    @Test
    public void shouldPreferOldArtemisGroupIdFromCommandLineOverScannedClient() {
        Set<String> declared = Set.of("org.apache.activemq:artemis-jakarta-client:2.38.0");
        Set<String> dependencies = new HashSet<>(declared);

        Run.addScannedDependencies(dependencies, declared, new String[] { "org.apache.artemis:artemis-jakarta-client:2.57.0" });

        Assertions.assertEquals(Set.of("org.apache.activemq:artemis-jakarta-client:2.38.0"), dependencies);
    }

    @Test
    public void shouldKeepAllScannedVersionsWhenCommandLineNamesNone() {
        Set<String> dependencies = new HashSet<>();

        Run.addScannedDependencies(dependencies, Set.of(), new String[] {
                "org.apache.camel:camel-kafka:4.8.5",
                "org.apache.camel:camel-kafka:4.18.0"
        });

        Assertions.assertEquals(Set.of("org.apache.camel:camel-kafka:4.8.5", "org.apache.camel:camel-kafka:4.18.0"), dependencies);
    }
}
