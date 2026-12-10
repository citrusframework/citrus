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
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import org.citrusframework.ReceivedMessageAware;
import org.citrusframework.TestAction;
import org.citrusframework.TestActionResult;
import org.citrusframework.TestCase;
import org.citrusframework.TestResource;
import org.citrusframework.TestResourceAware;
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
import org.citrusframework.report.TestResourceResult;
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

    /** Outcome of every execution of a nested test action, by action instance, in execution order */
    private final Map<TestAction, Deque<Optional<String>>> nestedOutcomes = Collections.synchronizedMap(new IdentityHashMap<>());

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
                    writeResourceOutput(reportEntry, targetDirectory);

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

        // the reports exist now, so name them again for the failed tests
        testResults.doWithResults(result -> {
            if (result.isFailed() && flowReport.get(result.getTestName()).isPresent()) {
                logFlowReportLocation(result.getTestName());
            }
        });
    }

    /**
     * Log where the flow report of the given test is written, one line per enabled output format.
     */
    private void logFlowReportLocation(String testName) {
        if (!enabled) {
            return;
        }

        TestFlowReportLocation.reportPaths(testName)
                .forEach(path -> logger.info(TestFlowReportLocation.message(path)));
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

    /**
     * Write the full output of every started resource to a file next to the report and remember the file in the resource result.
     * The resource output is read here, when the report is written, so the report shows the state of the resource at the end of the test.
     */
    private void writeResourceOutput(ReportEntry reportEntry, File targetDirectory) {
        writeResourceOutput(reportEntry, targetDirectory, reportEntry.getIntegrations(), TestResource.Kind.INTEGRATION);
        writeResourceOutput(reportEntry, targetDirectory, reportEntry.getContainers(), TestResource.Kind.CONTAINER);
    }

    private void writeResourceOutput(ReportEntry reportEntry, File targetDirectory, List<TestResourceResult> resources, TestResource.Kind kind) {
        for (TestResourceResult result : List.copyOf(resources)) {
            TestResource resource = result.getResource();
            if (resource == null) {
                continue;
            }

            String output = resource.getOutput();
            if (output == null || output.isBlank()) {
                continue;
            }

            String fileName = "%s-%s-%s.log".formatted(reportEntry.getName(), kind.name().toLowerCase(Locale.ROOT), toSafeFileName(resource.getName()));
            File outputFile = new File(targetDirectory, fileName);

            try (Writer fileWriter = new FileWriter(outputFile)) {
                fileWriter.append(output);
                fileWriter.flush();
                result.setOutputFile(outputFile.getAbsolutePath());
                logger.debug("Generated test report: {}{}{}", targetDirectory, File.separator, fileName);
            } catch (IOException e) {
                logger.error("Failed to create test report", e);
            }
        }
    }

    /**
     * Replace every character of the given name that is not a letter, a digit, a dot, an underscore or a hyphen.
     */
    private static String toSafeFileName(String name) {
        return name == null ? "" : name.replaceAll("[^A-Za-z0-9._-]", "_");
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

        enrich(tar, testAction);

        if (finalAction) {
            reportEntry.addFinalAction(tar);
        } else {
            reportEntry.addAction(tar);
        }

        recordResources(reportEntry, testAction, actionPath);

        if (testAction instanceof TestActionContainer actionContainer) {
            addNestedTestActions(reportEntry, actionPath, actionContainer, tar);
        }

        if (error != null) {
            // a failed nested action is registered first, so it wins over the container that holds it
            reportEntry.addFirstFailedAction(tar);
        }
    }

    /**
     * Add the validation fields of a failed receive action to its report entry.
     */
    private void enrich(TestActionResult result, TestAction action) {
        if (!result.isFailed() || !(action instanceof ReceivedMessageAware messageAware)) {
            return;
        }

        messageAware.getControlMessage().ifPresent(message -> result.setExpected(message.getPayload(String.class)));
        messageAware.getReceivedMessage().ifPresent(message -> result.setActual(message.getPayload(String.class)));
        messageAware.getFailedValidator().ifPresent(result::setValidator);
    }

    /**
     * Remember the resources that the given test action has started. The values of a resource are read when the report is written.
     */
    private void recordResources(ReportEntry reportEntry, TestAction testAction, String actionPath) {
        if (testAction instanceof TestResourceAware resourceAware) {
            List<TestResource> resources = resourceAware.getTestResources();
            if (resources == null) {
                return;
            }

            for (TestResource resource : resources) {
                if (resource != null) {
                    reportEntry.addResource(new TestResourceResult(resource, actionPath));
                }
            }
        }
    }

    private void addNestedTestActions(ReportEntry reportEntry, String actionPath, TestActionContainer container, TestActionResult tar) {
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

                    TestActionResult nested = createNestedTestActionResult(action, nestedActionPath);
                    iterationResult.addAction(nested);
                    recordResources(reportEntry, action, nestedActionPath);
                    if (action instanceof TestActionContainer actionContainer) {
                        addNestedTestActions(reportEntry, nestedActionPath, actionContainer, nested);
                    }
                    if (nested.isFailed()) {
                        // the deepest failed action is registered first, so it wins over the containers above it
                        reportEntry.addFirstFailedAction(nested);
                    }
                }

                tar.addIteration(iterationResult);
            }
        } else {
            List<TestAction> executed = container.getExecutedActions();
            for (TestAction action : executed) {
                String nestedActionPath = actionPath + "." + getActionPath(container, action);
                TestActionResult nested = createNestedTestActionResult(action, nestedActionPath);
                tar.addAction(nested);
                recordResources(reportEntry, action, nestedActionPath);
                if (action instanceof TestActionContainer actionContainer) {
                    addNestedTestActions(reportEntry, nestedActionPath, actionContainer, nested);
                }
                if (nested.isFailed()) {
                    // the deepest failed action is registered first, so it wins over the containers above it
                    reportEntry.addFirstFailedAction(nested);
                }
            }
        }
    }

    private TestActionResult createNestedTestActionResult(TestAction action, String actionPath) {
        TestActionResult nested = new TestActionResult(action.getName(), actionPath);

        if (action instanceof MessageAwareTestAction messageAware) {
            messageAware.getMessage().ifPresent(nested::setMessage);
        }

        consumeNestedOutcome(action).ifPresent(nested::setError);

        enrich(nested, action);
        return nested;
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
        recordNestedOutcome(action, null);
        recordNestedAction(action, null, context);
    }

    @Override
    public void onNestedActionFailed(TestActionContainer container, TestAction action, TestContext context, Throwable cause) {
        String error = Optional.ofNullable(cause.getMessage()).orElse("");
        recordNestedOutcome(action, error);
        recordNestedAction(action, error, context);
    }

    @Override
    public void onNestedActionSkipped(TestActionContainer container, TestAction action, TestContext context) {
        recordNestedOutcome(action, null);
    }

    /**
     * Remember the outcome of one execution of a nested test action. The report of a container is written after all
     * its nested actions ran, so the outcomes are kept in execution order until the container renders its executed actions.
     * @param error the error of the execution, null when the action succeeded or was skipped
     */
    private void recordNestedOutcome(TestAction action, String error) {
        synchronized (nestedOutcomes) {
            nestedOutcomes.computeIfAbsent(action, key -> new ArrayDeque<>()).add(Optional.ofNullable(error));
        }
    }

    /**
     * Take the error of the next execution of the given nested test action. Reading consumes the outcome, so an
     * action instance that is rendered again gets the outcome of its next execution.
     * @return the error of the next execution, empty when the action did not fail or when no outcome is left
     */
    private Optional<String> consumeNestedOutcome(TestAction action) {
        synchronized (nestedOutcomes) {
            Deque<Optional<String>> outcomes = nestedOutcomes.get(action);
            if (outcomes == null) {
                return Optional.empty();
            }

            Optional<String> outcome = outcomes.pollFirst();
            if (outcomes.isEmpty()) {
                nestedOutcomes.remove(action);
            }

            return outcome == null ? Optional.empty() : outcome;
        }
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

        // this execution is reported here, so its outcome must not be taken by a later render of the same action instance
        consumeNestedOutcome(action);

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

        enrich(tar, action);

        targetList.add(tar);

        recordResources(reportEntry, action, actionPath);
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
                TestResult result = test.getTestResult();
                TestActionResult failedAction = reportEntry.getFirstFailedAction();
                if (result.isFailed() && failedAction != null) {
                    result.withFailedAction(failedAction.getName(), failedAction.getPath());
                }

                reportEntry.setResult(result);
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
        logFlowReportLocation(test.getName());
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
        nestedOutcomes.clear();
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
        private final List<TestResourceResult> integrations = Collections.synchronizedList(new ArrayList<>());
        private final List<TestResourceResult> containers = Collections.synchronizedList(new ArrayList<>());
        private volatile TestActionResult firstFailedAction;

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

        public List<TestResourceResult> getIntegrations() {
            return integrations;
        }

        public List<TestResourceResult> getContainers() {
            return containers;
        }

        /**
         * Adds the resource result to the section of its resource kind.
         * Results of a container go to the containers section, all other results go to the integrations section.
         */
        public void addResource(TestResourceResult resource) {
            TestResource source = resource.getResource();
            if (source != null && source.getKind() == TestResource.Kind.CONTAINER) {
                containers.add(resource);
            } else {
                integrations.add(resource);
            }
        }

        public TestActionResult getFirstFailedAction() {
            return firstFailedAction;
        }

        /**
         * Remember the given failed test action as the first failed action of this test run. The first action that reports a failure wins.
         */
        public void addFirstFailedAction(TestActionResult action) {
            synchronized (this) {
                if (firstFailedAction == null) {
                    firstFailedAction = action;
                }
            }
        }

        public String toJson() {
            List<TestActionResult> beforeTestActions = List.copyOf(this.beforeTestActions);
            List<TestActionResult> actions = List.copyOf(this.actions);
            List<TestActionResult> finalActions = List.copyOf(this.finalActions);
            List<TestActionResult> afterTestActions = List.copyOf(this.afterTestActions);
            List<TestResourceResult> integrations = List.copyOf(this.integrations);
            List<TestResourceResult> containers = List.copyOf(this.containers);
            var builder = new JsonStringBuilder()
                .withObject()
                    .withProperty("name", name)
                    .withProperty("result").append(Optional.ofNullable(result).map(TestResult::toJson).orElse("{}"));

            if (!integrations.isEmpty()) {
                builder.withProperty("integrations")
                        .withArray()
                            .append(integrations.stream().map(TestResourceResult::toJson).collect(Collectors.joining(",")))
                        .closeArray();
            }

            if (!containers.isEmpty()) {
                builder.withProperty("containers")
                        .withArray()
                            .append(containers.stream().map(TestResourceResult::toJson).collect(Collectors.joining(",")))
                        .closeArray();
            }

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
            List<TestResourceResult> integrations = List.copyOf(this.integrations);
            List<TestResourceResult> containers = List.copyOf(this.containers);
            var builder = new YamlStringBuilder()
                .withProperty("name", name)
                .withObject("result").append(Optional.ofNullable(result).map(TestResult::toYaml).orElse("{}")).closeObject();

            if (!integrations.isEmpty()) {
                builder.withObject("integrations")
                    .withArray()
                        .append(integrations.stream().map(TestResourceResult::toYaml).toList())
                    .closeArray()
                    .closeObject();
            }

            if (!containers.isEmpty()) {
                builder.withObject("containers")
                    .withArray()
                        .append(containers.stream().map(TestResourceResult::toYaml).toList())
                    .closeArray()
                    .closeObject();
            }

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
