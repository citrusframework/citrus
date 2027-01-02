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

package org.citrusframework.junit.jupiter.main;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.citrusframework.TestSource;
import org.citrusframework.api.common.TestLoader;
import org.citrusframework.api.main.TestRunConfiguration;
import org.citrusframework.junit.jupiter.CitrusExtension;
import org.citrusframework.junit.jupiter.JUnitJupiterEngine;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Isolated;
import org.junit.platform.engine.TestExecutionResult;
import org.junit.platform.launcher.TestExecutionListener;
import org.junit.platform.launcher.TestIdentifier;

@Isolated("Runs a nested JUnit engine on the shared Citrus instance")
class JUnitJupiterEngineDirectoryTest {

    @TempDir
    Path tempDir;

    @BeforeEach
    @AfterEach
    void resetCitrus() {
        CitrusExtension.reset();
        JUnitCitrusTest.reset();
    }

    @Test
    void shouldRunFilesOfAllDirectories() throws IOException {
        createTest("orders/create-order.xml");
        createTest("customers/create-customer.xml");

        assertSuccessfulTests(run(true, directory("orders"), directory("customers")),
                "create-order", "create-customer");
    }

    @Test
    void shouldRunDirectoryMixedWithSingleFile() throws IOException {
        createTest("orders/create-order.xml");
        createTest("single.xml");

        assertSuccessfulTests(run(true, directory("orders"), file("single")),
                "create-order", "single");
    }

    @Test
    void shouldRunFilesOfNestedDirectory() throws IOException {
        createTest("orders/create-order.xml");
        createTest("orders/returns/return-order.xml");

        assertSuccessfulTests(run(true, directory("orders")),
                "create-order", "return-order");
    }

    @Test
    void shouldRunFilesOfClasspathDirectory() {
        TestSource directory = new TestSource("directory", "actions", "classpath:org/citrusframework/xml/actions");

        assertSuccessfulTests(run(true, directory),
                "create-variables.citrus.it", "echo.citrus.it", "sleep.citrus.it");
    }

    @Test
    void shouldRemoveSourcesOfPreviousRunOnReset() throws IOException {
        createTest("orders/create-order.xml");
        createTest("previous.xml");
        JUnitCitrusTest.addTest("previous", file("previous"));

        assertSuccessfulTests(run(true, directory("orders")), "create-order");
    }

    @Test
    void shouldKeepSourcesOfPreviousRunWithoutReset() throws IOException {
        createTest("orders/create-order.xml");
        createTest("previous.xml");
        JUnitCitrusTest.addTest("previous", file("previous"));

        assertSuccessfulTests(run(false, directory("orders")), "previous", "create-order");
    }

    private void createTest(String path) throws IOException {
        Path file = tempDir.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, """
                <test name="DirectoryTest" xmlns="http://citrusframework.org/schema/xml/testcase">
                  <actions>
                    <echo message="Hello"/>
                  </actions>
                </test>
                """);
    }

    private TestSource directory(String name) {
        return new TestSource("directory", name, tempDir.resolve(name).toString());
    }

    private TestSource file(String name) {
        return new TestSource(TestLoader.XML, name, tempDir.resolve(name + ".xml").toString());
    }

    private static List<String> run(boolean reset, TestSource... sources) {
        TestRunConfiguration configuration = new TestRunConfiguration();
        configuration.setReset(reset);
        configuration.setTestSources(Arrays.asList(sources));

        List<String> successful = new ArrayList<>();
        new JUnitJupiterEngine(configuration)
                .addTestListener(new TestExecutionListener() {
                    @Override
                    public void executionFinished(TestIdentifier test, TestExecutionResult result) {
                        if (test.isTest() && result.getStatus() == TestExecutionResult.Status.SUCCESSFUL) {
                            successful.add(test.getDisplayName());
                        }
                    }
                })
                .run();
        return successful;
    }

    /**
     * The order of files in a directory depends on the file system.
     */
    private static void assertSuccessfulTests(List<String> actual, String... expected) {
        Assertions.assertEquals(Arrays.stream(expected).sorted().toList(), actual.stream().sorted().toList());
    }
}
