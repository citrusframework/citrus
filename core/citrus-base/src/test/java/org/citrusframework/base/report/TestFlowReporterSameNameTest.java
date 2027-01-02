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

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import org.citrusframework.TestAction;
import org.citrusframework.TestActionResult;
import org.citrusframework.TestCaseMetaInfo;
import org.citrusframework.TestIdentity;
import org.citrusframework.TestResource;
import org.citrusframework.TestResourceAware;
import org.citrusframework.TestResult;
import org.citrusframework.base.DefaultTestCase;
import org.citrusframework.context.TestContext;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.report.TestReporters;
import org.citrusframework.report.TestResults;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Isolated;
import org.yaml.snakeyaml.Yaml;
import uk.org.webcompere.systemstubs.jupiter.SystemStub;
import uk.org.webcompere.systemstubs.jupiter.SystemStubsExtension;
import uk.org.webcompere.systemstubs.properties.SystemProperties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.citrusframework.base.report.FlowReportFixture.step;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Several tests with the same name share one reporter. Each test run keeps its own report.
 */
@Timeout(60)
@Isolated("Sets the JVM-wide flow report system properties")
@ExtendWith(SystemStubsExtension.class)
class TestFlowReporterSameNameTest {

    @SystemStub
    private SystemProperties systemProperties;

    @TempDir
    private Path directory;

    private final TestFlowReporter reporter = new TestFlowReporter();
    private final TestReporters reporters = new TestReporters();

    @BeforeEach
    void setUp() {
        systemProperties.set("citrus.test.flow.report.history", "false");
        reporter.setReportDirectory(directory.toString());
        reporters.addTestReporter(reporter);
    }

    @Test
    void keepsReportOfSameMethodInTwoClasses() {
        run("same", identity("a.OrderIT", "1"), step("first"));
        run("same", identity("b.OrderIT", "2"), step("second"));
        reporters.onFinishSuccess();

        assertThat(steps("same-flow.json")).containsExactly("first");
        assertThat(files()).hasSize(2).anySatisfy(file -> {
            assertThat(file).matches("same-[0-9a-f]{8}-flow\\.json");
            assertThat(steps(file)).containsExactly("second");
        });
    }

    @Test
    void keepsReportOfEachRunWithoutIdentity() {
        for (int run = 1; run <= 3; run++) {
            run("same", null, step("run" + run));
        }
        reporters.onFinishSuccess();

        assertThat(files().stream().map(this::steps)).containsExactlyInAnyOrder(List.of("run1"), List.of("run2"), List.of("run3"));
    }

    @Test
    void keepsFailedAttemptWhenTestRunsAgainAfterReportsAreWritten() {
        FlowReportFixture failed = run("same", identity("a.OrderIT", "1"), step("fail", context -> {
            throw new CitrusRuntimeException("boom");
        }));
        reporters.onFinishSuccess();
        reporters.onStart();
        run("same", identity("a.OrderIT", "1"), step("passed"));
        reporters.onFinishSuccess();

        assertThat(announced(failed)).isEqualTo(directory.resolve("same-flow.json").toAbsolutePath().toString());
        assertThat(result("same-flow.json")).containsEntry("result", "FAILURE");
        assertThat(files()).hasSize(2);
    }

    @Test
    void printsThePathOfTheWrittenReport() {
        List<FlowReportFixture> failed = new ArrayList<>();
        for (int run = 1; run <= 3; run++) {
            String message = "boom" + run;
            failed.add(run("same", null, step("fail", context -> {
                throw new CitrusRuntimeException(message);
            })));
        }
        reporters.onFinishSuccess();

        for (int run = 1; run <= 3; run++) {
            Path file = Path.of(announced(failed.get(run - 1)));
            assertThat(file).exists();
            assertThat((String) result(file.getFileName().toString()).get("errorMessage")).contains("boom" + run);
        }
    }

    @Test
    void keepsResultOfEachTest() {
        run("same", identity("a.OrderIT", "1"), step("fail", context -> {
            throw new CitrusRuntimeException("boom");
        }));
        run("same", identity("b.OrderIT", "2"), step("passed"));
        reporters.onFinishSuccess();

        assertThat(result("same-flow.json")).containsEntry("result", "FAILURE").containsKey("failedAction");
        assertThat(result(suffixedFile())).containsEntry("result", "SUCCESS").containsKey("duration");
    }

    @Test
    void skippedTestDoesNotChangeTheReportOfAnotherTest() {
        run("same", null, step("passed"));
        FlowReportFixture skipped = fixture("same", null, step("skipped"));
        TestCaseMetaInfo metaInfo = new TestCaseMetaInfo();
        metaInfo.setStatus(TestCaseMetaInfo.Status.DISABLED);
        skipped.test.setMetaInfo(metaInfo);
        skipped.execute();
        reporters.getTestResults().addResult(skipped.test.getTestResult());
        reporters.onFinishSuccess();

        assertThat(skipped.test.getTestResult().isSkipped()).isTrue();
        assertThat(files()).containsExactly("same-flow.json");
        assertThat(result("same-flow.json")).containsEntry("result", "SUCCESS");
    }

    @Test
    void unknownResultIsOnlyUsedForSingleReportWithoutResult() {
        reporter.onTestStart(fixture("alone", null).test);
        reporter.onTestStart(fixture("twice", null).test);
        reporter.onTestStart(fixture("twice", null).test);
        TestResults results = new TestResults();
        results.addResult(TestResult.success("alone", "FooTest"));
        results.addResult(TestResult.success("twice", "FooTest"));
        reporter.generateReport(results);

        assertThat(reporter.getFlowReport().get("alone").orElseThrow().getResult()).isNotNull();
        assertThat(reporter.getFlowReport().getEntries()).filteredOn(entry -> "twice".equals(entry.getName()))
                .hasSize(2).allSatisfy(entry -> assertThat(entry.getResult()).isNull());
    }

    @Test
    void keepsReportsOfTestsThatRunAtTheSameTime() throws Exception {
        int count = 20;
        CountDownLatch started = new CountDownLatch(count);
        ExecutorService executor = Executors.newFixedThreadPool(count);
        try {
            List<Future<?>> tests = new ArrayList<>();
            for (int index = 0; index < count; index++) {
                TestAction action = step("step" + index, context -> {
                    started.countDown();
                    await(started);
                });
                tests.add(executor.submit(() -> run("same", null, action)));
            }
            for (Future<?> test : tests) {
                test.get(30, TimeUnit.SECONDS);
            }
        } finally {
            executor.shutdownNow();
        }
        reporters.onFinishSuccess();

        assertThat(files()).hasSize(count).contains("same-flow.json");
        assertThat(files().stream().map(this::steps).distinct()).hasSize(count);
    }

    @Test
    void keepsTimestampedCopyOfEachTest() {
        systemProperties.set("citrus.test.flow.report.history", "true");
        run("same", null, step("first"));
        run("same", null, step("second"));
        reporters.onFinishSuccess();

        assertThat(files()).hasSize(4)
                .filteredOn(file -> file.matches("same(-[0-9a-f]{8}-2)?-flow-\\d+\\.json")).hasSize(2);
    }

    @Test
    void writesYamlReportOfEachTest() {
        systemProperties.set("citrus.test.flow.report.output", "json,yaml");
        FlowReportFixture first = run("same", null, step("first"));
        run("same", null, step("second"));
        assertThat(reporter.getReportPaths(first.test)).isEmpty();
        reporters.onFinishSuccess();

        assertThat(files()).hasSize(4).filteredOn(file -> file.endsWith(".yaml"))
                .extracting(this::steps).containsExactlyInAnyOrder(List.of("first"), List.of("second"));
    }

    @Test
    void keepsResourceOutputOfEachTest() {
        run("same", null, new ResourceAction("output 1"));
        run("same", null, new ResourceAction("output 2"));
        reporters.onFinishSuccess();

        assertThat(files()).filteredOn(file -> file.endsWith(".log")).hasSize(2)
                .extracting(this::read).containsExactlyInAnyOrder("output 1", "output 2");
    }

    @Test
    void writesReportsWithVeryLongNames() {
        systemProperties.set("citrus.test.flow.report.history", "true");
        run("x".repeat(300), null, new ResourceAction("output 1"));
        run("x".repeat(300), null, new ResourceAction("output 2"));
        reporters.onFinishSuccess();

        assertThat(files()).hasSize(6);
    }

    @Test
    void listsAllTestsInStartOrder() {
        run("b", null, step("first"));
        run("a", null, step("second"));
        run("b", null, step("third"));

        List<Map<String, Object>> reports = new Yaml().load(reporter.getJsonReport());
        assertThat(reports).extracting(report -> report.get("name")).containsExactly("b", "a", "b");
        assertThat(reporter.getFlowReport().get("b").orElseThrow().getActions())
                .extracting(TestActionResult::getName).containsExactly("third");
    }

    @Test
    void doesNotPrintPathOfTestThatStartedWithoutReport() {
        run("same", null, step("passed"));
        systemProperties.set("citrus.test.flow.report.enabled", "false");
        FlowReportFixture failed = run("same", null, step("fail", context -> {
            systemProperties.set("citrus.test.flow.report.enabled", "true");
            throw new CitrusRuntimeException("boom");
        }));
        reporters.onFinishSuccess();

        assertThat(failed.test.getTestResult().getCause().getSuppressed()).isEmpty();
        assertThat(files()).containsExactly("same-flow.json");
        assertThat(result("same-flow.json")).containsEntry("result", "SUCCESS");
    }

    @Test
    void skippedResultIsNotUsedForTestThatHasNotCompleted() {
        reporter.onTestStart(fixture("same", null).test);
        TestResults results = new TestResults();
        results.addResult(TestResult.skipped("same", "other.Class"));
        reporter.generateReport(results);

        assertThat(reporter.getFlowReport().get("same").orElseThrow().getResult()).isNull();
    }

    @Test
    void reportsDoNotShareFileWhenReporterIsClearedDuringTestStart() throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(3);
        try {
            for (int round = 0; round < 5000; round++) {
                CountDownLatch start = new CountDownLatch(1);
                List<Future<?>> tasks = new ArrayList<>();
                for (Runnable task : List.<Runnable>of(() -> reporter.onTestStart(named("same")), reporter::clear,
                        () -> reporter.onTestStart(named("same")))) {
                    tasks.add(executor.submit(() -> {
                        await(start);
                        task.run();
                    }));
                }
                start.countDown();
                for (Future<?> task : tasks) {
                    task.get(20, TimeUnit.SECONDS);
                }

                assertThat(reporter.getFlowReport().getEntries()).extracting(TestFlowReporter.ReportEntry::reportName)
                        .doesNotHaveDuplicates();
                reporter.clear();
            }
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void usesPlainNameAgainAfterClear() {
        run("same", null, step("first"));
        reporter.clear();
        run("same", null, step("second"));
        reporters.onFinishSuccess();

        assertThat(files()).containsExactly("same-flow.json");
        assertThat(steps("same-flow.json")).containsExactly("second");
    }

    private static DefaultTestCase named(String name) {
        DefaultTestCase test = new DefaultTestCase();
        test.setName(name);
        return test;
    }

    private FlowReportFixture fixture(String name, TestIdentity identity, TestAction... actions) {
        FlowReportFixture fixture = new FlowReportFixture(reporter, name, actions);
        fixture.test.setTestIdentity(identity);
        fixture.context.getTestListeners().addTestListener(reporters);
        return fixture;
    }

    private FlowReportFixture run(String name, TestIdentity identity, TestAction... actions) {
        return fixture(name, identity, actions).execute();
    }

    private static TestIdentity identity(String className, String uniqueId) {
        return TestIdentity.builder("junit-jupiter").className(className).methodName("create").uniqueId(uniqueId).build();
    }

    /** The path in the stack trace of a failed test. */
    private static String announced(FlowReportFixture failed) {
        return Arrays.stream(failed.test.getTestResult().getCause().getSuppressed())
                .map(Throwable::getMessage)
                .filter(message -> message.startsWith(TestFlowReportLocation.MESSAGE_PREFIX))
                .map(message -> message.substring(TestFlowReportLocation.MESSAGE_PREFIX.length()))
                .findFirst().orElseThrow();
    }

    private List<String> files() {
        try (Stream<Path> files = Files.list(directory)) {
            return files.map(file -> file.getFileName().toString()).sorted().toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private String suffixedFile() {
        return files().stream().filter(file -> !file.equals("same-flow.json")).findFirst().orElseThrow();
    }

    private String read(String file) {
        try {
            return Files.readString(directory.resolve(file));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private Map<String, Object> report(String file) {
        return new Yaml().load(read(file));
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> result(String file) {
        return (Map<String, Object>) report(file).get("result");
    }

    @SuppressWarnings("unchecked")
    private List<Object> steps(String file) {
        return ((List<Map<String, Object>>) report(file).get("actions")).stream().map(action -> action.get("name")).toList();
    }

    private static void await(CountDownLatch latch) {
        try {
            assertThat(latch.await(20, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CitrusRuntimeException(e);
        }
    }

    private record ResourceAction(String output) implements TestAction, TestResourceAware {
        @Override
        public void execute(TestContext context) {
            // the resource is enough
        }

        @Override
        public String getName() {
            return "start";
        }

        @Override
        public List<TestResource> getTestResources() {
            TestResource resource = mock(TestResource.class);
            when(resource.getKind()).thenReturn(TestResource.Kind.CONTAINER);
            when(resource.getName()).thenReturn("broker");
            when(resource.getOutput()).thenReturn(output);
            return List.of(resource);
        }
    }
}
