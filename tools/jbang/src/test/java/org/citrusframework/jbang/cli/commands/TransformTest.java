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

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;

import org.citrusframework.jbang.cli.CitrusJBangMain;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

public class TransformTest extends CommandTest {

    @TempDir
    Path tempDir;

    private static final String XML_TEST = """
            <test xmlns="http://citrusframework.org/schema/xml/testcase" name="EchoTest" author="Citrus" status="FINAL">
              <description>Echo sample</description>
              <variables>
                <variable name="greeting" value="Hello"/>
              </variables>
              <actions>
                <create-variables>
                  <variable name="name" value="Citrus"/>
                </create-variables>
                <echo message="Hello from Citrus!"/>
                <sleep milliseconds="100"/>
              </actions>
            </test>
            """;

    private static final String YAML_TEST = """
            name: EchoTest
            author: Citrus
            status: FINAL
            description: Echo sample
            variables:
              - name: greeting
                value: Hello
            actions:
              - createVariables:
                  variables:
                    - name: name
                      value: Citrus
              - echo:
                  message: Hello from Citrus!
              - sleep:
                  milliseconds: 100
            """;

    @Test
    public void shouldPrintYamlToStdoutForSingleFile() throws IOException {
        Path source = tempDir.resolve("echo-test.xml");
        Files.writeString(source, XML_TEST);

        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("transform", "--to", "yaml", source.toString());

        String output = printer.getOutput();
        Assertions.assertTrue(output.contains("name: EchoTest"));
        Assertions.assertTrue(output.contains("message: Hello from Citrus!"));
        Assertions.assertTrue(output.contains("- echo:"));
        Assertions.assertFalse(tempDir.resolve("echo-test.yaml").toFile().exists(),
                "single file conversion without --output should not write a file");
    }

    @Test
    public void shouldWriteXmlToOutputFile() throws IOException {
        Path source = tempDir.resolve("echo-test.yaml");
        Files.writeString(source, YAML_TEST);
        Path output = tempDir.resolve("converted.xml");

        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("transform", "--to", "xml", "--output", output.toString(), source.toString());

        Assertions.assertTrue(output.toFile().exists());
        String xml = Files.readString(output);
        Assertions.assertTrue(xml.contains("<test"));
        Assertions.assertTrue(xml.contains("xmlns=\"http://citrusframework.org/schema/xml/testcase\""));
        Assertions.assertTrue(xml.contains("name=\"EchoTest\""));
        Assertions.assertTrue(xml.contains("<echo message=\"Hello from Citrus!\"/>"));
        Assertions.assertTrue(xml.contains("<variable name=\"name\" value=\"Citrus\"/>"));
        Assertions.assertTrue(printer.getOutput().contains("Converted"));
    }

    @Test
    public void shouldWriteConvertedFilesNextToSourcesForDirectory() throws IOException {
        Path sources = tempDir.resolve("tests");
        Files.createDirectories(sources);
        Files.writeString(sources.resolve("first.xml"), XML_TEST.replace("EchoTest", "FirstTest"));
        Files.writeString(sources.resolve("second.xml"), XML_TEST.replace("EchoTest", "SecondTest"));

        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("transform", "--to", "yaml", sources.toString());

        Assertions.assertTrue(sources.resolve("first.yaml").toFile().exists());
        Assertions.assertTrue(sources.resolve("second.yaml").toFile().exists());
        Assertions.assertTrue(Files.readString(sources.resolve("first.yaml")).contains("name: FirstTest"));
        Assertions.assertTrue(Files.readString(sources.resolve("second.yaml")).contains("name: SecondTest"));
    }

    @Test
    public void shouldRequireOverwriteForExistingOutput() throws IOException {
        Path source = tempDir.resolve("echo-test.yaml");
        Files.writeString(source, YAML_TEST);
        Path output = tempDir.resolve("converted.xml");
        Files.writeString(output, "existing");

        CitrusJBangMain failing = createCitrusJBangMain(1);
        failing.execute("transform", "--to", "xml", "--output", output.toString(), source.toString());
        Assertions.assertTrue(printer.getOutput().contains("already exists"));
        Assertions.assertEquals("existing", Files.readString(output));

        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("transform", "--to", "xml", "--output", output.toString(), "--overwrite", source.toString());
        Assertions.assertTrue(Files.readString(output).contains("<test"));
    }

    @Test
    public void shouldPreviewWithoutWritingOnDryRun() throws IOException {
        Path source = tempDir.resolve("echo-test.xml");
        Files.writeString(source, XML_TEST);
        Path output = tempDir.resolve("preview.yaml");

        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("transform", "--to", "yaml", "--output", output.toString(), "--dry-run", source.toString());

        Assertions.assertFalse(output.toFile().exists(), "dry run must not write files");
        Assertions.assertTrue(printer.getOutput().contains("echo-test.xml -> "));
        Assertions.assertTrue(printer.getOutput().contains("message: Hello from Citrus!"));
    }

    @Test
    public void shouldGenerateJavaDslTest() throws IOException {
        Path source = tempDir.resolve("echo-test.xml");
        Files.writeString(source, XML_TEST);
        Path output = tempDir.resolve("EchoTestIT.java");

        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("transform", "--to", "java", "--output", output.toString(), source.toString());

        String java = Files.readString(output);
        Assertions.assertTrue(java.contains("@CitrusSupport"));
        Assertions.assertTrue(java.contains("public class EchoTestIT implements TestActionSupport"));
        Assertions.assertTrue(java.contains("@Test"));
        Assertions.assertTrue(java.contains("@CitrusTest"));
        Assertions.assertTrue(java.contains("@CitrusResource TestActionRunner runner"));
        Assertions.assertTrue(java.contains("runner.run(createVariable(\"greeting\", \"Hello\"));"));
        Assertions.assertTrue(java.contains("runner.run(createVariables().variable(\"name\", \"Citrus\"));"));
        Assertions.assertTrue(java.contains("runner.run(echo(\"Hello from Citrus!\"));"));
        Assertions.assertTrue(java.contains("runner.run(sleep().milliseconds(100));"));
    }

    @Test
    public void shouldCompileGeneratedJavaTest() throws IOException {
        Path source = tempDir.resolve("echo-test.xml");
        Files.writeString(source, XML_TEST);
        Path output = tempDir.resolve("EchoTestIT.java");

        CitrusJBangMain main = createCitrusJBangMain();
        main.execute("transform", "--to", "java", "--output", output.toString(), source.toString());

        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        Assertions.assertNotNull(compiler, "test must run on a JDK");
        ByteArrayOutputStream compilerErrors = new ByteArrayOutputStream();
        int exitCode = compiler.run(null, null, new PrintStream(compilerErrors), "-classpath",
                System.getProperty("java.class.path"), output.toString());
        Assertions.assertEquals(0, exitCode, compilerErrors.toString());
    }

    @Test
    public void shouldRejectUnsupportedTargetDsl() throws IOException {
        Path source = tempDir.resolve("echo-test.xml");
        Files.writeString(source, XML_TEST);

        CitrusJBangMain failing = createCitrusJBangMain(1);
        failing.execute("transform", "--to", "groovy", source.toString());
        Assertions.assertTrue(printer.getOutput().contains("Unsupported target DSL"));
    }
}
