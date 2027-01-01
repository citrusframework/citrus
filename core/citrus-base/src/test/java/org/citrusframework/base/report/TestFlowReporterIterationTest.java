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

import java.time.Duration;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import org.citrusframework.TestAction;
import org.citrusframework.TestActionBuilder;
import org.citrusframework.TestActionResult;
import org.citrusframework.TestResult.RESULT;
import org.citrusframework.api.container.IteratingActionContainer;
import org.citrusframework.container.Async;
import org.citrusframework.container.Conditional;
import org.citrusframework.container.Iterate;
import org.citrusframework.container.Parallel;
import org.citrusframework.container.RepeatOnErrorUntilTrue;
import org.citrusframework.container.RepeatUntilTrue;
import org.citrusframework.container.Sequence;
import org.citrusframework.context.TestContext;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.report.AbstractTestActionListener;
import org.citrusframework.report.TestActionContainerListener;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.citrusframework.base.report.FlowReportFixture.step;
import static org.citrusframework.base.report.FlowReportFixture.steps;
import static org.citrusframework.base.report.FlowReportFixture.stepsPerIteration;
import static org.citrusframework.base.report.FlowReportFixture.withoutTimes;

/**
 * Verifies that the flow report puts every step into the iteration that has executed it.
 */
@Timeout(30)
class TestFlowReporterIterationTest {

    @Test
    void groupsStepsByAttemptWhenAttemptsStopEarly() {
        FlowReportFixture fixture = new FlowReportFixture("early-stop",
                retry(3, step("a"), failing("b", 2), step("c"))).execute();

        TestActionResult retry = fixture.action(0);
        assertThat(retry.getIterations()).extracting(TestActionResult::getName).containsExactly("0", "1", "2");
        assertThat(retry.getIterations()).extracting(TestActionResult::getPath)
                .containsOnly("actions.0.repeat-on-error");
        assertThat(stepsPerIteration(retry)).containsExactly(
                List.of("0.a", "1.b"),
                List.of("2.a", "3.b"),
                List.of("4.a", "5.b", "6.c"));
        assertThat(retry.getIterations().get(0).getActions().get(1).getError()).isEqualTo("b-1");
        assertThat(retry.getIterations().get(1).getActions().get(1).getError()).isEqualTo("b-2");
        assertThat(retry.getIterations().get(2).getActions()).allMatch(TestActionResult::isSuccess);
        assertThat(fixture.entry().getResult().isSuccess()).isTrue();
    }

    @Test
    void writesSameIterationsToJsonAndYaml() {
        FlowReportFixture fixture = new FlowReportFixture("formats",
                retry(3, step("a"), failing("b", 1), step("c"))).execute();

        Map<String, Object> step = Map.of("name", "a", "path", "actions.0.repeat-on-error.actions.0.a", "status", "SUCCESS");
        for (Map<String, Object> report : List.of(fixture.json(), fixture.yaml())) {
            List<Map<String, Object>> iterations = iterationsOf(report);
            assertThat(iterations).hasSize(2);
            assertThat(iterations.get(0)).containsOnlyKeys("name", "path", "status", "details", "actions");
            assertThat((List<?>) iterations.get(0).get("actions")).hasSize(2).first().isEqualTo(step);
            assertThat((List<?>) iterations.get(1).get("actions")).hasSize(3);
        }
    }

    @Test
    void reportsFailedActionWhenAllAttemptsFail() {
        FlowReportFixture fixture = new FlowReportFixture("all-fail",
                retry(2, step("a"), failing("b", 9), step("c"))).execute();

        assertThat(stepsPerIteration(fixture.action(0))).containsExactly(
                List.of("0.a", "1.b"),
                List.of("2.a", "3.b"));
        assertThat(fixture.entry().getResult().getFailedActionName()).isEqualTo("b");
        assertThat(fixture.entry().getResult().getFailedActionPath())
                .isEqualTo("actions.0.repeat-on-error.actions.1.b");
    }

    @Test
    void groupsStepsOfLoopThatFailsInLaterIteration() {
        AtomicInteger runs = new AtomicInteger();
        Iterate loop = new Iterate.Builder().times(3).actions(
                step("a"),
                step("b", context -> {
                    if (runs.incrementAndGet() == 2) {
                        throw new CitrusRuntimeException("second");
                    }
                }),
                step("c")).build();
        FlowReportFixture fixture = new FlowReportFixture("iterate-fails", loop).execute();

        assertThat(stepsPerIteration(fixture.action(0))).containsExactly(
                List.of("0.a", "1.b", "2.c"),
                List.of("3.a", "4.b"));
        assertThat(fixture.entry().getResult().getFailedActionPath()).isEqualTo("actions.0.iterate.actions.4.b");
    }

    @Test
    void groupsStepsOfNestedLoopsThatReuseOneContainer() {
        RepeatOnErrorUntilTrue inner = retry(3, step("a"), failing("b", 1), step("c"));
        Iterate outer = new Iterate.Builder().times(2).actions(step("before"), inner).build();
        FlowReportFixture fixture = new FlowReportFixture("nested", outer).execute();

        TestActionResult outerResult = fixture.action(0);
        assertThat(stepsPerIteration(outerResult)).containsExactly(
                List.of("0.before", "1.repeat-on-error"),
                List.of("2.before", "3.repeat-on-error"));
        assertThat(stepsPerIteration(outerResult.getIterations().get(0).getActions().get(1))).containsExactly(
                List.of("0.a", "1.b"),
                List.of("2.a", "3.b", "4.c"));
        assertThat(stepsPerIteration(outerResult.getIterations().get(1).getActions().get(1))).containsExactly(
                List.of("0.a", "1.b", "2.c"));
    }

    /**
     * The timeout fails when the reporter searches all steps of the test for each inner container. The test does not
     * finish the test case, because this takes long for so many iterations, also without a reporter.
     */
    @Test
    @Timeout(30)
    void groupsStepsOfLongLoopWithInnerContainer() {
        int iterations = 20_000;
        Sequence inner = new Sequence.Builder().actions(step("a"), step("b")).build();
        FlowReportFixture fixture = new FlowReportFixture("long-loop",
                new Iterate.Builder().times(iterations).actions(inner).build());
        fixture.test.execute(fixture.context);

        List<TestActionResult> recorded = fixture.action(0).getIterations();
        assertThat(recorded).hasSize(iterations);
        assertThat(recorded).allSatisfy(iteration -> assertThat(iteration.getActions()).singleElement()
                .satisfies(sequence -> assertThat(steps(sequence)).containsExactly("0.a", "1.b")));
    }

    @Test
    void groupsStepsWhenSameContainerRunsTwiceInTest() {
        RepeatOnErrorUntilTrue retry = retry(3, step("a"), failing("b", 1), step("c"));
        FlowReportFixture fixture = new FlowReportFixture("reused", retry, retry).execute();

        assertThat(stepsPerIteration(fixture.action(0))).containsExactly(
                List.of("0.a", "1.b"),
                List.of("2.a", "3.b", "4.c"));
        assertThat(stepsPerIteration(fixture.action(1))).containsExactly(
                List.of("0.a", "1.b", "2.c"));
    }

    @Test
    void reportsNoIterationWhenReusedLoopDoesNotRunAgain() {
        AtomicInteger checks = new AtomicInteger();
        Iterate loop = new Iterate.Builder()
                .condition((index, context) -> checks.incrementAndGet() == 1)
                .actions(step("a"))
                .build();
        FlowReportFixture fixture = new FlowReportFixture("reused-empty", loop, loop).execute();

        assertThat(stepsPerIteration(fixture.action(0))).containsExactly(List.of("0.a"));
        assertThat(fixture.action(1).getIterations()).isEmpty();
        assertThat(fixture.action(1).getActions()).isEmpty();
    }

    @Test
    void keepsAttemptWithoutSteps() {
        AtomicInteger builds = new AtomicInteger();
        TestActionBuilder<TestAction> builder = () -> {
            if (builds.incrementAndGet() == 1) {
                throw new CitrusRuntimeException("can not build");
            }
            return step("a");
        };
        RepeatOnErrorUntilTrue retry = new RepeatOnErrorUntilTrue.Builder()
                .until((index, context) -> index > 3)
                .autoSleep(Duration.ZERO)
                .actions(builder)
                .build();
        FlowReportFixture fixture = new FlowReportFixture("no-steps", retry).execute();

        assertThat(stepsPerIteration(fixture.action(0))).containsExactly(List.of(), List.of("0.a"));
        for (Map<String, Object> report : List.of(fixture.json(), fixture.yaml())) {
            assertThat(iterationsOf(report)).hasSize(2);
            assertThat(iterationsOf(report).get(0))
                    .isEqualTo(Map.of("name", "0", "path", "actions.0.repeat-on-error", "status", "FAILURE",
                            "details", List.of(Map.of("name", "variables.i", "value", "1"))));
        }
    }

    @Test
    void doesNotRepeatStepsOfEarlierAttemptInContainerWithoutSteps() {
        AtomicInteger checks = new AtomicInteger();
        Conditional firstTimeOnly = new Conditional.Builder()
                .when(context -> checks.incrementAndGet() == 1)
                .actions(step("a"))
                .build();
        FlowReportFixture fixture = new FlowReportFixture("conditional",
                retry(3, firstTimeOnly, failing("b", 1))).execute();

        List<TestActionResult> attempts = fixture.action(0).getIterations();
        assertThat(steps(attempts.get(0).getActions().get(0))).containsExactly("0.a");
        assertThat(attempts.get(1).getActions().get(0).getActions()).isEmpty();
    }

    @Test
    void groupsStepsOfLoopInsideOtherContainer() {
        Sequence sequence = new Sequence.Builder()
                .actions(step("before"), retry(3, step("a"), failing("b", 1), step("c")), step("after"))
                .build();
        FlowReportFixture fixture = new FlowReportFixture("in-sequence", sequence).execute();

        TestActionResult result = fixture.action(0);
        assertThat(steps(result)).containsExactly("0.before", "1.repeat-on-error", "2.after");
        assertThat(stepsPerIteration(result.getActions().get(1))).containsExactly(
                List.of("0.a", "1.b"),
                List.of("2.a", "3.b", "4.c"));
    }

    @Test
    void groupsStepsOfParallelLoops() {
        CyclicBarrier barrier = new CyclicBarrier(2);
        FlowReportFixture fixture = new FlowReportFixture("parallel", new Parallel.Builder()
                .actions(
                        retry(3, meeting("a", barrier), failing("b", 1), step("c")),
                        retry(3, meeting("x", barrier), failing("y", 1)))
                .build()).execute();

        assertThat(fixture.action(0).getActions()).extracting(FlowReportFixture::stepsPerIteration)
                .containsExactlyInAnyOrder(
                        List.of(List.of("0.a", "1.b"), List.of("2.a", "3.b", "4.c")),
                        List.of(List.of("0.x", "1.y"), List.of("2.x", "3.y")));
    }

    @Test
    void groupsStepsOfParallelLoopsWithTimeout() {
        CyclicBarrier barrier = new CyclicBarrier(2);
        FlowReportFixture fixture = new FlowReportFixture("parallel-timeout", new Parallel.Builder()
                .actions(
                        retry(3, Duration.ofSeconds(20), meeting("a", barrier), failing("b", 1), step("c")),
                        retry(3, Duration.ofSeconds(20), meeting("x", barrier), failing("y", 1)))
                .build()).execute();

        assertThat(fixture.action(0).getActions()).extracting(FlowReportFixture::stepsPerIteration)
                .containsExactlyInAnyOrder(
                        List.of(List.of("0.a", "1.b"), List.of("2.a", "3.b", "4.c")),
                        List.of(List.of("0.x", "1.y"), List.of("2.x", "3.y")));
    }

    @Test
    void groupsStepsOfLoopWithTimeout() {
        FlowReportFixture fixture = new FlowReportFixture("timeout",
                retry(3, Duration.ofSeconds(20), step("a"), failing("b", 1), step("c"))).execute();

        assertThat(stepsPerIteration(fixture.action(0))).containsExactly(
                List.of("0.a", "1.b"),
                List.of("2.a", "3.b", "4.c"));
    }

    @Test
    void doesNotMixStepsOfTimedOutLoopIntoNextAttempt() {
        CountDownLatch timedOut = new CountDownLatch(1);
        CountDownLatch lateStepsDone = new CountDownLatch(1);
        AtomicInteger runs = new AtomicInteger();
        // each execution of the loop has its own worker thread
        Map<Thread, AtomicInteger> runsPerExecution = Collections.synchronizedMap(new LinkedHashMap<>());
        RepeatUntilTrue loop = new RepeatUntilTrue.Builder()
                .until((index, context) -> index > 2)
                .timeout(Duration.ofSeconds(1))
                .actions(step("slow", context -> {
                    int run = runs.incrementAndGet();
                    runsPerExecution.computeIfAbsent(Thread.currentThread(), key -> new AtomicInteger()).incrementAndGet();
                    if (run == 1) {
                        // first execution: blocks until the second execution of the loop is running
                        await(timedOut);
                    } else if (run == 2) {
                        // second execution: let the abandoned worker of the first execution run to its end
                        timedOut.countDown();
                        await(lateStepsDone);
                    }
                }))
                .build();
        AtomicInteger finishedIterations = new AtomicInteger();
        FlowReportFixture fixture = new FlowReportFixture("abandoned", retry(2, loop))
                .listener(new IterationListener() {
                    @Override
                    public void onIterationSuccess(IteratingActionContainer container, int index, TestContext context) {
                        if (container == loop && finishedIterations.incrementAndGet() == 1) {
                            lateStepsDone.countDown();
                        }
                    }
                }).execute();

        TestActionResult retry = fixture.action(0);
        assertThat(stepsPerIteration(retry)).containsExactly(List.of("0.repeat"), List.of("1.repeat"));
        TestActionResult first = retry.getIterations().get(0).getActions().get(0);
        assertThat(first.getError()).isEqualTo("Iteration reached timeout!");
        assertThat(first.getIterations()).hasSize(1);
        assertThat(first.getIterations().get(0).getStatus()).isEqualTo(RESULT.FAILURE);
        assertThat(first.getIterations().get(0).getDuration()).isNull();
        TestActionResult second = retry.getIterations().get(1).getActions().get(0);
        assertThat(second.isSuccess()).isTrue();
        assertThat(runsPerExecution).hasSize(2);
        List<Integer> expected = runsPerExecution.values().stream().map(AtomicInteger::get).toList();
        assertThat(first.getIterations()).hasSizeLessThanOrEqualTo(expected.get(0));
        assertThat(second.getIterations()).hasSize(expected.get(1))
                .allSatisfy(iteration -> assertThat(iteration.getActions()).hasSize(1));
    }

    @Test
    void ignoresLateStepsOfTimedOutLoopAfterTestEnd() {
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch lateStepDone = new CountDownLatch(1);
        AtomicBoolean stop = new AtomicBoolean();
        RepeatUntilTrue loop = new RepeatUntilTrue.Builder()
                .until((index, context) -> stop.get())
                .timeout(Duration.ofSeconds(1))
                .actions(step("slow", context -> await(release)))
                .build();
        FlowReportFixture fixture = new FlowReportFixture("late-after-end", loop)
                .listener(new IterationListener() {
                    @Override
                    public void onIterationSuccess(IteratingActionContainer container, int index, TestContext context) {
                        if (container == loop) {
                            lateStepDone.countDown();
                        }
                    }
                }).execute();

        String before = fixture.reporter.getJsonReport();
        stop.set(true);
        release.countDown();
        await(lateStepDone);

        assertThat(fixture.reporter.getFlowReport().getEntries()).hasSize(1);
        assertThat(fixture.reporter.getJsonReport()).isEqualTo(before);
    }

    @Test
    void loopInAsyncContainerDoesNotDisturbOtherLoop() {
        CountDownLatch asyncRunning = new CountDownLatch(1);
        CountDownLatch loopDone = new CountDownLatch(1);
        Async async = new Async.Builder()
                .actions(retry(3, step("x", context -> {
                    asyncRunning.countDown();
                    await(loopDone);
                }), failing("y", 1)))
                .build();
        FlowReportFixture fixture = new FlowReportFixture("async", async,
                step("wait", context -> await(asyncRunning)),
                retry(3, step("a"), failing("b", 1), step("c")),
                step("release", context -> loopDone.countDown())).execute();

        assertThat(stepsPerIteration(fixture.action(2))).containsExactly(
                List.of("0.a", "1.b"),
                List.of("2.a", "3.b", "4.c"));
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> iterationsOf(Map<String, Object> report) {
        return children(children((Map<String, Object>) withoutTimes(report), "actions").get(0), "iterations");
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> children(Map<String, Object> parent, String key) {
        return (List<Map<String, Object>>) parent.get(key);
    }

    private static RepeatOnErrorUntilTrue retry(int attempts, TestAction... actions) {
        return retry(attempts, null, actions);
    }

    private static RepeatOnErrorUntilTrue retry(int attempts, Duration timeout, TestAction... actions) {
        RepeatOnErrorUntilTrue.Builder builder = new RepeatOnErrorUntilTrue.Builder()
                .until((index, context) -> index > attempts)
                .autoSleep(Duration.ZERO)
                .actions(actions);
        if (timeout != null) {
            builder.timeout(timeout);
        }
        return builder.build();
    }

    /** Fails the given number of times and passes after that. */
    private static TestAction failing(String name, int failures) {
        AtomicInteger runs = new AtomicInteger();
        return step(name, context -> {
            int run = runs.incrementAndGet();
            if (run <= failures) {
                throw new CitrusRuntimeException(name + "-" + run);
            }
        });
    }

    /** Waits for the other loop in each attempt, so that both loops run at the same time. */
    private static TestAction meeting(String name, CyclicBarrier barrier) {
        return step(name, context -> {
            try {
                barrier.await(10, TimeUnit.SECONDS);
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Timeout while waiting for the other thread");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private abstract static class IterationListener extends AbstractTestActionListener
            implements TestActionContainerListener {
    }
}
