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

package org.citrusframework.agent;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import org.citrusframework.CitrusContext;
import org.citrusframework.TestResult;
import org.citrusframework.agent.listener.AgentTestListener;
import org.citrusframework.api.main.TestRunConfiguration;
import org.citrusframework.base.DefaultTestCase;
import org.citrusframework.context.TestContext;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.exceptions.TestCaseFailedException;
import org.citrusframework.report.TestResults;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

public class RunJobTest {

    @TempDir
    private Path reportDirectory;

    private final AgentTestListener listener = new AgentTestListener();
    private int runs;

    @Test
    public void writesReportOfLatestRunWhenCitrusIsReset() throws IOException {
        listener.getTestFlowReporter().setReportDirectory(reportDirectory.toString());
        RunJob job = new RunJob(new FailingRunService(), new TestRunConfiguration(), listener);

        job.get();
        job.get();

        try (Stream<Path> files = Files.list(reportDirectory)) {
            List<String> reports = files.map(file -> file.getFileName().toString()).filter(file -> file.endsWith("-flow.json")).toList();
            Assertions.assertEquals(List.of("same-flow.json"), reports);
        }
        String report = Files.readString(reportDirectory.resolve("same-flow.json"));
        Assertions.assertTrue(report.contains("failure of run 2"), report);
    }

    @Test
    public void keepsReportsOfEarlierRunsWhenCitrusIsNotReset() throws IOException {
        listener.getTestFlowReporter().setReportDirectory(reportDirectory.toString());
        TestRunConfiguration configuration = new TestRunConfiguration();
        configuration.setReset(false);
        RunJob job = new RunJob(new FailingRunService(), configuration, listener);

        job.get();
        job.get();

        String report = Files.readString(reportDirectory.resolve("same-flow.json"));
        Assertions.assertTrue(report.contains("failure of run 1"), report);
        Assertions.assertTrue(listener.getJsonReport().contains("failure of run 2"));
    }

    /** Runs a test that fails, always with the same name. */
    private class FailingRunService extends RunService {
        @Override
        public void run(TestRunConfiguration configuration) {
            String message = "failure of run " + ++runs;
            TestContext context = CitrusContext.create().createTestContext();
            context.getTestListeners().addTestListener(listener);
            context.getTestActionListeners().addTestActionListener(listener);
            DefaultTestCase test = new DefaultTestCase();
            test.setName("same");
            test.addTestAction(actionContext -> {
                throw new CitrusRuntimeException(message);
            });
            try {
                test.execute(context);
            } catch (TestCaseFailedException e) {
                // fails on purpose
            }
            test.finish(context);

            TestResult result = test.getTestResult();
            TestResults results = new TestResults();
            results.addResult(result);
            listener.generate(results);
        }
    }
}
