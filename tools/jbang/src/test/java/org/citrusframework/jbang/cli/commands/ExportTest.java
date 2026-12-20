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
import java.util.List;

import org.citrusframework.jbang.cli.CitrusJBangMain;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

public class ExportTest extends CommandTest {

    @TempDir
    Path tempDir;

    @Test
    public void shouldCreateNewProjectWithYamlTest() throws IOException {
        Path sources = tempDir.resolve("sources");
        Files.createDirectories(sources);
        Path yaml = sources.resolve("my-http-test.yaml");
        Files.writeString(yaml, """
                # modules: citrus-http
                # deps: org.example:custom-lib:2.1.0
                name: my-http-test
                actions:
                  - echo:
                      message: Hello
                """);

        Path exportDir = tempDir.resolve("my-project");
        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("export", yaml.toString(),
                "--export-dir", exportDir.toString(),
                "--citrus-version", "4.5.0",
                "--gav", "org.example:citrus-tests:1.0-SNAPSHOT",
                "--name", "my-project",
                "--dep", "org.example:extra:3.0.0");

        Path pom = exportDir.resolve("pom.xml");
        Assertions.assertTrue(pom.toFile().exists(), "pom.xml should be created");
        String pomContent = Files.readString(pom);
        Assertions.assertTrue(pomContent.contains("<artifactId>citrus-bom</artifactId>"));
        Assertions.assertTrue(pomContent.contains("<version>4.5.0</version>"));
        Assertions.assertTrue(pomContent.contains("<artifactId>citrus-http</artifactId>"));
        Assertions.assertTrue(pomContent.contains("<artifactId>citrus-junit-jupiter</artifactId>"));
        Assertions.assertTrue(pomContent.contains("<artifactId>custom-lib</artifactId>"));
        Assertions.assertTrue(pomContent.contains("<artifactId>extra</artifactId>"));
        Assertions.assertTrue(pomContent.contains("<artifactId>maven-failsafe-plugin</artifactId>"));
        Assertions.assertTrue(pomContent.contains("<scope>test</scope>"));
        Assertions.assertTrue(pomContent.contains("<name>my-project</name>"));

        Path resource = exportDir.resolve("src/test/resources/org/example/tests/my-http-test.yaml");
        Assertions.assertTrue(resource.toFile().exists(), "YAML test should be placed in package resource folder");
        Assertions.assertEquals(Files.readString(yaml), Files.readString(resource));
        Assertions.assertTrue(exportDir.resolve("src/test/resources/citrus.properties").toFile().exists());
        Assertions.assertTrue(exportDir.resolve("src/test/resources/log4j2-test.xml").toFile().exists());

        Assertions.assertTrue(printer.getOutput().contains("Added to pom.xml:"));
        Assertions.assertTrue(printer.getOutput().contains("Test files placed:"));
        Assertions.assertTrue(printer.getOutput().contains("src/test/resources/org/example/tests/my-http-test.yaml"));
        Assertions.assertTrue(printer.getOutput().contains("citrus-bom"));
    }

    @Test
    public void shouldCreateNewProjectWithJavaTestAndSpringBootRuntime() throws IOException {
        Path source = tempDir.resolve("MyTestIT.java");
        Files.writeString(source, """
                import org.citrusframework.dsl.TestActionSupport;
                public class MyTestIT implements Runnable, TestActionSupport {
                }
                """);

        Path exportDir = tempDir.resolve("spring-project");
        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("export", source.toString(),
                "--export-dir", exportDir.toString(),
                "--package", "com.acme.tests",
                "--runtime", "spring-boot",
                "--gav", "com.acme:acme-tests:2.0.0",
                "--citrus-version", "4.5.0");

        Path javaFile = exportDir.resolve("src/test/java/com/acme/tests/MyTestIT.java");
        Assertions.assertTrue(javaFile.toFile().exists());
        String javaContent = Files.readString(javaFile);
        Assertions.assertTrue(javaContent.contains("package com.acme.tests;"));
        Assertions.assertTrue(javaContent.contains("public class MyTestIT"));

        String pomContent = Files.readString(exportDir.resolve("pom.xml"));
        Assertions.assertTrue(pomContent.contains("<groupId>com.acme</groupId>"));
        Assertions.assertTrue(pomContent.contains("<artifactId>acme-tests</artifactId>"));
        Assertions.assertTrue(pomContent.contains("<artifactId>citrus-spring-boot-starter-test</artifactId>"));
        Assertions.assertTrue(pomContent.contains("<artifactId>citrus-bom</artifactId>"));
    }

    @Test
    public void shouldPlaceAllSupportedTestTypesInCreateMode() throws IOException {
        Path sources = tempDir.resolve("mixed");
        Files.createDirectories(sources);
        Path xml = sources.resolve("sample-test.xml");
        Files.writeString(xml, """
                <!-- modules: citrus-xml -->
                <spring:beans xmlns:spring="http://www.springframework.org/schema/beans"/>
                """);
        Path groovy = sources.resolve("my-test.groovy");
        Files.writeString(groovy, "// modules: citrus-groovy\nname 'my-test'\n");
        Path feature = sources.resolve("my.feature");
        Files.writeString(feature, "Feature: sample\n");
        Path java = sources.resolve("SampleIT.java");
        Files.writeString(java, "public class SampleIT {}\n");

        Path exportDir = tempDir.resolve("all-types");
        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("export", xml.toString(), groovy.toString(), feature.toString(), java.toString(),
                "--export-dir", exportDir.toString(),
                "--package", "org.example.tests");

        Assertions.assertTrue(exportDir.resolve("src/test/resources/org/example/tests/sample-test.xml").toFile().exists());
        Assertions.assertTrue(exportDir.resolve("src/test/resources/org/example/tests/my-test.groovy").toFile().exists());
        Assertions.assertTrue(exportDir.resolve("src/test/resources/org/example/tests/my.feature").toFile().exists());
        Assertions.assertTrue(exportDir.resolve("src/test/java/org/example/tests/SampleIT.java").toFile().exists());

        String pomContent = Files.readString(exportDir.resolve("pom.xml"));
        Assertions.assertTrue(pomContent.contains("<artifactId>citrus-xml</artifactId>"));
        Assertions.assertTrue(pomContent.contains("<artifactId>citrus-groovy</artifactId>"));
        Assertions.assertTrue(pomContent.contains("<artifactId>citrus-cucumber</artifactId>"));
    }

    @Test
    public void shouldContributeToExistingProjectConservatively() throws IOException {
        Path exportDir = tempDir.resolve("existing-project");
        Path src = exportDir.resolve("src/test/java/com/acme/app");
        Files.createDirectories(src);
        Files.writeString(src.resolve("ExistingTest.java"), """
                package com.acme.app;
                public class ExistingTest {}
                """);
        Files.createDirectories(exportDir.resolve("src/test/resources"));
        Files.writeString(exportDir.resolve("src/test/resources/citrus.properties"), "existing=custom\n");
        Files.writeString(exportDir.resolve("src/test/resources/log4j2-test.xml"), "<Configuration>custom</Configuration>\n");

        String originalPom = """
                <?xml version="1.0" encoding="UTF-8"?>
                <project xmlns="http://maven.apache.org/POM/4.0.0">
                  <modelVersion>4.0.0</modelVersion>
                  <!-- keep this comment -->
                  <groupId>com.acme</groupId>
                  <artifactId>app</artifactId>
                  <version>1.0.0</version>
                  <properties>
                    <existing.property>keep</existing.property>
                    <citrus.version>4.0.0</citrus.version>
                  </properties>
                  <dependencies>
                    <dependency>
                      <groupId>org.citrusframework</groupId>
                      <artifactId>citrus-http</artifactId>
                      <version>4.0.0</version>
                      <scope>test</scope>
                    </dependency>
                  </dependencies>
                  <build>
                    <plugins>
                      <plugin>
                        <groupId>org.apache.maven.plugins</groupId>
                        <artifactId>maven-compiler-plugin</artifactId>
                        <version>3.11.0</version>
                      </plugin>
                    </plugins>
                  </build>
                </project>
                """;
        Files.writeString(exportDir.resolve("pom.xml"), originalPom);

        Path sourceYaml = tempDir.resolve("my-kafka-test.yaml");
        Files.writeString(sourceYaml, """
                # modules: citrus-http,citrus-kafka
                name: my-kafka-test
                actions:
                  - echo:
                      message: Hello
                """);
        Path sourceJava = tempDir.resolve("MyOrderIT.java");
        Files.writeString(sourceJava, "public class MyOrderIT {}\n");

        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("export", sourceYaml.toString(), sourceJava.toString(),
                "--export-dir", exportDir.toString(), "--citrus-version", "4.5.0");

        String mergedPom = Files.readString(exportDir.resolve("pom.xml"));
        Assertions.assertTrue(mergedPom.contains("<!-- keep this comment -->"));
        Assertions.assertTrue(mergedPom.contains("<existing.property>keep</existing.property>"));
        Assertions.assertTrue(mergedPom.contains("<citrus.version>4.0.0</citrus.version>"), "existing property must not be overwritten");
        Assertions.assertTrue(mergedPom.contains("<artifactId>maven-compiler-plugin</artifactId>"));
        Assertions.assertTrue(mergedPom.contains("<artifactId>citrus-bom</artifactId>"));
        Assertions.assertTrue(mergedPom.contains("<artifactId>maven-failsafe-plugin</artifactId>"));
        Assertions.assertTrue(mergedPom.contains("<artifactId>citrus-kafka</artifactId>"));
        Assertions.assertEquals(1, countOccurrences(mergedPom, "<artifactId>citrus-http</artifactId>"),
                "existing citrus-http dependency must not be duplicated");

        Assertions.assertTrue(exportDir.resolve("src/test/resources/com/acme/app/my-kafka-test.yaml").toFile().exists());
        Assertions.assertTrue(exportDir.resolve("src/test/java/com/acme/app/MyOrderIT.java").toFile().exists());
        Assertions.assertTrue(Files.readString(exportDir.resolve("src/test/java/com/acme/app/MyOrderIT.java"))
                .contains("package com.acme.app;"));
        Assertions.assertEquals("existing=custom\n", Files.readString(exportDir.resolve("src/test/resources/citrus.properties")));
        Assertions.assertEquals("<Configuration>custom</Configuration>\n", Files.readString(exportDir.resolve("src/test/resources/log4j2-test.xml")));

        Assertions.assertTrue(printer.getOutput().contains("Added to pom.xml:"));
        Assertions.assertTrue(printer.getOutput().contains("citrus-kafka"));
        Assertions.assertTrue(printer.getOutput().contains("Test files placed:"));
        Assertions.assertTrue(printer.getOutput().contains("src/test/resources/com/acme/app/my-kafka-test.yaml"));
    }

    @Test
    public void shouldLeavePomUnchangedWhenEverythingAlreadyPresent() throws IOException {
        Path exportDir = tempDir.resolve("complete-project");
        Files.createDirectories(exportDir);
        String completePom = """
                <?xml version="1.0" encoding="UTF-8"?>
                <project xmlns="http://maven.apache.org/POM/4.0.0">
                  <modelVersion>4.0.0</modelVersion>
                  <groupId>com.acme</groupId>
                  <artifactId>complete</artifactId>
                  <version>1.0.0</version>
                  <properties>
                    <citrus.version>4.5.0</citrus.version>
                  </properties>
                  <dependencyManagement>
                    <dependencies>
                      <dependency>
                        <groupId>org.citrusframework</groupId>
                        <artifactId>citrus-bom</artifactId>
                        <version>4.5.0</version>
                        <type>pom</type>
                        <scope>import</scope>
                      </dependency>
                    </dependencies>
                  </dependencyManagement>
                  <dependencies>
                    <dependency>
                      <groupId>org.citrusframework</groupId>
                      <artifactId>citrus-kafka</artifactId>
                      <scope>test</scope>
                    </dependency>
                    <dependency>
                      <groupId>org.citrusframework</groupId>
                      <artifactId>citrus-junit-jupiter</artifactId>
                      <scope>test</scope>
                    </dependency>
                    <dependency>
                      <groupId>org.junit.jupiter</groupId>
                      <artifactId>junit-jupiter</artifactId>
                      <version>6.1.3</version>
                      <scope>test</scope>
                    </dependency>
                    <dependency>
                      <groupId>org.citrusframework</groupId>
                      <artifactId>citrus-yaml</artifactId>
                      <scope>test</scope>
                    </dependency>
                  </dependencies>
                  <build>
                    <plugins>
                      <plugin>
                        <groupId>org.apache.maven.plugins</groupId>
                        <artifactId>maven-failsafe-plugin</artifactId>
                        <version>3.5.6</version>
                      </plugin>
                    </plugins>
                  </build>
                </project>
                """;
        Files.writeString(exportDir.resolve("pom.xml"), completePom);
        Path sourceYaml = tempDir.resolve("already.yaml");
        Files.writeString(sourceYaml, "# modules: citrus-kafka\nname: already\n");

        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("export", sourceYaml.toString(), "--export-dir", exportDir.toString(), "--citrus-version", "4.5.0");

        Assertions.assertEquals(completePom, Files.readString(exportDir.resolve("pom.xml")),
                "POM must not be rewritten when no changes are necessary");
        Assertions.assertTrue(printer.getOutput().contains("maven-failsafe-plugin"));
        Assertions.assertTrue(printer.getOutput().contains("skipped"));
    }

    @Test
    public void shouldPreviewChangesInDryRunWithoutWriting() throws IOException {
        Path source = tempDir.resolve("preview.yaml");
        Files.writeString(source, "# modules: citrus-http\nname: preview\n");
        Path exportDir = tempDir.resolve("dry-run-project");

        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("export", source.toString(), "--export-dir", exportDir.toString(), "--dry-run");

        Assertions.assertFalse(exportDir.toFile().exists(), "dry-run must not create export directory");
        Assertions.assertTrue(printer.getOutput().contains("pom.xml"));
        Assertions.assertTrue(printer.getOutput().contains("preview.yaml"));
    }

    @Test
    public void shouldCleanTargetDirectoryBeforeCreatingProject() throws IOException {
        Path exportDir = tempDir.resolve("clean-project");
        Files.createDirectories(exportDir);
        Files.writeString(exportDir.resolve("stale.txt"), "stale");
        Files.writeString(exportDir.resolve("pom.xml"), "<project/>");
        Path source = tempDir.resolve("clean-test.yaml");
        Files.writeString(source, "# modules: citrus-http\nname: clean-test\n");

        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("export", source.toString(), "--export-dir", exportDir.toString(), "--create", "--clean");

        Assertions.assertFalse(exportDir.resolve("stale.txt").toFile().exists(), "stale file should be removed");
        String pomContent = Files.readString(exportDir.resolve("pom.xml"));
        Assertions.assertTrue(pomContent.contains("<artifactId>citrus-bom</artifactId>"));
        Assertions.assertTrue(pomContent.contains("<artifactId>citrus-http</artifactId>"));
    }

    @Test
    public void shouldRejectCleanInContributeMode() throws IOException {
        Path exportDir = tempDir.resolve("no-clean-contribute");
        Files.createDirectories(exportDir);
        String originalPom = "<project><modelVersion>4.0.0</modelVersion></project>";
        Files.writeString(exportDir.resolve("pom.xml"), originalPom);
        Path source = tempDir.resolve("reject.yaml");
        Files.writeString(source, "# modules: citrus-http\nname: reject\n");

        CitrusJBangMain main = createCitrusJBangMain(1);
        main.execute("export", source.toString(), "--export-dir", exportDir.toString(), "--clean");

        Assertions.assertEquals(originalPom, Files.readString(exportDir.resolve("pom.xml")));
        Assertions.assertTrue(printer.getOutput().toLowerCase().contains("clean"));
    }

    @Test
    public void shouldRejectUnsupportedRuntime() throws IOException {
        Path source = tempDir.resolve("runtime.yaml");
        Files.writeString(source, "# modules: citrus-http\nname: runtime\n");
        Path exportDir = tempDir.resolve("invalid-runtime");

        CitrusJBangMain main = createCitrusJBangMain(1);
        main.execute("export", source.toString(), "--export-dir", exportDir.toString(), "--runtime", "unknown");

        Assertions.assertFalse(exportDir.toFile().exists());
        Assertions.assertTrue(printer.getOutput().toLowerCase().contains("runtime"));
    }

    @Test
    public void shouldAcceptDirectoryAsTestFiles() throws IOException {
        Path sourceDir = tempDir.resolve("export-sources");
        Files.createDirectories(sourceDir);
        Files.writeString(sourceDir.resolve("first-test.yaml"), "# modules: citrus-http\nname: first\n");
        Files.writeString(sourceDir.resolve("SecondIT.java"), "public class SecondIT {}\n");
        Path exportTarget = tempDir.resolve("directory-project");

        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("export", sourceDir.toString(), "--export-dir", exportTarget.toString(),
                "--package", "com.example.detected");

        Assertions.assertTrue(Files.exists(exportTarget.resolve("pom.xml")));
        Assertions.assertTrue(Files.exists(exportTarget.resolve("src/test/resources/com/example/detected/first-test.yaml")));
        Assertions.assertTrue(Files.exists(exportTarget.resolve("src/test/java/com/example/detected/SecondIT.java")));
        Assertions.assertTrue(printer.getOutput().contains("Test files placed:"));
    }

    @Test
    public void shouldFailWhenTestFileDoesNotExist() {
        Path exportTarget = tempDir.resolve("missing-source-project");
        CitrusJBangMain main = createCitrusJBangMain(1);
        main.execute("export", tempDir.resolve("missing.yaml").toString(),
                "--export-dir", exportTarget.toString());

        Assertions.assertFalse(exportTarget.toFile().exists());
        Assertions.assertTrue(printer.getOutput().contains("not found"));
    }

    private static int countOccurrences(String text, String value) {
        int count = 0;
        int index = 0;
        while ((index = text.indexOf(value, index)) >= 0) {
            count++;
            index += value.length();
        }
        return count;
    }
}
