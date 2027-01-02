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
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.io.FileWriter;
import java.io.IOException;
import java.io.Writer;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.citrusframework.ReceivedMessageAware;
import org.citrusframework.TestAction;
import org.citrusframework.TestActionDetail;
import org.citrusframework.TestActionDetailsAware;
import org.citrusframework.TestActionResult;
import org.citrusframework.TestCase;
import org.citrusframework.TestIdentity;
import org.citrusframework.TestIdentityAware;
import org.citrusframework.TestResource;
import org.citrusframework.TestResourceAware;
import org.citrusframework.TestResult;
import org.citrusframework.TestResult.RESULT;
import org.citrusframework.api.common.ShutdownPhase;
import org.citrusframework.container.AbstractIteratingActionContainer;
import org.citrusframework.api.container.IteratingActionContainer;
import org.citrusframework.api.container.TestActionContainer;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.context.TestContext;
import org.citrusframework.log.CitrusLogSettings;
import org.citrusframework.log.LogModifier;
import org.citrusframework.report.AbstractTestReporter;
import org.citrusframework.report.ReportMasker;
import org.citrusframework.report.TestActionContainerListener;
import org.citrusframework.report.TestActionListener;
import org.citrusframework.report.TestContextAwareListener;
import org.citrusframework.report.TestListener;
import org.citrusframework.report.TestResourceResult;
import org.citrusframework.report.TestResults;
import org.citrusframework.report.TestVariableListener;
import org.citrusframework.util.TestUtils;
import org.citrusframework.util.json.JsonStringBuilder;
import org.citrusframework.message.DefaultMessage;
import org.citrusframework.message.Message;
import org.citrusframework.message.MessageAwareTestAction;
import org.citrusframework.message.MessageHeaders;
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
 * so concurrent runs of tests with the same name do not mix their actions. Each run also has its own report files, see
 * {@link #getReportPaths(TestCase)}. A test that starts while the report is disabled records nothing.
 */
public class TestFlowReporter extends AbstractTestReporter implements TestListener, TestContextAwareListener, TestActionListener, TestActionContainerListener,
        TestVariableListener, ShutdownPhase {

    /** Longer details are cut off */
    private static final int MAX_DETAIL_LENGTH = 2048;

    /** Shorter secrets are masked where they have a name, but not searched elsewhere, because they can be there by chance */
    private static final int MIN_SECRET_LENGTH = 6;

    /**
     * Parameter in the display name of a parameterized test, such as {@code region = "EU"}. The value is a quoted text,
     * also without its end, or reaches to the next parameter.
     */
    private static final Pattern DISPLAY_NAME_PARAMETER = Pattern.compile(
            "([\\p{L}\\p{N}_$.-]++)(\\s*+=\\s*+)"
                    + "(?:(\")(?:[^\"\\\\]++|\\\\.)*+\"?|.+?(?=,\\s*+[\\p{L}\\p{N}_$.-]++\\s*+=|$))",
            Pattern.DOTALL);

    /** Prefix of the details that show a test variable */
    private static final String VARIABLE_DETAIL_PREFIX = "variables.";

    private final TestFlowReport flowReport = new TestFlowReport();

    /** Test case runs that have started and not yet ended. A test that starts while the report is disabled has none. */
    private final Map<String, TestRun> runs = new ConcurrentHashMap<>();

    /** Also the lock that keeps the names and the report entries consistent when the reporter is cleared */
    private final FlowReportNames reportNames = new FlowReportNames();

    private final Set<String> finalActionsTests = ConcurrentHashMap.newKeySet();

    private enum TestPhase { BEFORE_TEST, AFTER_TEST }

    private record ValidationSnapshot(String expected, String actual, String validator, Message reportedReceivedMessage) {
        private static final ValidationSnapshot EMPTY = new ValidationSnapshot(null, null, null, null);
    }

    private record PayloadSnapshot(String text, Message reportMessage) {
    }

    /** Start time and duration of a step. The duration is not known before the step has ended. */
    private record Timing(Instant startTime, long startNanos, Duration duration) {
        private static Timing start() {
            return new Timing(Instant.now(), System.nanoTime(), null);
        }

        private Timing end() {
            return new Timing(startTime, startNanos, Duration.ofNanos(System.nanoTime() - startNanos));
        }

        private static void apply(Timing timing, TestActionResult result) {
            if (timing != null) {
                result.setStartTime(timing.startTime());
                result.setDuration(timing.duration());
            }
        }
    }

    /** One iteration of a loop. The status is not known before the iteration has ended. */
    private record Iteration(RESULT status, Timing timing, List<TestActionDetail> details) {
    }

    /** Variables that one execution of a test action has set. */
    private static final class StepVariables {
        private final Map<String, String> texts = Collections.synchronizedMap(new LinkedHashMap<>());
        /** Names of the variables whose value is a secret, although the name does not tell */
        private final Set<String> secrets = ConcurrentHashMap.newKeySet();

        private void set(String name, String text) {
            if (text == null) {
                // the report must not show the value that the variable had before
                texts.remove(name);
            } else {
                texts.put(name, text);
            }
        }

        private Map<String, String> texts() {
            synchronized (texts) {
                return new LinkedHashMap<>(texts);
            }
        }

        private List<TestActionDetail> details() {
            return texts().entrySet().stream()
                    .map(variable -> new TestActionDetail(VARIABLE_DETAIL_PREFIX + variable.getKey(),
                            secrets.contains(variable.getKey()) ? CitrusLogSettings.getLogMaskValue() : variable.getValue()))
                    .toList();
        }
    }

    /** One execution of a test action, nested in a container or on the top level of the test. */
    private static final class NestedExecution {
        private static final int NO_ITERATION = -1;

        private final TestActionContainer container;
        private final TestAction action;
        private final NestedExecution parent;
        private final Thread thread = Thread.currentThread();
        /** Iteration of the parent that runs this execution */
        private final int iteration;
        /** The start callback of this execution has reached the reporter, so its nested executions are linked to it */
        private boolean started;
        /** The iteration callbacks of this loop execution reach the reporter */
        private volatile boolean iterating;
        private final List<Iteration> iterations = Collections.synchronizedList(new ArrayList<>());
        private volatile int currentIteration = NO_ITERATION;
        /** The nested executions that have ended, guarded by the test run */
        private final List<NestedExecution> nestedExecutions = new ArrayList<>();
        /** Unknown until the execution has ended */
        private RESULT status;
        private Timing timing;
        private String error;
        private ValidationSnapshot validation;
        /** The variables that this execution has set, without those of its nested executions */
        private final StepVariables variables = new StepVariables();
        /** The message of this execution while it runs, only for the thread that runs it */
        private Message comparedMessage;
        private MaskedMessage maskedMessage;
        private List<TestActionDetail> details = List.of();
        private List<TestResource> resources;
        private boolean resourcesRecorded;
        private boolean failureCandidate;

        private NestedExecution(TestActionContainer container, TestAction action, NestedExecution parent) {
            this.container = container;
            this.action = action;
            this.parent = parent;
            this.iteration = parent == null ? NO_ITERATION : parent.currentIteration;
        }

        private NestedExecution(TestActionContainer container, TestAction action, String error,
                ValidationSnapshot validation, List<TestResource> resources) {
            this(container, action, null);
            this.error = error;
            this.validation = validation;
            this.resources = resources;
            this.failureCandidate = error != null;
        }

        private void start() {
            started = true;
            timing = Timing.start();
        }

        private void end(RESULT status) {
            synchronized (iterations) {
                if (this.status != null) {
                    return;
                }
                if (timing != null) {
                    timing = timing.end();
                }
                this.status = status;
            }
        }

        /** Compares the message only once for all variables that are read from it. */
        private MaskedMessage masked(Message message, ReportEntry reportEntry) {
            if (maskedMessage == null || comparedMessage != message) {
                comparedMessage = message;
                maskedMessage = new MaskedMessage(message, reportEntry.masker());
            }
            return maskedMessage;
        }

        private void releaseMessage() {
            comparedMessage = null;
            maskedMessage = null;
        }

        private void startIteration(List<TestActionDetail> details) {
            synchronized (iterations) {
                if (status != null) {
                    // the loop has ended, a late callback of an abandoned worker must not add iterations
                    return;
                }
                iterating = true;
                // only the thread that runs the loop starts iterations
                iterations.add(new Iteration(null, Timing.start(), details));
                currentIteration = iterations.size() - 1;
            }
        }

        private void endIteration(RESULT status) {
            synchronized (iterations) {
                if (this.status != null) {
                    // the loop has ended, a late callback of an abandoned worker must not change iterations
                    return;
                }
                if (currentIteration != NO_ITERATION) {
                    Iteration iteration = iterations.get(currentIteration);
                    iterations.set(currentIteration, new Iteration(status, iteration.timing().end(), iteration.details()));
                }
                currentIteration = NO_ITERATION;
            }
        }

        private List<Iteration> iterations() {
            synchronized (iterations) {
                return List.copyOf(iterations);
            }
        }

        private TestActionContainer container() {
            return container;
        }

        private NestedExecution parent() {
            return parent;
        }

        private TestAction action() {
            return action;
        }

        private String error() {
            return error;
        }

        private ValidationSnapshot validation() {
            return validation;
        }

        private List<TestResource> resources() {
            return resources;
        }
    }

    /**
     * What the reporter knows about one test case run while it runs. Several threads can use it, for example those of a
     * parallel container. Tests that run at the same time do not wait for each other.
     */
    private static final class TestRun {
        private final ReportEntry reportEntry;

        /** Executions that have started and not yet ended, of all threads. */
        private final List<NestedExecution> openExecutions = new ArrayList<>();

        /** Loop executions that run their iterations in a worker thread. */
        private final Map<Thread, NestedExecution> workerLoops = new HashMap<>();

        /** Nested executions that have ended, by the container that holds the action. */
        private final Map<TestActionContainer, List<NestedExecution>> nestedExecutions = new IdentityHashMap<>();

        private TestRun(ReportEntry reportEntry) {
            this.reportEntry = reportEntry;
        }

        private synchronized void open(NestedExecution execution) {
            openExecutions.add(execution);
        }

        private synchronized void close(NestedExecution execution) {
            openExecutions.remove(execution);
        }

        private synchronized void addWorkerLoop(NestedExecution loop) {
            workerLoops.put(Thread.currentThread(), loop);
        }

        private synchronized void addNestedExecution(NestedExecution execution) {
            nestedExecutions.computeIfAbsent(execution.container(), key -> new ArrayList<>()).add(execution);
            if (execution.parent() != null) {
                execution.parent().nestedExecutions.add(execution);
            }
        }

        private synchronized void discardNestedExecution(NestedExecution execution) {
            nestedExecutions.computeIfPresent(execution.container(), (container, executions) -> {
                executions.remove(execution);
                return executions.isEmpty() ? null : executions;
            });
            if (execution.parent() != null) {
                execution.parent().nestedExecutions.remove(execution);
            }
        }

        private synchronized List<NestedExecution> nestedExecutionsOf(NestedExecution parent) {
            return List.copyOf(parent.nestedExecutions);
        }

        /** Gets the nested executions of all executions of the given container. */
        private synchronized List<NestedExecution> nestedExecutionsOf(TestActionContainer container) {
            return List.copyOf(nestedExecutions.getOrDefault(container, List.of()));
        }

        private synchronized void suppressFailureCandidates(NestedExecution execution) {
            execution.failureCandidate = false;
            execution.nestedExecutions.forEach(this::suppressFailureCandidates);
        }

        /** Finds the innermost execution that has started and not yet ended in the current thread. */
        private synchronized NestedExecution findRunningExecution() {
            return findLastOpenExecution(execution -> execution.thread == Thread.currentThread()
                    && execution.started && execution.status == null);
        }

        private synchronized NestedExecution findOpenExecution(TestActionContainer container) {
            // The worker of a loop that ran into its timeout keeps running. Its actions stay with the loop
            // execution that started the worker, also when the same container is already executed again.
            NestedExecution workerLoop = workerLoops.get(Thread.currentThread());
            if (workerLoop != null && workerLoop.action() == container) {
                return workerLoop;
            }

            return findOpenExecutionPreferCurrentThread(execution -> execution.action() == container);
        }

        private synchronized NestedExecution findCurrentExecution(TestActionContainer container, TestAction action) {
            return findOpenExecutionPreferCurrentThread(
                    execution -> execution.container() == container && execution.action() == action);
        }

        private synchronized NestedExecution findOrCreateParentExecution(TestActionContainer container) {
            NestedExecution parent = findOpenExecution(container);
            if (parent == null) {
                parent = new NestedExecution(container, container, null);
                openExecutions.add(parent);
            }
            return parent;
        }

        private NestedExecution findOpenExecutionPreferCurrentThread(Predicate<NestedExecution> filter) {
            NestedExecution execution = findLastOpenExecution(
                    filter.and(candidate -> candidate.thread == Thread.currentThread()));
            return execution != null ? execution : findLastOpenExecution(filter);
        }

        private NestedExecution findLastOpenExecution(Predicate<NestedExecution> filter) {
            for (int i = openExecutions.size() - 1; i >= 0; i--) {
                if (filter.test(openExecutions.get(i))) {
                    return openExecutions.get(i);
                }
            }
            return null;
        }
    }

    private final ConcurrentHashMap<String, TestPhase> lifecycleState = new ConcurrentHashMap<>();

    private boolean isEnabled() {
        return TestFlowReporterSettings.isReportEnabled();
    }

    @Override
    protected void generate(TestResults testResults) {
        Map<TestResult, ReportEntry> reported = findReportEntries(testResults);
        reported.forEach((result, reportEntry) -> {
            TestResult completed = reportEntry.getResult();
            if (completed != null && completed.getFailedActionName() != null) {
                reportEntry.setResult(result.copy().withFailedAction(
                        completed.getFailedActionName(), completed.getFailedActionPath()));
            } else {
                reportEntry.setResult(result);
            }
        });

        if (isEnabled() && !flowReport.getEntries().isEmpty()
                && (TestFlowReporterSettings.isJsonReport() || TestFlowReporterSettings.isYamlReport())) {
            File targetDirectory = new File(getReportDirectory());
            if (!targetDirectory.exists()) {
                if (!targetDirectory.mkdirs()) {
                    throw new CitrusRuntimeException("Unable to create report output directory: " + getReportDirectory());
                }
            }

            String reportFileSuffix = TestFlowReporterSettings.isHistoryEnabled()
                    ? createReportFileSuffix(targetDirectory, flowReport.getEntries().stream()
                            .map(ReportEntry::reportName).toList(), Instant.now().getEpochSecond())
                    : "";

            flowReport.getEntries()
                .forEach(reportEntry -> {
                    String reportName = reportEntry.reportName();
                    writeResourceOutput(reportEntry, targetDirectory);

                    if (TestFlowReporterSettings.isJsonReport()) {
                        String jsonContent = MessagePayloadUtils.prettyPrintJson(reportEntry.toJson());
                        writeTestFlowReport(targetDirectory, "%s-flow%s.json".formatted(reportName, reportFileSuffix), jsonContent);
                        if (!reportFileSuffix.isEmpty()) {
                            writeTestFlowReport(targetDirectory, "%s-flow.json".formatted(reportName), jsonContent);
                        }
                    }

                    if (TestFlowReporterSettings.isYamlReport()) {
                        String yamlContent = reportEntry.toYaml();
                        writeTestFlowReport(targetDirectory, "%s-flow%s.yaml".formatted(reportName, reportFileSuffix), yamlContent);
                        if (!reportFileSuffix.isEmpty()) {
                            writeTestFlowReport(targetDirectory, "%s-flow.yaml".formatted(reportName), yamlContent);
                        }
                    }
                });
        }

        // the reports exist now, so name them again for the failed tests
        reported.forEach((result, reportEntry) -> {
            if (result.isFailed()) {
                logFlowReportLocation(reportEntry);
            }
        });
    }

    /**
     * Finds the report entry of each test result. Several tests can have the same name, so an entry belongs to the result
     * that its own test has completed with. Any other result goes by the name of the test, but only when this leaves no doubt.
     * A skipped test never has a report.
     */
    private Map<TestResult, ReportEntry> findReportEntries(TestResults testResults) {
        Map<TestResult, ReportEntry> completed = new IdentityHashMap<>();
        Map<String, List<ReportEntry>> byName = new HashMap<>();
        for (ReportEntry reportEntry : flowReport.getEntries()) {
            if (reportEntry.testResult != null) {
                completed.put(reportEntry.testResult, reportEntry);
            }
            byName.computeIfAbsent(reportEntry.getName(), name -> new ArrayList<>(1)).add(reportEntry);
        }

        // test results have no equals method, and the order of the tests is kept
        Map<TestResult, ReportEntry> reported = new LinkedHashMap<>();
        for (TestResult result : testResults.asList()) {
            ReportEntry reportEntry = completed.get(result);
            List<ReportEntry> sameName = byName.getOrDefault(result.getTestName(), List.of());
            if (reportEntry == null && !result.isSkipped() && sameName.size() == 1 && sameName.get(0).getResult() == null) {
                reportEntry = sameName.get(0);
                reportEntry.testResult = result;
            }
            if (reportEntry != null) {
                reported.put(result, reportEntry);
            }
        }
        return reported;
    }

    /**
     * Log where the flow report of a test is written, one line per enabled output format.
     */
    private void logFlowReportLocation(ReportEntry reportEntry) {
        reportPaths(reportEntry).forEach(path -> logger.info(TestFlowReportLocation.message(path)));
    }

    /**
     * Absolute paths of the files that the flow report of the given test is written to, one per enabled output format,
     * json before yaml. The paths are known from the start of the test until its end. Never throws.
     * @return the paths, empty when the test is not running or has no flow report
     * @since 5.4
     */
    public List<String> getReportPaths(TestCase test) {
        TestRun run = getRun(test);
        return run == null ? List.of() : reportPaths(run.reportEntry);
    }

    private List<String> reportPaths(ReportEntry reportEntry) {
        return TestFlowReportLocation.reportPaths(reportEntry.reportName(), getReportDirectory());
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
        Set<String> usedFileNames = new HashSet<>();
        writeResourceOutput(reportEntry, targetDirectory, reportEntry.getIntegrations(), TestResource.Kind.INTEGRATION, usedFileNames);
        writeResourceOutput(reportEntry, targetDirectory, reportEntry.getContainers(), TestResource.Kind.CONTAINER, usedFileNames);
    }

    private void writeResourceOutput(ReportEntry reportEntry, File targetDirectory, List<TestResourceResult> resources,
            TestResource.Kind kind, Set<String> usedFileNames) {
        for (TestResourceResult result : List.copyOf(resources)) {
            TestResource resource = result.getResource();
            if (resource == null) {
                continue;
            }

            String output = resource.getOutput();
            if (output == null || output.isBlank()) {
                continue;
            }

            String baseFileName = "%s-%s-%s.log".formatted(reportEntry.reportName(),
                    kind.name().toLowerCase(Locale.ROOT), toSafeFileName(resource.getName()));
            String fileName = TestFlowReportLocation.limitFileName(baseFileName);
            for (int discriminator = 2; !usedFileNames.add(fileName); discriminator++) {
                fileName = TestFlowReportLocation.limitFileName(
                        baseFileName.substring(0, baseFileName.length() - ".log".length()) + "-" + discriminator + ".log");
            }
            File outputFile = new File(targetDirectory, fileName);

            try (Writer fileWriter = new FileWriter(outputFile)) {
                fileWriter.append(reportEntry.masker().output(output));
                fileWriter.flush();
                result.setOutputFile(outputFile.getAbsolutePath());
                logger.debug("Generated test report: {}{}{}", targetDirectory, File.separator, fileName);
            } catch (IOException e) {
                logger.error("Failed to write resource output file " + outputFile.getAbsolutePath(), e);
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
        TestRun run = getRun(test);
        if (run == null) {
            return;
        }

        NestedExecution execution = new NestedExecution(asContainer(testAction), testAction, null);
        run.open(execution);
        execution.start();
    }

    /** A container on the top level of the test is its own container, any other action there has none. */
    private static TestActionContainer asContainer(TestAction action) {
        return action instanceof TestActionContainer container ? container : null;
    }

    @Override
    public void onTestActionFinish(TestCase test, TestAction testAction) {
        recordTestAction(test, testAction, RESULT.SUCCESS, null);
    }

    @Override
    public void onTestActionFailed(TestCase test, TestAction testAction, Throwable cause) {
        recordTestAction(test, testAction, RESULT.FAILURE, Optional.ofNullable(cause.getMessage()).orElse(""));
    }

    private void recordTestAction(TestCase test, TestAction testAction, RESULT status, String error) {
        TestRun run = getRun(test);
        if (run == null) {
            return;
        }

        NestedExecution execution = run.findCurrentExecution(asContainer(testAction), testAction);
        if (execution != null) {
            execution.end(status);
        }

        try {
            recordTestAction(run, test, testAction, status, error, execution);
        } finally {
            if (execution != null) {
                run.close(execution);
            }
        }
    }

    private void recordTestAction(TestRun run, TestCase test, TestAction testAction, RESULT status, String error, NestedExecution execution) {
        boolean finalAction = finalActionsTests.contains(TestUtils.getTestId(test));
        ReportEntry reportEntry = run.reportEntry;
        String actionPath = topLevelPath(reportEntry, testAction, finalAction);
        TestActionResult tar = new TestActionResult(testAction.getName(), actionPath);
        tar.setStatus(status);
        Timing.apply(execution == null ? null : execution.timing, tar);
        ValidationSnapshot validation = error == null ? ValidationSnapshot.EMPTY : validationSnapshot(testAction);

        messageOf(testAction, validation).ifPresent(tar::setMessage);

        if (error != null) {
            tar.setError(error);
        }

        applyValidationSnapshot(tar, validation);

        if (execution != null) {
            execution.details = detailsOf(execution, messageOf(testAction, validation), reportEntry);
            tar.setDetails(execution.details);
        }

        if (finalAction) {
            reportEntry.addFinalAction(tar);
        } else {
            reportEntry.addAction(tar);
        }

        recordResources(reportEntry, testAction, actionPath);

        if (testAction instanceof TestActionContainer actionContainer) {
            if (error == null && execution != null) {
                run.suppressFailureCandidates(execution);
            }
            addNestedTestActions(run, actionPath, execution, actionContainer, tar, false, false);
        }

        if (error != null) {
            // a failed nested action is registered first, so it wins over the container that holds it
            reportEntry.addFirstFailedAction(tar);
        }
    }

    private static String topLevelPath(ReportEntry reportEntry, TestAction testAction, boolean finalAction) {
        return finalAction
                ? "finally.%d.%s".formatted(reportEntry.getFinalActions().size(), testAction.getName())
                : "actions.%d.%s".formatted(reportEntry.getActions().size(), testAction.getName());
    }

    /**
     * Add the validation fields of a failed receive action to its report entry.
     */
    private static void applyValidationSnapshot(TestActionResult result, ValidationSnapshot validation) {
        result.setExpected(validation.expected());
        result.setActual(validation.actual());
        result.setValidator(validation.validator());
    }

    /** Captures all validation fields of this execution, without reading the action again at render time. */
    private ValidationSnapshot validationSnapshot(TestAction action) {
        if (!(action instanceof ReceivedMessageAware messageAware)) {
            return ValidationSnapshot.EMPTY;
        }

        PayloadSnapshot expected = readPayload(messageAware.getControlMessage());
        PayloadSnapshot actual = readPayload(messageAware.getReceivedMessage());
        return new ValidationSnapshot(expected.text(), actual.text(),
                messageAware.getFailedValidator().orElse(null), actual.reportMessage());
    }

    private PayloadSnapshot readPayload(Optional<Message> message) {
        if (message.isEmpty()) {
            return new PayloadSnapshot(null, null);
        }

        Message source = message.get();
        try {
            Object payload = source.getPayload();
            if (payload == null) {
                return new PayloadSnapshot(null, copyMessage(source, null));
            }

            if (payload instanceof InputStream || payload instanceof byte[]) {
                byte[] bytes = source.getPayload(byte[].class);
                return new PayloadSnapshot(new String(bytes, StandardCharsets.UTF_8), copyMessage(source, bytes));
            }

            String text = source.getPayload(String.class);
            return new PayloadSnapshot(text, copyMessage(source, text));
        } catch (RuntimeException e) {
            logger.debug("Unable to read a message payload for the test flow report", e);
            return new PayloadSnapshot(null, copyMessage(source, ""));
        }
    }

    private Message copyMessage(Message source, Object payload) {
        DefaultMessage copy = new DefaultMessage(payload, source.getHeaders());
        copy.getHeaderData().addAll(source.getHeaderData());
        return copy;
    }

    private Optional<Message> messageOf(TestAction action, ValidationSnapshot validation) {
        if (validation.reportedReceivedMessage() != null) {
            return Optional.of(validation.reportedReceivedMessage());
        }

        return action instanceof MessageAwareTestAction messageAware ? messageAware.getMessage() : Optional.empty();
    }

    /**
     * Remember the resources that the given test action has started. The values of a resource are read when the report is written.
     */
    private void recordResources(ReportEntry reportEntry, TestAction testAction, String actionPath) {
        recordResources(reportEntry, resourcesOf(testAction), actionPath);
    }

    private void recordResources(ReportEntry reportEntry, List<TestResource> resources, String actionPath) {
        for (TestResource resource : resources) {
            reportEntry.addResource(new TestResourceResult(resource, actionPath));
        }
    }

    private List<TestResource> resourcesOf(TestAction action) {
        if (!(action instanceof TestResourceAware resourceAware)) {
            return List.of();
        }

        List<TestResource> resources = resourceAware.getTestResources();
        if (resources == null) {
            return List.of();
        }

        return resources.stream().filter(Objects::nonNull).toList();
    }

    private void addNestedTestActions(TestRun run, String actionPath,
            NestedExecution containerExecution, TestActionContainer container, TestActionResult tar,
            boolean absorbedByAncestor, boolean legacyFallbackByAncestor) {
        if (containerExecution != null && containerExecution.iterating) {
            addIterations(run, actionPath, containerExecution, tar,
                    absorbedByAncestor || tar.isSuccess(), legacyFallbackByAncestor);
            return;
        }

        RenderSelection selection = nestedExecutionsForRender(run, container, containerExecution);
        List<NestedExecution> executions = selection.executions();
        // An ancestor completed successfully when its rendered result (top-level tar from the finish
        // callback, nested result from its captured execution) has no error. Legacy matching cannot
        // distinguish repeated executions of one container instance, so under omitted starts that
        // outcome follows the rendered slice and may attribute absorption to the wrong sibling; the
        // same applies to placeholder slices created for a missing recorded execution (no error).
        boolean absorbedForChildren = absorbedByAncestor || tar.isSuccess();
        boolean legacyFallbackForChildren = legacyFallbackByAncestor || selection.legacyFallback();

        if (container instanceof AbstractIteratingActionContainer iteratingActionContainer) {
            // no iteration callbacks have reached the reporter, so assume that every iteration has run all actions
            int iterations = iteratingActionContainer.getIterations();
            int actionsSize = iteratingActionContainer.getActions().size();
            for (int iteration = 0; iteration < iterations; iteration++) {
                TestActionResult iterationResult = new TestActionResult(String.valueOf(iteration), actionPath);
                int iterationStart = iteration * actionsSize;
                int iterationEnd = Math.min(executions.size(), (iteration + 1) * actionsSize);
                for (int i = iterationStart; i < iterationEnd; i++) {
                    addNestedExecution(run, actionPath, tar, executions.get(i), i, iterationResult,
                            absorbedForChildren, legacyFallbackForChildren);
                }
                tar.addIteration(iterationResult);
            }
        } else {
            for (int i = 0; i < executions.size(); i++) {
                addNestedExecution(run, actionPath, tar, executions.get(i), i, null,
                        absorbedForChildren, legacyFallbackForChildren);
            }
        }
    }

    /** Adds the nested actions of one loop execution to the iterations that have executed them. */
    private void addIterations(TestRun run, String actionPath, NestedExecution loop,
            TestActionResult tar, boolean absorbedByAncestor, boolean legacyFallbackByAncestor) {
        // A loop that ran into its timeout may still be running. Read the executions first,
        // because the iteration of an execution always starts before the execution ends.
        List<NestedExecution> executions = run.nestedExecutionsOf(loop);
        for (Iteration iteration : loop.iterations()) {
            TestActionResult iterationResult = new TestActionResult(String.valueOf(tar.getIterations().size()), actionPath);
            // an iteration that still runs when its loop has failed was cut off by the timeout of the loop
            iterationResult.setStatus(iteration.status() == null && tar.isFailed() ? RESULT.FAILURE : iteration.status());
            Timing.apply(iteration.timing(), iterationResult);
            iterationResult.setDetails(iteration.details());
            tar.addIteration(iterationResult);
        }

        for (int i = 0; i < executions.size(); i++) {
            NestedExecution execution = executions.get(i);
            // actions that a custom loop runs between its iterations belong to the loop itself
            TestActionResult iterationResult = execution.iteration == NestedExecution.NO_ITERATION
                    ? null : tar.getIterations().get(execution.iteration);
            addNestedExecution(run, actionPath, tar, execution, i, iterationResult,
                    absorbedByAncestor, legacyFallbackByAncestor);
        }
    }

    private void addNestedExecution(TestRun run, String actionPath, TestActionResult tar,
            NestedExecution execution, int executionIndex, TestActionResult iterationResult,
            boolean absorbedByAncestor, boolean legacyFallbackByAncestor) {
        String nestedActionPath = actionPath + ".actions.%d.%s".formatted(executionIndex, execution.action().getName());
        TestActionResult nested = createNestedTestActionResult(execution, nestedActionPath);
        if (iterationResult != null) {
            iterationResult.addAction(nested);
        } else {
            tar.addAction(nested);
        }

        synchronized (execution) {
            if (!execution.resourcesRecorded) {
                recordResources(run.reportEntry, execution.resources(), nestedActionPath);
                execution.resourcesRecorded = true;
            }
        }
        if (execution.action() instanceof TestActionContainer actionContainer) {
            addNestedTestActions(run, nestedActionPath, execution, actionContainer, nested,
                    absorbedByAncestor, legacyFallbackByAncestor);
        }
        if (nested.isFailed() && execution.failureCandidate
                && !(absorbedByAncestor && legacyFallbackByAncestor)) {
            // the deepest failed action is registered first, so it wins over the containers above it;
            // in the legacy fallback path a successful ancestor absorbed this failure (its execution
            // could not be cleared by execution-keyed suppression), so it must not win over a later failure
            run.reportEntry.addFirstFailedAction(nested);
        }
    }

    /** Executions selected for rendering, and whether legacy matching had to link them. */
    private record RenderSelection(List<NestedExecution> executions, boolean legacyFallback) {
    }

    /** Uses callback order when complete, and matches legacy partial listener data by action occurrence. */
    private RenderSelection nestedExecutionsForRender(TestRun run, TestActionContainer container,
            NestedExecution containerExecution) {
        if (containerExecution != null && containerExecution.status == RESULT.SKIP) {
            // a skipped container has done nothing, so it must not render children of an earlier execution
            return new RenderSelection(List.of(), false);
        }
        boolean legacyFallback = containerExecution == null;
        List<NestedExecution> recorded = run.nestedExecutionsOf(container);
        if (containerExecution != null) {
            List<NestedExecution> linked = run.nestedExecutionsOf(containerExecution);
            boolean nested = containerExecution.parent() != null;
            if (nested && !linked.isEmpty() || containerExecution.started && linked.size() < recorded.size()) {
                // Recorded children that are not linked belong to other executions of the same container.
                return new RenderSelection(linked, false);
            }
            // A nested container without linked children: its start callback never reached the reporter,
            // so children were recorded under a synthetic parent instead. Fall through to the legacy
            // matching below to render those slices; failure suppression stays execution-keyed.
            legacyFallback = nested;
        }

        List<TestAction> executed = container.getExecutedActions();
        if (recorded.size() == executed.size()) {
            return new RenderSelection(recorded, legacyFallback);
        }

        List<NestedExecution> remaining = new ArrayList<>(recorded);
        List<NestedExecution> result = new ArrayList<>(executed.size());
        for (TestAction action : executed) {
            NestedExecution execution = null;
            for (int i = 0; i < remaining.size(); i++) {
                if (remaining.get(i).action() == action) {
                    execution = remaining.remove(i);
                    break;
                }
            }

            result.add(execution != null ? execution
                    : new NestedExecution(container, action, null, ValidationSnapshot.EMPTY, resourcesOf(action)));
        }
        return new RenderSelection(result, legacyFallback);
    }

    private TestActionResult createNestedTestActionResult(NestedExecution execution, String actionPath) {
        TestActionResult nested = new TestActionResult(execution.action().getName(), actionPath);
        applyExecution(nested, execution);

        return nested;
    }

    private void applyExecution(TestActionResult result, NestedExecution execution) {
        result.setStatus(execution.status);
        if (result.isSkipped()) {
            // a skipped action has done nothing, so all it could tell belongs to an earlier execution
            return;
        }

        Timing.apply(execution.timing, result);
        messageOf(execution.action(), execution.validation()).ifPresent(result::setMessage);

        if (execution.error() != null) {
            result.setError(execution.error());
        }
        applyValidationSnapshot(result, execution.validation());
        result.setDetails(execution.details);
    }

    /**
     * Reads what the action tells about this execution and adds the variables that it has set. The details of an action
     * that did not start belong to an earlier execution.
     */
    private List<TestActionDetail> detailsOf(NestedExecution execution, Optional<Message> message, ReportEntry reportEntry) {
        if (!execution.started) {
            return List.of();
        }

        // finds the secrets of this step first, because its details can have them, too
        List<TestActionDetail> variables = masked(() -> {
            message.ifPresent(source -> findSecretVariables(execution, source, reportEntry));
            return TestFlowReporterSettings.isVariablesEnabled() ? execution.variables.details() : List.of();
        }, reportEntry);
        List<TestActionDetail> details = new ArrayList<>(masked(() -> actionDetails(execution.action()), reportEntry));
        details.addAll(variables);
        execution.releaseMessage();
        return List.copyOf(details);
    }

    /**
     * Finds the variables that hold a value which is masked in the message of the same step. The value has another name
     * now, so the name of the variable does not tell that it is a secret. The message can be another one than it was when
     * the variable was set, so it is compared again.
     */
    private void findSecretVariables(NestedExecution execution, Message message, ReportEntry reportEntry) {
        Map<String, String> variables = execution.variables.texts();
        if (variables.isEmpty() || !isMasked()) {
            return;
        }

        MaskedMessage masked = new MaskedMessage(message, reportEntry.masker());
        variables.forEach((name, value) -> {
            if (masked.hides(name, value)) {
                execution.variables.secrets.add(name);
                reportEntry.addSecret(value);
            }
        });
    }

    private static List<TestActionDetail> actionDetails(TestAction action) {
        return action instanceof TestActionDetailsAware detailsAware ? detailsAware.getTestActionDetails() : List.of();
    }

    private static List<TestActionDetail> masked(Supplier<List<TestActionDetail>> source, ReportEntry reportEntry) {
        try {
            List<TestActionDetail> details = source.get();
            if (details == null || details.isEmpty()) {
                return List.of();
            }

            // masks first, so the cut can not remove the part of a value that identifies a secret
            ReportMasker masker = reportEntry.detailsMasker();
            return details.stream()
                    .filter(Objects::nonNull)
                    .map(detail -> new TestActionDetail(detail.getName(),
                            truncate(String.valueOf(masker.detail(detail.getName(), detail.getValue())))))
                    .toList();
        } catch (RuntimeException | Error e) {
            TestActionDetails.logFailure(e);
            return List.of();
        }
    }

    private static String truncate(String value) {
        if (value.length() <= MAX_DETAIL_LENGTH) {
            return value;
        }

        int end = Character.isHighSurrogate(value.charAt(MAX_DETAIL_LENGTH - 1)) ? MAX_DETAIL_LENGTH - 1 : MAX_DETAIL_LENGTH;
        return value.substring(0, end) + "... (truncated)";
    }

    @Override
    public void onTestActionSkipped(TestCase test, TestAction testAction) {
        TestRun run = getRun(test);
        if (run == null) {
            return;
        }

        ReportEntry reportEntry = run.reportEntry;
        boolean finalAction = finalActionsTests.contains(TestUtils.getTestId(test));
        TestActionResult skipped = new TestActionResult(testAction.getName(), topLevelPath(reportEntry, testAction, finalAction));
        skipped.setStatus(RESULT.SKIP);
        if (finalAction) {
            reportEntry.addFinalAction(skipped);
        } else {
            reportEntry.addAction(skipped);
        }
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
        synchronized (reportNames) {
            startRun(test);
        }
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
        TestRun run = getRun(context);
        if (run == null) {
            return;
        }

        NestedExecution execution = captureNestedExecution(run, container, action, RESULT.SUCCESS, null);
        if (action instanceof TestActionContainer) {
            run.suppressFailureCandidates(execution);
        }
        recordNestedAction(run, execution, context);
    }

    @Override
    public void onNestedActionFailed(TestActionContainer container, TestAction action, TestContext context, Throwable cause) {
        TestRun run = getRun(context);
        if (run == null) {
            return;
        }

        String error = Optional.ofNullable(cause.getMessage()).orElse("");
        recordNestedAction(run, captureNestedExecution(run, container, action, RESULT.FAILURE, error), context);
    }

    @Override
    public void onNestedActionStart(TestActionContainer container, TestAction action, TestContext context) {
        TestRun run = getRun(context);
        if (run == null) {
            return;
        }

        NestedExecution execution = new NestedExecution(container, action, run.findOrCreateParentExecution(container));
        run.open(execution);
        execution.start();
    }

    @Override
    public void onNestedActionSkipped(TestActionContainer container, TestAction action, TestContext context) {
        TestRun run = getRun(context);
        if (run == null) {
            return;
        }

        // a skipped action has no start callback, so an open execution of the same action belongs to another thread
        NestedExecution execution = new NestedExecution(container, action, run.findOrCreateParentExecution(container));
        execution.status = RESULT.SKIP;
        execution.validation = ValidationSnapshot.EMPTY;
        execution.resources = List.of();
        run.addNestedExecution(execution);
        recordNestedAction(run, execution, context);
    }

    @Override
    public void onContainerStart(TestActionContainer container, TestContext context) {
        TestRun run = getRun(context);
        NestedExecution loop = run == null ? null : run.findOpenExecution(container);
        if (loop != null) {
            loop.iterating = true;
        }
    }

    @Override
    public void onIterationStart(IteratingActionContainer container, int index, TestContext context) {
        TestRun run = getRun(context);
        if (run == null) {
            return;
        }

        NestedExecution loop = run.findOrCreateParentExecution(container);
        if (loop.thread != Thread.currentThread()) {
            run.addWorkerLoop(loop);
        }
        loop.startIteration(indexOf(run, container, context));
    }

    /** The index belongs to the iteration and not to the loop, which sets it again for each iteration. */
    private List<TestActionDetail> indexOf(TestRun run, IteratingActionContainer container, TestContext context) {
        if (!TestFlowReporterSettings.isVariablesEnabled()
                || !(container instanceof AbstractIteratingActionContainer loop)) {
            return List.of();
        }

        String text = VariableText.of(context.getVariables().get(loop.getIndexName()));
        return text == null ? List.of() : masked(
                () -> List.of(new TestActionDetail(VARIABLE_DETAIL_PREFIX + loop.getIndexName(), text)), run.reportEntry);
    }

    @Override
    public void onIterationSuccess(IteratingActionContainer container, int index, TestContext context) {
        endIteration(container, context, RESULT.SUCCESS);
    }

    @Override
    public void onIterationFailed(IteratingActionContainer container, int index, TestContext context, Throwable cause) {
        endIteration(container, context, RESULT.FAILURE);
    }

    private void endIteration(IteratingActionContainer container, TestContext context, RESULT status) {
        TestRun run = getRun(context);
        NestedExecution loop = run == null ? null : run.findOpenExecution(container);
        if (loop != null) {
            loop.endIteration(status);
        }
    }

    /**
     * Adds the variable to the step that sets it: the innermost one that runs in the current thread. A variable that no
     * step sets is not in the report, for example a global variable.
     */
    @Override
    public void onVariableSet(String name, Object value, TestContext context) {
        TestRun run = getRun(context);
        // Citrus itself sets variables with this prefix to find the reply of a message
        if (run == null || name.startsWith(MessageHeaders.MESSAGE_PREFIX)) {
            return;
        }

        ReportEntry reportEntry = run.reportEntry;
        String text = VariableText.of(value);
        NestedExecution execution = run.findRunningExecution();
        StepVariables variables = reportEntry.variablesOf(execution);
        if (reportEntry.isSecret(name) || variables.secrets.contains(name) || isSecretOfMessage(name, text, execution, reportEntry)) {
            reportEntry.addSecret(VariableText.ofSecret(value, context));
        }
        if (execution == null || !isIndex(name, execution.action())) {
            variables.set(name, text);
        }
    }

    /** Other steps that run at the same time can use the variable before this step ends. */
    private boolean isSecretOfMessage(String name, String text, NestedExecution execution, ReportEntry reportEntry) {
        return text != null && execution != null && isMasked() && messageOf(execution.action(), ValidationSnapshot.EMPTY)
                .map(message -> execution.masked(message, reportEntry).hides(name, text))
                .orElse(false);
    }

    private static boolean isMasked() {
        return TestFlowReporterSettings.isMaskEnabled() && CitrusLogSettings.isLogModifierEnabled();
    }

    /**
     * Masks a variable of the step that runs in the current thread, although the name of the variable does not tell that
     * it is a secret. Without such a step, for example in a wait action, only the following steps can show the value.
     */
    void maskVariable(String testId, String name) {
        TestRun run = runs.get(testId);
        if (run == null || !isMasked()) {
            return;
        }

        ReportEntry reportEntry = run.reportEntry;
        NestedExecution execution = run.findRunningExecution();
        StepVariables variables = reportEntry.variablesOf(execution);
        variables.secrets.add(name);
        reportEntry.addSecret(variables.texts().get(name));
    }

    /**
     * Gets the secrets that the given test run has used so far. The set grows while the test runs.
     */
    Set<String> secretsOf(String testId) {
        TestRun run = runs.get(testId);
        return run == null ? Set.of() : run.reportEntry.secrets;
    }

    /**
     * Finds the flow reporter that listens to the test with the given context.
     */
    static Optional<TestFlowReporter> of(TestContext context) {
        return context.getTestActionListeners() == null ? Optional.empty()
                : context.getTestActionListeners().getTestActionListeners().stream()
                        .filter(TestFlowReporter.class::isInstance)
                        .map(TestFlowReporter.class::cast)
                        .findFirst();
    }

    private static boolean isIndex(String variable, TestAction action) {
        return action instanceof AbstractIteratingActionContainer loop && variable.equals(loop.getIndexName());
    }

    /** Snapshots one execution before a reused action can overwrite its validation fields or resource. */
    private NestedExecution captureNestedExecution(TestRun run, TestActionContainer container, TestAction action,
            RESULT status, String error) {
        NestedExecution execution = run.findCurrentExecution(container, action);
        if (execution == null) {
            execution = new NestedExecution(container, action, run.findOrCreateParentExecution(container));
            run.open(execution);
        }

        execution.end(status);
        execution.error = error;
        execution.validation = error == null ? ValidationSnapshot.EMPTY : validationSnapshot(action);
        execution.resources = resourcesOf(action);
        execution.failureCandidate = error != null;
        execution.details = detailsOf(execution, messageOf(action, execution.validation), run.reportEntry);
        run.addNestedExecution(execution);
        run.close(execution);
        return execution;
    }

    private void recordNestedAction(TestRun run, NestedExecution execution, TestContext context) {
        TestPhase phase = lifecycleState.get(TestUtils.getTestId(context));
        if (phase == null) {
            return;
        }

        // Lifecycle actions render immediately; remove their record so it cannot leak into a later container.
        run.discardNestedExecution(execution);
        ReportEntry reportEntry = run.reportEntry;
        List<TestActionResult> targetList = phase == TestPhase.BEFORE_TEST
                ? reportEntry.getBeforeTestActions()
                : reportEntry.getAfterTestActions();
        String prefix = phase == TestPhase.BEFORE_TEST ? "beforeTest" : "afterTest";
        TestAction action = execution.action();
        String actionPath = "%s.%d.%s".formatted(prefix, targetList.size(), action.getName());
        TestActionResult tar = new TestActionResult(action.getName(), actionPath);
        applyExecution(tar, execution);
        targetList.add(tar);
        recordResources(reportEntry, execution.resources(), actionPath);

        if (execution.error() != null) {
            reportEntry.addFirstFailedAction(tar);
        }
    }

    /**
     * Starts the run of the given test case when it has not started yet and the report is enabled.
     */
    private TestRun startRun(TestCase test) {
        if (!isEnabled()) {
            return getRun(test);
        }
        return runs.computeIfAbsent(TestUtils.getTestId(test), testId -> {
            ReportEntry reportEntry = new ReportEntry(test.getName());
            reportEntry.testIdentity = identityOf(test);
            reportEntry.reportName = reportNames.assign(test, reportEntry.testIdentity);
            return new TestRun(reportEntry);
        });
    }

    private TestRun getRun(TestCase test) {
        return runs.get(TestUtils.getTestId(test));
    }

    private TestRun getRun(TestContext context) {
        return runs.get(TestUtils.getTestId(context));
    }

    private TestIdentity identityOf(TestCase test) {
        try {
            return test instanceof TestIdentityAware identityAware ? identityAware.getTestIdentity() : null;
        } catch (RuntimeException e) {
            logger.debug("Unable to read the test identity for the test flow report", e);
            return null;
        }
    }

    private void completeReportEntry(TestCase test) {
        if (test.getTestResult() != null) {
            TestRun run = getRun(test);
            if (run != null) {
                ReportEntry reportEntry = run.reportEntry;
                TestResult result = test.getTestResult();
                reportEntry.testResult = result;
                TestActionResult failedAction = reportEntry.getFirstFailedAction();
                if (result.isFailed() && failedAction != null) {
                    result = result.copy().withFailedAction(failedAction.getName(), failedAction.getPath());
                }

                reportEntry.setResult(result);
                synchronized (reportNames) {
                    // not when the reporter was cleared in the meantime, because another test can have the file name then
                    if (getRun(test) == run) {
                        flowReport.add(test.getName(), reportEntry);
                    }
                }
            }
        }
    }

    @Override
    public void onTestStart(TestCase test) {
        synchronized (reportNames) {
            TestRun run = startRun(test);
            if (run != null) {
                flowReport.add(test.getName(), run.reportEntry);
            }
        }
    }

    @Override
    public void onTestStart(TestCase test, TestContext context) {
        onTestStart(test);
        TestRun run = getRun(test);
        if (run != null) {
            ReportEntry reportEntry = run.reportEntry;
            reportEntry.setLogModifier(context.getLogModifier());
            // no event tells about variables that exist before the test, such as global variables
            context.getVariables().forEach((name, value) -> {
                if (reportEntry.isSecret(name)) {
                    reportEntry.addSecret(VariableText.ofSecret(value, context));
                }
            });
        }
    }

    @Override
    public void onTestSuccess(TestCase test) {
        completeReportEntry(test);
    }

    @Override
    public void onTestFailure(TestCase test, Throwable cause) {
        TestRun run = getRun(test);
        if (run != null) {
            logFlowReportLocation(run.reportEntry);
        }
        completeReportEntry(test);
    }

    @Override
    public void onTestEnd(TestCase test) {
        TestRun run = runs.remove(TestUtils.getTestId(test));
        if (run != null) {
            run.reportEntry.maskTestIdentity();
            run.reportEntry.variablesWithoutStep.clear();
        }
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
        synchronized (reportNames) {
            flowReport.clear();
            runs.clear();
            reportNames.clear();
        }
        finalActionsTests.clear();
        lifecycleState.clear();
    }

    /**
     * Report entries of all test runs in the order in which the tests have started.
     */
    public static class TestFlowReport {

        private final Set<ReportEntry> entries = new LinkedHashSet<>();

        /** The entry that was added last for each test name */
        private final Map<String, ReportEntry> latest = new HashMap<>();

        /**
         * Adds the entry to the entries of other tests with the same name.
         */
        public synchronized void add(String name, ReportEntry entry) {
            entries.add(entry);
            latest.put(name, entry);
        }

        /**
         * Gets the entry with the given name. When several tests have this name, it is the entry of the test that has
         * started or completed most recently.
         */
        public synchronized Optional<ReportEntry> get(String name) {
            return Optional.ofNullable(latest.get(name));
        }

        public synchronized ReportEntry getOrCreateNew(String name) {
            if (!latest.containsKey(name)) {
                add(name, new ReportEntry(name));
            }
            return latest.get(name);
        }

        /**
         * Replace the most recent report entry with the given name by a new empty entry.
         * @deprecated no longer used by the reporter, which creates a new report entry for each test run on test start.
         */
        @Deprecated(since = "5.3.0")
        public synchronized void reset(String name) {
            entries.remove(latest.get(name));
            add(name, new ReportEntry(name));
        }

        /**
         * Gets the entries of all tests, also of those with the same name.
         */
        public synchronized List<ReportEntry> getEntries() {
            return new ArrayList<>(entries);
        }

        public String toJson() {
            return new JsonStringBuilder()
                    .withArray()
                    .append(getEntries()
                            .stream()
                            .map(ReportEntry::toJson)
                            .collect(Collectors.joining(",")))
                    .closeArray()
                    .toString();
        }

        public String toYaml() {
            YamlNodeStringBuilder builder = new YamlStringBuilder(2).withArray();

            getEntries()
                    .stream()
                    .map(ReportEntry::toYaml)
                    .forEach(builder::append);

           return builder.closeArray().toString();
        }

        public synchronized void clear() {
            entries.clear();
            latest.clear();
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
        private volatile LogModifier logModifier;
        private volatile TestIdentity testIdentity;
        /** The result of this test, the same instance as in the test results */
        private volatile TestResult testResult;
        /** Name of the report files, without the ending */
        private volatile String reportName;
        /** The identity as the report shows it, null until the test ends */
        private volatile Map<String, String> maskedTestIdentity;
        /** Secrets that the test has used, kept until the test ends. A secret can get to other steps under any name. */
        private final Set<String> secrets = ConcurrentHashMap.newKeySet();
        /** Variables that threads without a step have set. The report does not show them, but they can be secrets. */
        private final Map<Thread, StepVariables> variablesWithoutStep = new ConcurrentHashMap<>();

        public ReportEntry(String name) {
            this.name = name;
        }

        public String getName() {
            return name;
        }

        String reportName() {
            return reportName != null ? reportName : TestFlowReportLocation.toSafeReportName(name);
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

        /**
         * Sets the log modifier that masks the secrets in this report entry. The default log modifier is used when there is none.
         */
        public void setLogModifier(LogModifier logModifier) {
            this.logModifier = logModifier;
        }

        private ReportMasker masker() {
            return TestFlowReporterSettings.isMaskEnabled() ? new ReportMasker(logModifier) : ReportMasker.NONE;
        }

        /** Masks the details of a step, which can have a secret of an earlier step. */
        private ReportMasker detailsMasker() {
            return TestFlowReporterSettings.isMaskEnabled() ? new ReportMasker(logModifier, secrets) : ReportMasker.NONE;
        }

        /** Masks the identity while the secrets of the test are still known. */
        private synchronized void maskTestIdentity() {
            maskedTestIdentity = testProperties();
            secrets.clear();
        }

        /**
         * Gets the known values of the test identity. The known secrets of the test are not searched in the unique id,
         * because a class or method name can contain the same text by chance.
         */
        private synchronized Map<String, String> testProperties() {
            if (maskedTestIdentity != null) {
                return maskedTestIdentity;
            }

            Map<String, String> properties = new LinkedHashMap<>();
            TestIdentity identity = testIdentity;
            if (identity != null) {
                ReportMasker masker = detailsMasker();
                properties.put("engine", identity.getEngine());
                properties.put("className", identity.getClassName());
                properties.put("methodName", identity.getMethodName());
                properties.put("displayName", (String) masker.detail("displayName", maskParameters(identity.getDisplayName())));
                properties.put("uniqueId", masker.text(identity.getUniqueId()));
                properties.values().removeIf(Objects::isNull);
            }
            return properties;
        }

        /** Masks the parameters in a display name by the same rule as the parameters in the test result. */
        private String maskParameters(String displayName) {
            if (displayName == null) {
                return null;
            }

            return DISPLAY_NAME_PARAMETER.matcher(displayName).replaceAll(parameter -> {
                if (!isSecret(parameter.group(1))) {
                    return Matcher.quoteReplacement(parameter.group());
                }
                String quote = parameter.group(3) == null ? "" : parameter.group(3);
                return Matcher.quoteReplacement(parameter.group(1) + parameter.group(2)
                        + quote + CitrusLogSettings.getLogMaskValue() + quote);
            });
        }

        /** Gets the variables of the given execution, or those of the current thread when it runs no step. */
        private StepVariables variablesOf(NestedExecution execution) {
            return execution == null
                    ? variablesWithoutStep.computeIfAbsent(Thread.currentThread(), thread -> new StepVariables())
                    : execution.variables;
        }

        /** Tells if the name of a variable identifies a secret. */
        private boolean isSecret(String variable) {
            return !"value".equals(masker().value(variable, "value"));
        }

        private void addSecret(String secret) {
            if (secret != null && secret.length() >= MIN_SECRET_LENGTH && !secret.isBlank()) {
                secrets.add(secret);
            }
        }

        public String toJson() {
            ReportMasker masker = masker();
            List<TestActionResult> beforeTestActions = List.copyOf(this.beforeTestActions);
            List<TestActionResult> actions = List.copyOf(this.actions);
            List<TestActionResult> finalActions = List.copyOf(this.finalActions);
            List<TestActionResult> afterTestActions = List.copyOf(this.afterTestActions);
            List<TestResourceResult> integrations = List.copyOf(this.integrations);
            List<TestResourceResult> containers = List.copyOf(this.containers);
            var builder = new JsonStringBuilder()
                .withObject()
                    .withPropertyEscaped("name", masker.text(name));

            Map<String, String> test = testProperties();
            if (!test.isEmpty()) {
                var testBuilder = builder.withProperty("test").withObject();
                test.forEach(testBuilder::withPropertyEscaped);
                testBuilder.closeObject();
            }

            builder.withProperty("result").append(Optional.ofNullable(result).map(it -> it.toJson(masker)).orElse("{}"));

            if (!integrations.isEmpty()) {
                builder.withProperty("integrations")
                        .withArray()
                            .append(integrations.stream().map(it -> it.toJson(masker)).collect(Collectors.joining(",")))
                        .closeArray();
            }

            if (!containers.isEmpty()) {
                builder.withProperty("containers")
                        .withArray()
                            .append(containers.stream().map(it -> it.toJson(masker)).collect(Collectors.joining(",")))
                        .closeArray();
            }

            if (!beforeTestActions.isEmpty()) {
                builder.withProperty("beforeTest")
                        .withArray()
                            .append(beforeTestActions.stream().map(it -> it.toJson(masker)).collect(Collectors.joining(",")))
                        .closeArray();
            }

            builder.withProperty("actions")
                        .withArray()
                            .append(actions.stream().map(it -> it.toJson(masker)).collect(Collectors.joining(",")))
                        .closeArray();

            if (!finalActions.isEmpty()) {
                builder.withProperty("finally")
                        .withArray()
                            .append(finalActions.stream().map(it -> it.toJson(masker)).collect(Collectors.joining(",")))
                        .closeArray();
            }

            if (!afterTestActions.isEmpty()) {
                builder.withProperty("afterTest")
                        .withArray()
                            .append(afterTestActions.stream().map(it -> it.toJson(masker)).collect(Collectors.joining(",")))
                        .closeArray();
            }

            return builder.closeObject().toString();
        }

        public String toYaml() {
            ReportMasker masker = masker();
            List<TestActionResult> beforeTestActions = List.copyOf(this.beforeTestActions);
            List<TestActionResult> actions = List.copyOf(this.actions);
            List<TestActionResult> finalActions = List.copyOf(this.finalActions);
            List<TestActionResult> afterTestActions = List.copyOf(this.afterTestActions);
            List<TestResourceResult> integrations = List.copyOf(this.integrations);
            List<TestResourceResult> containers = List.copyOf(this.containers);
            var builder = new YamlStringBuilder()
                .withPropertyEscaped("name", masker.text(name));

            Map<String, String> test = testProperties();
            if (!test.isEmpty()) {
                var testBuilder = builder.withObject("test");
                test.forEach(testBuilder::withPropertyEscaped);
                testBuilder.closeObject();
            }

            builder.withObject("result").append(Optional.ofNullable(result).map(it -> it.toYaml(masker)).orElse("{}")).closeObject();

            if (!integrations.isEmpty()) {
                builder.withObject("integrations")
                    .withArray()
                        .append(integrations.stream().map(it -> it.toYaml(masker)).toList())
                    .closeArray()
                    .closeObject();
            }

            if (!containers.isEmpty()) {
                builder.withObject("containers")
                    .withArray()
                        .append(containers.stream().map(it -> it.toYaml(masker)).toList())
                    .closeArray()
                    .closeObject();
            }

            if (!beforeTestActions.isEmpty()) {
                builder.withObject("beforeTest")
                    .withArray()
                        .append(beforeTestActions.stream().map(it -> it.toYaml(masker)).toList())
                    .closeArray()
                    .closeObject();
            }

            builder.withObject("actions")
                    .withArray()
                        .append(actions.stream().map(it -> it.toYaml(masker)).toList())
                    .closeArray()
                .closeObject();

            if (!finalActions.isEmpty()) {
                builder.withObject("finally")
                    .withArray()
                        .append(finalActions.stream().map(it -> it.toYaml(masker)).toList())
                    .closeArray()
                    .closeObject();
            }

            if (!afterTestActions.isEmpty()) {
                builder.withObject("afterTest")
                    .withArray()
                        .append(afterTestActions.stream().map(it -> it.toYaml(masker)).toList())
                    .closeArray()
                    .closeObject();
            }

            return builder.toString();
        }
    }
}
