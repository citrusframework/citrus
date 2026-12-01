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

package org.citrusframework.base.report;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.Writer;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import org.citrusframework.TestAction;
import org.citrusframework.TestActionResult;
import org.citrusframework.TestCase;
import org.citrusframework.TestResult;
import org.citrusframework.api.common.ShutdownPhase;
import org.citrusframework.container.AbstractIteratingActionContainer;
import org.citrusframework.api.container.TestActionContainer;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.context.TestContext;
import org.citrusframework.report.AbstractTestReporter;
import org.citrusframework.report.TestActionContainerListener;
import org.citrusframework.report.TestActionListener;
import org.citrusframework.report.TestListener;
import org.citrusframework.report.TestResults;
import org.citrusframework.util.TestUtils;
import org.citrusframework.util.json.JsonNodeStringBuilder;
import org.citrusframework.util.json.JsonStringBuilder;
import org.citrusframework.message.MessageAwareTestAction;
import org.citrusframework.message.MessagePayloadUtils;
import org.citrusframework.util.yaml.YamlNodeStringBuilder;
import org.citrusframework.util.yaml.YamlStringBuilder;

/**
 * Reporter generates a detailed report of executed tests by capturing its test action execution.
 * Each executed test action is provided with an action path that can be used to identify the test action within the test.
 * Test action containers report their nested test actions and iterating test containers report on the individual iterations executed.
 * Failed test actions hold failure cause information.
 * Test actions that exchange messages with send or receive operations provide message content information.
 * The result is a graph of executed test actions that represents the test flow.
 * Graphical designers may use this test flow graph to visualize the test result in detail.
 * <p>
 * The reporter is shared by all tests, which may run concurrently. Each test case run records into its own report entry,
 * so concurrent runs of tests with the same name do not mix their actions. The report holds one entry per test name:
 * the entry of the run that started or completed most recently.
 */
public class TestFlowReporter extends AbstractTestReporter implements TestListener, TestActionListener, TestActionContainerListener, ShutdownPhase {

    private final TestFlowReport flowReport = new TestFlowReport();

    /** Report entry of each test case run that has started and not yet ended */
    private final Map<String, ReportEntry> runs = Collections.synchronizedMap(new WeakHashMap<>());

    private final Set<String> finalActionsTests = ConcurrentHashMap.newKeySet();

    private enum TestPhase { BEFORE_TEST, AFTER_TEST }

    private final ConcurrentHashMap<String, TestPhase> lifecycleState = new ConcurrentHashMap<>();

    private final boolean enabled = TestFlowReporterSettings.isReportEnabled();

    @Override
    protected void generate(TestResults testResults) {
        testResults.doWithResults(result -> flowReport.get(result.getTestName())
                .ifPresent(reportEntry -> reportEntry.setResult(result)));

        if (enabled && !flowReport.getEntries().isEmpty()
                && (TestFlowReporterSettings.isJsonReport() || TestFlowReporterSettings.isYamlReport())) {
            File targetDirectory = new File(getReportDirectory());
            if (!targetDirectory.exists()) {
                if (!targetDirectory.mkdirs()) {
                    throw new CitrusRuntimeException("Unable to create report output directory: " + getReportDirectory());
                }
            }

            String reportFileSuffix = TestFlowReporterSettings.isHistoryEnabled()
                    ? createReportFileSuffix(targetDirectory, flowReport.getEntries().stream().map(reportEntry -> reportEntry.getName()).toList(), Instant.now().getEpochSecond())
                    : "";

            flowReport.getEntries()
                .forEach(reportEntry -> {
                    if (TestFlowReporterSettings.isJsonReport()) {
                        String jsonContent = MessagePayloadUtils.prettyPrintJson(reportEntry.toJson());
                        writeTestFlowReport(targetDirectory, "%s-flow%s.json".formatted(reportEntry.getName(), reportFileSuffix), jsonContent);
                        if (!reportFileSuffix.isEmpty()) {
                            writeTestFlowReport(targetDirectory, "%s-flow.json".formatted(reportEntry.getName()), jsonContent);
                        }
                    }

                    if (TestFlowReporterSettings.isYamlReport()) {
                        String yamlContent = reportEntry.toYaml();
                        writeTestFlowReport(targetDirectory, "%s-flow%s.yaml".formatted(reportEntry.getName(), reportFileSuffix), yamlContent);
                        if (!reportFileSuffix.isEmpty()) {
                            writeTestFlowReport(targetDirectory, "%s-flow.yaml".formatted(reportEntry.getName()), yamlContent);
                        }
                    }
                });
        }
    }

    /**
     * Create a unique file name suffix for the current report generation. The suffix contains a timestamp
     * and gets a numeric suffix when report files with the timestamp already exist.
     */
    String createReportFileSuffix(File targetDirectory, List<String> reportNames, long timestamp) {
        for (int attempt = 0; attempt < 100; attempt++) {
            String suffix = attempt == 0 ? "-%d".formatted(timestamp) : "-%d-%d".formatted(timestamp, attempt);

            if (!reportFilesExist(targetDirectory, reportNames, suffix)) {
                return suffix;
            }
        }

        throw new CitrusRuntimeException("Unable to determine unique flow report file names for report directory: " + targetDirectory);
    }

    private boolean reportFilesExist(File targetDirectory, List<String> reportNames, String suffix) {
        return reportNames.stream()
                .anyMatch(reportName -> {
                    if (TestFlowReporterSettings.isJsonReport() && new File(targetDirectory, "%s-flow%s.json".formatted(reportName, suffix)).exists()) {
                        return true;
                    }

                    return TestFlowReporterSettings.isYamlReport() && new File(targetDirectory, "%s-flow%s.yaml".formatted(reportName, suffix)).exists();
                });
    }

    private void writeTestFlowReport(File targetDirectory, String fileName, String content) {
        try (Writer fileWriter = new FileWriter(new File(targetDirectory, fileName))) {
            fileWriter.append(content);
            fileWriter.flush();
            logger.debug("Generated test report: {}{}{}", targetDirectory, File.separator, fileName);
        } catch (IOException e) {
            logger.error("Failed to create test report", e);
        }
    }

    @Override
    public void onTestActionStart(TestCase test, TestAction testAction) {
    }

    @Override
    public void onTestActionFinish(TestCase test, TestAction testAction) {
        recordTestAction(test, testAction, null);
    }

    @Override
    public void onTestActionFailed(TestCase test, TestAction testAction, Throwable cause) {
        recordTestAction(test, testAction, Optional.ofNullable(cause.getMessage()).orElse(""));
    }

    private void recordTestAction(TestCase test, TestAction testAction, String error) {
        boolean finalAction = finalActionsTests.contains(TestUtils.getTestId(test));
        ReportEntry reportEntry = getReportEntry(TestUtils.getTestId(test));
        if (reportEntry == null) {
            return;
        }
        String actionPath = finalAction
                ? "finally.%d.%s".formatted(reportEntry.getFinalActions().size(), testAction.getName())
                : getActionPath(test, testAction);
        TestActionResult tar = new TestActionResult(testAction.getName(), actionPath);

        if (testAction instanceof MessageAwareTestAction messageAware) {
            messageAware.getMessage().ifPresent(tar::setMessage);
        }

        if (error != null) {
            tar.setError(error);
        }

        if (finalAction) {
            reportEntry.addFinalAction(tar);
        } else {
            reportEntry.addAction(tar);
        }

        if (testAction instanceof TestActionContainer actionContainer) {
            addNestedTestActions(actionPath, actionContainer, tar);
        }
    }

    private void addNestedTestActions(String actionPath, TestActionContainer container, TestActionResult tar) {
        if (container instanceof AbstractIteratingActionContainer iteratingActionContainer) {
            int iterations = iteratingActionContainer.getIterations();
            int actionsSize = iteratingActionContainer.getActions().size();
            for (int iteration = 0; iteration < iterations; iteration++) {
                TestActionResult iterationResult = new TestActionResult(String.valueOf(iteration), actionPath);

                List<TestAction> executed = container.getExecutedActions();
                for (int i = iteration * actionsSize; i < executed.size()
                        && i < ((iteration + 1) * actionsSize); i++) {
                    TestAction action = executed.get(i);
                    String nestedActionPath;
                    if (iteration == 0) {
                        nestedActionPath = actionPath + "." + getActionPath(container, action);
                    } else {
                        nestedActionPath = actionPath + "." + getActionPath(container, action, iteration * actionsSize);
                    }

                    TestActionResult nested = new TestActionResult(action.getName(), nestedActionPath);
                    if (action instanceof MessageAwareTestAction messageAware) {
                        messageAware.getMessage().ifPresent(nested::setMessage);
                    }
                    iterationResult.addAction(nested);
                    if (action instanceof TestActionContainer actionContainer) {
                        addNestedTestActions(nestedActionPath, actionContainer, nested);
                    }
                }

                tar.addIteration(iterationResult);
            }
        } else {
            List<TestAction> executed = container.getExecutedActions();
            for (TestAction action : executed) {
                TestActionResult nested = new TestActionResult(action.getName(), actionPath + "." + getActionPath(container, action));
                if (action instanceof MessageAwareTestAction messageAware) {
                    messageAware.getMessage().ifPresent(nested::setMessage);
                }
                tar.addAction(nested);
                if (action instanceof TestActionContainer actionContainer) {
                    addNestedTestActions(actionPath + "." + getActionPath(container, action), actionContainer, nested);
                }
            }
        }
    }

    @Override
    public void onTestActionSkipped(TestCase test, TestAction testAction) {
    }

    @Override
    public void onFinalActionsStart(TestCase test) {
        finalActionsTests.add(TestUtils.getTestId(test));
    }

    @Override
    public void onFinalActionsEnd(TestCase test) {
        finalActionsTests.remove(TestUtils.getTestId(test));
    }

    @Override
    public void onBeforeTestStart(TestCase test) {
        lifecycleState.put(TestUtils.getTestId(test), TestPhase.BEFORE_TEST);
        ReportEntry reportEntry = new ReportEntry(test.getName());
        runs.put(TestUtils.getTestId(test), reportEntry);
    }

    @Override
    public void onBeforeTestEnd(TestCase test) {
        lifecycleState.remove(TestUtils.getTestId(test));
    }

    @Override
    public void onAfterTestStart(TestCase test) {
        lifecycleState.put(TestUtils.getTestId(test), TestPhase.AFTER_TEST);
    }

    @Override
    public void onAfterTestEnd(TestCase test) {
        lifecycleState.remove(TestUtils.getTestId(test));
    }

    @Override
    public void onNestedActionSuccess(TestActionContainer container, TestAction action, TestContext context) {
        recordNestedAction(action, null, context);
    }

    @Override
    public void onNestedActionFailed(TestActionContainer container, TestAction action, TestContext context, Throwable cause) {
        recordNestedAction(action, Optional.ofNullable(cause.getMessage()).orElse(""), context);
    }

    private void recordNestedAction(TestAction action, String error, TestContext context) {
        TestPhase phase = lifecycleState.get(TestUtils.getTestId(context));
        if (phase == null) {
            return;
        }

        ReportEntry reportEntry = getReportEntry(TestUtils.getTestId(context));
        if (reportEntry == null) {
            return;
        }
        List<TestActionResult> targetList = phase == TestPhase.BEFORE_TEST
                ? reportEntry.getBeforeTestActions()
                : reportEntry.getAfterTestActions();

        String prefix = phase == TestPhase.BEFORE_TEST ? "beforeTest" : "afterTest";
        String actionPath = "%s.%d.%s".formatted(prefix, targetList.size(), action.getName());
        TestActionResult tar = new TestActionResult(action.getName(), actionPath);

        if (action instanceof MessageAwareTestAction messageAware) {
            messageAware.getMessage().ifPresent(tar::setMessage);
        }

        if (error != null) {
            tar.setError(error);
        }

        targetList.add(tar);
    }

    /**
     * Get the report entry of the given test case run. The entry is added to the report when no entry with the test name exists yet.
     * Falls back to the entry with the test name for tests that did not report a test start.
     */
    private ReportEntry getReportEntry(String testId) {
        return runs.get(testId);
    }

    private void completeReportEntry(TestCase test) {
        if (test.getTestResult() != null) {
            ReportEntry reportEntry = getReportEntry(TestUtils.getTestId(test));
            if (reportEntry != null) {
                reportEntry.setResult(test.getTestResult());
                flowReport.add(test.getName(), reportEntry);
            }
        }
    }

    private static String getActionPath(TestActionContainer container, TestAction testAction) {
        return "actions.%d.%s".formatted(container.getActionIndex(testAction), testAction.getName());
    }

    private static String getActionPath(TestActionContainer container, TestAction testAction, int iterationIndex) {
        return "actions.%d.%s".formatted(container.getActionIndex(testAction) % iterationIndex, testAction.getName());
    }

    @Override
    public void onTestStart(TestCase test) {
        ReportEntry reportEntry = runs.get(TestUtils.getTestId(test));
        if (reportEntry == null) {
            reportEntry = new ReportEntry(test.getName());
            runs.put(TestUtils.getTestId(test), reportEntry);
        }
        flowReport.add(test.getName(), reportEntry);
    }

    @Override
    public void onTestSuccess(TestCase test) {
        completeReportEntry(test);
    }

    @Override
    public void onTestFailure(TestCase test, Throwable cause) {
        completeReportEntry(test);
    }

    @Override
    public void onTestEnd(TestCase test) {
        runs.remove(TestUtils.getTestId(test));
        finalActionsTests.remove(TestUtils.getTestId(test));
    }

    @Override
    public void onTestSkipped(TestCase test) {
    }

    public String getJsonReport() {
        return MessagePayloadUtils.prettyPrintJson(flowReport.toJson());
    }

    public String getYamlReport() {
        return flowReport.toYaml();
    }

    TestFlowReport getFlowReport() {
        return flowReport;
    }

    @Override
    public void destroy() {
        clear();
    }

    public void clear() {
        flowReport.clear();
        runs.clear();
        finalActionsTests.clear();
        lifecycleState.clear();
    }

    public static class TestFlowReport {

        private final Map<String, ReportEntry> entries = new ConcurrentHashMap<>();

        public void add(String name, ReportEntry entry) {
            entries.put(name, entry);
        }

        public Optional<ReportEntry> get(String name) {
            return Optional.ofNullable(entries.get(name));
        }

        public ReportEntry getOrCreateNew(String name) {
            return entries.computeIfAbsent(name, ReportEntry::new);
        }

        /**
         * Replace the report entry with the given name by a new empty entry.
         * @deprecated no longer used by the reporter, which creates a new report entry for each test run on test start.
         */
        @Deprecated(since = "5.3.0")
        public void reset(String name) {
            entries.put(name, new ReportEntry(name));
        }

        public List<ReportEntry> getEntries() {
            return new ArrayList<>(entries.values());
        }

        public String toJson() {
            JsonNodeStringBuilder builder = new JsonStringBuilder().withArray();

            entries.values()
                    .stream()
                    .map(ReportEntry::toJson)
                    .forEach(builder::append);

            return builder.closeArray().toString();
        }

        public String toYaml() {
            YamlNodeStringBuilder builder = new YamlStringBuilder(2).withArray();

            entries.values()
                    .stream()
                    .map(ReportEntry::toYaml)
                    .forEach(builder::append);

           return builder.closeArray().toString();
        }

        public void clear() {
            entries.clear();
        }
    }

    /**
     * Report entry of a single test run. Its action lists are safe to use from several threads.
     */
    public static class ReportEntry {
        private final String name;
        private volatile TestResult result;
        private final List<TestActionResult> beforeTestActions = Collections.synchronizedList(new ArrayList<>());
        private final List<TestActionResult> actions = Collections.synchronizedList(new ArrayList<>());
        private final List<TestActionResult> finalActions = Collections.synchronizedList(new ArrayList<>());
        private final List<TestActionResult> afterTestActions = Collections.synchronizedList(new ArrayList<>());

        public ReportEntry(String name) {
            this.name = name;
        }

        public String getName() {
            return name;
        }

        public TestResult getResult() {
            return result;
        }

        public void setResult(TestResult result) {
            this.result = result;
        }

        public List<TestActionResult> getActions() {
            return actions;
        }

        public void addAction(TestActionResult action) {
            this.actions.add(action);
        }

        public List<TestActionResult> getFinalActions() {
            return finalActions;
        }

        public void addFinalAction(TestActionResult action) {
            this.finalActions.add(action);
        }

        public List<TestActionResult> getBeforeTestActions() {
            return beforeTestActions;
        }

        public List<TestActionResult> getAfterTestActions() {
            return afterTestActions;
        }

        public String toJson() {
            List<TestActionResult> beforeTestActions = List.copyOf(this.beforeTestActions);
            List<TestActionResult> actions = List.copyOf(this.actions);
            List<TestActionResult> finalActions = List.copyOf(this.finalActions);
            List<TestActionResult> afterTestActions = List.copyOf(this.afterTestActions);
            var builder = new JsonStringBuilder()
                .withObject()
                    .withProperty("name", name)
                    .withProperty("result").append(Optional.ofNullable(result).map(TestResult::toJson).orElse("{}"));

            if (!beforeTestActions.isEmpty()) {
                builder.withProperty("beforeTest")
                        .withArray()
                            .append(beforeTestActions.stream().map(TestActionResult::toJson).collect(Collectors.joining(",")))
                        .closeArray();
            }

            builder.withProperty("actions")
                        .withArray()
                            .append(actions.stream().map(TestActionResult::toJson).collect(Collectors.joining(",")))
                        .closeArray();

            if (!finalActions.isEmpty()) {
                builder.withProperty("finally")
                        .withArray()
                            .append(finalActions.stream().map(TestActionResult::toJson).collect(Collectors.joining(",")))
                        .closeArray();
            }

            if (!afterTestActions.isEmpty()) {
                builder.withProperty("afterTest")
                        .withArray()
                            .append(afterTestActions.stream().map(TestActionResult::toJson).collect(Collectors.joining(",")))
                        .closeArray();
            }

            return builder.closeObject().toString();
        }

        public String toYaml() {
            List<TestActionResult> beforeTestActions = List.copyOf(this.beforeTestActions);
            List<TestActionResult> actions = List.copyOf(this.actions);
            List<TestActionResult> finalActions = List.copyOf(this.finalActions);
            List<TestActionResult> afterTestActions = List.copyOf(this.afterTestActions);
            var builder = new YamlStringBuilder()
                .withProperty("name", name)
                .withObject("result").append(Optional.ofNullable(result).map(TestResult::toYaml).orElse("{}")).closeObject();

            if (!beforeTestActions.isEmpty()) {
                builder.withObject("beforeTest")
                    .withArray()
                        .append(beforeTestActions.stream().map(TestActionResult::toYaml).toList())
                    .closeArray()
                    .closeObject();
            }

            builder.withObject("actions")
                    .withArray()
                        .append(actions.stream().map(TestActionResult::toYaml).toList())
                    .closeArray()
                .closeObject();

            if (!finalActions.isEmpty()) {
                builder.withObject("finally")
                    .withArray()
                        .append(finalActions.stream().map(TestActionResult::toYaml).toList())
                    .closeArray()
                    .closeObject();
            }

            if (!afterTestActions.isEmpty()) {
                builder.withObject("afterTest")
                    .withArray()
                        .append(afterTestActions.stream().map(TestActionResult::toYaml).toList())
                    .closeArray()
                    .closeObject();
            }

            return builder.toString();
        }
    }
}
