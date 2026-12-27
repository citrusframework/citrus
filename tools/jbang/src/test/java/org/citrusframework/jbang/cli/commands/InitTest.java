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
import java.util.List;
import java.util.Properties;

import org.aesh.AeshRuntimeRunner;
import org.aesh.command.CommandDefinition;
import org.aesh.command.CommandResult;
import org.aesh.command.invocation.CommandInvocation;
import org.citrusframework.jbang.cli.CitrusJBangMain;
import org.citrusframework.jbang.cli.config.ConfigKeys;
import org.citrusframework.jbang.cli.config.ConfigScope;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

public class InitTest extends CommandTest {

    @Test
    public void shouldExposeOptionsToSubclasses() {
        RecordingInit init = new RecordingInit();

        CommandResult result = AeshRuntimeRunner.builder()
                .command(init)
                .args("SampleIT.java", "--directory=target/test-dir", "--force")
                .execute();

        Assertions.assertEquals(CommandResult.SUCCESS, result);
        Assertions.assertTrue(init.executed, "Expected command to be executed");
        Assertions.assertEquals("SampleIT.java", init.observedFile, "Expected file option to be readable by subclasses");
        Assertions.assertEquals("target/test-dir", init.observedDirectory, "Expected directory option to be readable by subclasses");
        Assertions.assertTrue(init.observedForce, "Expected force option to be readable by subclasses");
    }

    @CommandDefinition(name = "init", description = "Recording init")
    public static class RecordingInit extends Init {
        boolean executed;
        String observedFile;
        String observedDirectory;
        boolean observedForce;

        RecordingInit() {
            super(null);
        }

        @Override
        public CommandResult execute(CommandInvocation invocation) {
            executed = true;
            observedFile = getFile();
            observedDirectory = getDirectory();
            observedForce = isForce();
            return CommandResult.SUCCESS;
        }
    }

    @BeforeEach
    public void cleanTargetDir() throws IOException {
        Path targetDir = workingDir.resolve("test");
        if (Files.exists(targetDir)) {
            try (var walk = Files.walk(targetDir)) {
                walk.sorted(Comparator.reverseOrder())
                        .forEach(p -> p.toFile().delete());
            }
        }
    }

    @Test
    public void shouldInitJavaTest() {
        Path targetDir = workingDir.resolve("test");

        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("init", "SampleIT.java",
                "--directory", targetDir.toString());

        Assertions.assertEquals("", printer.getOutput());
        Assertions.assertTrue(targetDir.resolve("SampleIT.java").toFile().exists());
    }

    @Test
    public void shouldInitYamlTest() throws IOException {
        Path targetDir = workingDir.resolve("test");

        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("init", "sample.citrus.it.yaml",
                "--directory", targetDir.toString());

        Assertions.assertEquals("", printer.getOutput());
        Path yamlFile = targetDir.resolve("sample.citrus.it.yaml");
        Assertions.assertTrue(yamlFile.toFile().exists());

        List<String> lines = Files.readAllLines(yamlFile);
        Assertions.assertTrue(lines.getFirst().startsWith("# yaml-language-server: $schema="),
                "YAML test should start with schema comment line");
        Assertions.assertTrue(lines.stream().anyMatch(l -> l.startsWith("name: ")),
                "YAML test should contain the test name");
    }

    @Test
    public void shouldInitXmlTest() {
        Path targetDir = workingDir.resolve("test");

        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("init", "sample.citrus.it.xml",
                "--directory", targetDir.toString());

        Assertions.assertEquals("", printer.getOutput());
        Assertions.assertTrue(targetDir.resolve("sample.citrus.it.xml").toFile().exists());
    }

    @Test
    public void shouldInitGroovyTest() {
        Path targetDir = workingDir.resolve("test");

        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("init", "sample.citrus.it.groovy",
                "--directory", targetDir.toString());

        Assertions.assertEquals("", printer.getOutput());
        Assertions.assertTrue(targetDir.resolve("sample.citrus.it.groovy").toFile().exists());
    }

    @Test
    public void shouldInitFeatureTest() {
        Path targetDir = workingDir.resolve("test");

        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("init", "sample.citrus.it.feature",
                "--directory", targetDir.toString());

        Assertions.assertEquals("", printer.getOutput());
        Assertions.assertTrue(targetDir.resolve("sample.citrus.it.feature").toFile().exists());
    }

    @Test
    public void shouldFailWhenFileAlreadyExists() throws IOException {
        Path targetDir = workingDir.resolve("test");
        Files.createDirectories(targetDir);
        Path existingFile = targetDir.resolve("SampleIT.java");
        Files.writeString(existingFile, "existing content");

        CitrusJBangMain main = createCitrusJBangMain(1);
        main.execute("init", "SampleIT.java",
                "--directory", targetDir.toString());

        Assertions.assertEquals("Error: File already exists: %s (use --force to overwrite)".formatted(existingFile.toFile().getPath()), printer.getOutput());
        Assertions.assertEquals("existing content", Files.readString(existingFile));
    }

    @Test
    public void shouldOverwriteWithForce() throws IOException {
        Path targetDir = workingDir.resolve("test");
        Files.createDirectories(targetDir);
        Path existingFile = targetDir.resolve("SampleIT.java");
        Files.writeString(existingFile, "existing content");

        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("init", "SampleIT.java",
                "--directory", targetDir.toString(),
                "--force");

        Assertions.assertEquals("", printer.getOutput());
        Assertions.assertTrue(existingFile.toFile().exists());
        Assertions.assertNotEquals("existing content", Files.readString(existingFile));
    }

    @Test
    public void shouldHandleUnknownTestType() {
        Path targetDir = workingDir.resolve("test");

        CitrusJBangMain main = createCitrusJBangMain(1);
        main.execute("init", "sample.citrus.it.foo",
                "--directory", targetDir.toString());

        Assertions.assertEquals("Error: Unsupported file type 'foo' (supported types are: feature, java, yaml, xml, groovy)", printer.getOutput());
    }

    @Test
    public void shouldInitWithConfiguredGlobalDsl() throws IOException {
        Path targetDir = workingDir.resolve("test");
        storeDsl(ConfigScope.GLOBAL, "yaml");

        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("init", "SampleTest",
                "--directory", targetDir.toString());

        Assertions.assertEquals("", printer.getOutput());
        Assertions.assertTrue(targetDir.resolve("SampleTest.yaml").toFile().exists());
    }

    @Test
    public void shouldAppendConfiguredDslToDottedFileName() throws IOException {
        Path targetDir = workingDir.resolve("test");
        storeDsl(ConfigScope.GLOBAL, "yaml");

        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("init", "sample.citrus.it",
                "--directory", targetDir.toString());

        Assertions.assertEquals("", printer.getOutput());
        Assertions.assertTrue(targetDir.resolve("sample.citrus.it.yaml").toFile().exists());
    }

    @Test
    public void shouldAppendConfiguredDslToFileInDottedDirectory() throws IOException {
        Path targetDir = workingDir.resolve("test");
        storeDsl(ConfigScope.GLOBAL, "yaml");

        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("init", "my.tests/SampleTest",
                "--directory", targetDir.toString());

        Assertions.assertEquals("", printer.getOutput());
        Assertions.assertTrue(targetDir.resolve("my.tests/SampleTest.yaml").toFile().exists());
    }

    @Test
    public void shouldPreferLocalDslOverGlobal() throws IOException {
        Path targetDir = workingDir.resolve("test");
        storeDsl(ConfigScope.GLOBAL, "yaml");
        storeDsl(ConfigScope.LOCAL, "xml");

        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("init", "SampleTest",
                "--directory", targetDir.toString());

        Assertions.assertEquals("", printer.getOutput());
        Assertions.assertTrue(targetDir.resolve("SampleTest.xml").toFile().exists());
    }

    @Test
    public void shouldPreferCliDslOverConfiguredDsl() throws IOException {
        Path targetDir = workingDir.resolve("test");
        storeDsl(ConfigScope.GLOBAL, "yaml");

        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("init", "SampleTest",
                "--directory", targetDir.toString(),
                "--dsl", "groovy");

        Assertions.assertEquals("", printer.getOutput());
        Assertions.assertTrue(targetDir.resolve("SampleTest.groovy").toFile().exists());
    }

    @Test
    public void shouldPreferExplicitFileExtensionOverConfiguredDsl() throws IOException {
        Path targetDir = workingDir.resolve("test");
        storeDsl(ConfigScope.GLOBAL, "yaml");

        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("init", "sample.citrus.it.xml",
                "--directory", targetDir.toString());

        Assertions.assertEquals("", printer.getOutput());
        Assertions.assertTrue(targetDir.resolve("sample.citrus.it.xml").toFile().exists());
    }

    @Test
    public void shouldFailWithoutExtensionAndDsl() {
        Path targetDir = workingDir.resolve("test");

        CitrusJBangMain main = createCitrusJBangMain(1);
        main.execute("init", "SampleTest",
                "--directory", targetDir.toString());

        Assertions.assertEquals("Error: Unsupported file type '' (supported types are: feature, java, yaml, xml, groovy)", printer.getOutput());
    }

    @Test
    public void shouldFailWithInvalidCliDsl() {
        Path targetDir = workingDir.resolve("test");

        CitrusJBangMain main = createCitrusJBangMain(1);
        main.execute("init", "SampleTest",
                "--directory", targetDir.toString(),
                "--dsl", "cobol");

        Assertions.assertTrue(printer.getOutput().contains("Invalid value 'cobol'"));
        Assertions.assertTrue(printer.getOutput().contains("dsl"));
    }

    @Test
    public void shouldFailWithInvalidCliDslEvenWithExplicitFileExtension() {
        Path targetDir = workingDir.resolve("test");

        CitrusJBangMain main = createCitrusJBangMain(1);
        main.execute("init", "sample.citrus.it.xml",
                "--directory", targetDir.toString(),
                "--dsl", "cobol");

        Assertions.assertTrue(printer.getOutput().contains("Invalid value 'cobol'"));
        Assertions.assertTrue(printer.getOutput().contains("dsl"));
        Assertions.assertFalse(targetDir.resolve("sample.citrus.it.xml").toFile().exists());
    }

    @Test
    public void shouldFailWithInvalidConfiguredDsl() throws IOException {
        Path targetDir = workingDir.resolve("test");
        Path globalFile = configStore.file(ConfigScope.GLOBAL);
        Files.createDirectories(globalFile.getParent());
        Files.writeString(globalFile, "dsl=cobol\n");

        CitrusJBangMain main = createCitrusJBangMain(1);
        main.execute("init", "SampleTest",
                "--directory", targetDir.toString());

        Assertions.assertTrue(printer.getOutput().contains("Invalid value 'cobol'"));
        Assertions.assertTrue(printer.getOutput().contains(globalFile.toString()));
    }

    private void storeDsl(ConfigScope scope, String value) throws IOException {
        Properties properties = new Properties();
        properties.setProperty(ConfigKeys.DSL, value);
        configStore.store(scope, properties);
    }
}
