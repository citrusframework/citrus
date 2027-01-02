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

package org.citrusframework.junit;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.citrusframework.TestCase;
import org.citrusframework.annotations.CitrusTest;
import org.citrusframework.base.report.TestFlowReportLocation;
import org.citrusframework.context.TestContext;
import org.citrusframework.junit.spring.JUnit4CitrusSpringSupport;
import org.citrusframework.report.AbstractTestListener;
import org.citrusframework.report.TestReporters;
import org.citrusframework.spring.config.CitrusSpringConfig;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.JUnitCore;
import org.springframework.test.context.ContextConfiguration;

import static org.citrusframework.actions.FailAction.Builder.fail;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Each run of a test keeps its own flow report when the test runs again in the same JVM.
 */
public class FlowReportPerInvocationTest {

    private static final String REPORT_DIRECTORY_PROPERTY = "citrus.report.directory";

    /** The report path that each failed test run has printed, by the message of its failure */
    private static final Map<String, String> PRINTED = new ConcurrentHashMap<>();

    private static final AbstractTestListener RECORDER = new AbstractTestListener() {
        @Override
        public void onTestFailure(TestCase test, Throwable cause) {
            Arrays.stream(cause.getSuppressed())
                    .map(Throwable::getMessage)
                    .filter(message -> message.startsWith(TestFlowReportLocation.MESSAGE_PREFIX))
                    .forEach(message -> PRINTED.put(cause.getMessage(), message.substring(TestFlowReportLocation.MESSAGE_PREFIX.length())));
        }
    };

    private static int runs;

    private static TestReporters reporters;

    @Rule
    public final TemporaryFolder reportDirectory = new TemporaryFolder();

    @Test
    public void shouldWriteReportOfEachRunToPrintedFile() throws IOException {
        runs = 0;
        PRINTED.clear();
        String previous = System.getProperty(REPORT_DIRECTORY_PROPERTY);
        System.setProperty(REPORT_DIRECTORY_PROPERTY, reportDirectory.getRoot().getPath());
        try {
            JUnitCore.runClasses(FailingSample.class);
            JUnitCore.runClasses(FailingSample.class);
            // JUnit 4 has no event for the end of all tests, the reports are written when the JVM ends
            reporters.onFinishSuccess();
        } finally {
            if (previous == null) {
                System.clearProperty(REPORT_DIRECTORY_PROPERTY);
            } else {
                System.setProperty(REPORT_DIRECTORY_PROPERTY, previous);
            }
        }

        assertEquals(Set.of("run 1", "run 2"), PRINTED.keySet());
        assertEquals(PRINTED.toString(), 2, Set.copyOf(PRINTED.values()).size());
        for (Map.Entry<String, String> failure : PRINTED.entrySet()) {
            String report = Files.readString(Path.of(failure.getValue()));
            assertTrue(report, report.contains(failure.getKey()));
        }
    }

    @ContextConfiguration(classes = CitrusSpringConfig.class)
    public static class FailingSample extends JUnit4CitrusSpringSupport {
        @Override
        protected TestContext prepareTestContext(TestContext testContext) {
            if (!testContext.getTestListeners().getTestListeners().contains(RECORDER)) {
                testContext.getTestListeners().addTestListener(RECORDER);
            }
            reporters = testContext.getTestListeners().getTestListeners().stream()
                    .filter(TestReporters.class::isInstance)
                    .map(TestReporters.class::cast)
                    .findFirst().orElseThrow();
            return testContext;
        }

        @Test
        @CitrusTest
        public void failing() {
            run(fail("run " + ++runs));
        }
    }
}
