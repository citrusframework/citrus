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
import org.citrusframework.api.main.TestRunConfiguration;
import org.citrusframework.common.TestSourceHelper;
import org.citrusframework.junit.jupiter.CitrusExtension;
import org.citrusframework.junit.jupiter.JUnitJupiterEngine;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Isolated;
import org.junit.platform.engine.TestExecutionResult;
import org.junit.platform.launcher.TestExecutionListener;
import org.junit.platform.launcher.TestIdentifier;

import static org.junit.jupiter.api.Assertions.assertEquals;

@Isolated("Runs a nested JUnit engine on the shared Citrus instance")
class JUnitJupiterEngineSameNameTest {

    private static final String PASSING = "<echo message=\"Hello\"/>";
    private static final String FAILING = "<fail message=\"Expected to fail\"/>";

    @TempDir
    Path tempDir;

    /**
     * Other unit tests of this module publish a Citrus instance with a mocked context; the engine needs a real one.
     */
    @BeforeEach
    @AfterEach
    void resetState() {
        CitrusExtension.reset();
        JUnitCitrusTest.reset();
    }

    @Test
    void shouldRunAllFilesWithSameNameInDifferentFolders() throws IOException {
        // different outcomes prove that each file runs with its own content
        TestSource first = createTestFile("a", PASSING);
        TestSource second = createTestFile("b", FAILING);

        assertEquals(List.of("order.citrus.it: SUCCESSFUL", "order.citrus.it: FAILED"), run(true, first, second));
    }

    @Test
    void shouldRunSameFileOnce() throws IOException {
        TestSource source = createTestFile("a", PASSING);

        assertEquals(List.of("order.citrus.it: SUCCESSFUL"),
                run(true, source, TestSourceHelper.create(source.getFilePath())));
    }

    @Test
    void shouldNotRepeatFileOfPreviousRunWithoutReset() throws IOException {
        TestSource source = createTestFile("a", PASSING);

        run(false, source);
        assertEquals(List.of("order.citrus.it: SUCCESSFUL"),
                run(false, TestSourceHelper.create(source.getFilePath())));
    }

    @Test
    void shouldRunTestWithoutSource() throws IOException {
        JUnitCitrusTest.addTest("sourceless.fake", null);

        assertEquals(List.of("sourceless.fake: SUCCESSFUL", "order.citrus.it: SUCCESSFUL"),
                run(false, createTestFile("a", PASSING)));
    }

    private TestSource createTestFile(String folder, String action) throws IOException {
        Path file = Files.createDirectories(tempDir.resolve(folder)).resolve("order.citrus.it.xml");
        Files.writeString(file, """
                <test name="OrderTest" xmlns="http://citrusframework.org/schema/xml/testcase">
                  <actions>%s</actions>
                </test>
                """.formatted(action));
        return TestSourceHelper.create("file:" + file);
    }

    /**
     * Runs the test sources and returns display name and outcome of each executed test.
     */
    private static List<String> run(boolean reset, TestSource... sources) {
        TestRunConfiguration configuration = new TestRunConfiguration();
        configuration.setReset(reset);
        configuration.setTestSources(Arrays.asList(sources));

        List<String> results = new ArrayList<>();
        JUnitJupiterEngine engine = new JUnitJupiterEngine(configuration);
        engine.addTestListener(new TestExecutionListener() {
            @Override
            public void executionFinished(TestIdentifier identifier, TestExecutionResult result) {
                if (identifier.isTest()) {
                    results.add("%s: %s".formatted(identifier.getDisplayName(), result.getStatus()));
                }
            }
        });
        engine.run();
        return results;
    }
}
