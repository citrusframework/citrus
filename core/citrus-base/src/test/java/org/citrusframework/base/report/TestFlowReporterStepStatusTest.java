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
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import org.citrusframework.TestAction;
import org.citrusframework.TestActionResult;
import org.citrusframework.TestResult.RESULT;
import org.citrusframework.container.Iterate;
import org.citrusframework.container.Parallel;
import org.citrusframework.container.RepeatOnErrorUntilTrue;
import org.citrusframework.container.Sequence;
import org.citrusframework.container.SequenceAfterTest;
import org.citrusframework.container.SequenceBeforeTest;
import org.citrusframework.context.TestContext;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.message.DefaultMessage;
import org.citrusframework.message.Message;
import org.citrusframework.message.MessageAwareTestAction;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.citrusframework.base.report.FlowReportFixture.step;

/**
 * Verifies the status, the start time and the duration of the steps in the flow report.
 */
@Timeout(30)
class TestFlowReporterStepStatusTest {

    @Test
    void reportsStatusAndTimesOfSteps() {
        Instant before = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        FlowReportFixture fixture = new FlowReportFixture("status",
                sleeping("slow", 60),
                failing("broken")).execute();
        Instant after = Instant.now();

        TestActionResult slow = fixture.action(0);
        assertThat(slow.getStatus()).isEqualTo(RESULT.SUCCESS);
        assertThat(slow.getStartTime()).isBetween(before, after);
        assertThat(slow.getDuration()).isBetween(Duration.ofMillis(55), Duration.between(before, after).plusMillis(5));

        TestActionResult broken = fixture.action(1);
        assertThat(broken.getStatus()).isEqualTo(RESULT.FAILURE);
        assertThat(broken.getError()).isEqualTo("broken failed");
        assertThat(broken.getStartTime()).isBetween(slow.getStartTime(), after);
        assertThat(broken.getDuration()).isNotNull();
    }

    @Test
    void writesStatusAndTimesToJsonAndYaml() {
        FlowReportFixture fixture = new FlowReportFixture("formats", sleeping("slow", 20), disabled("off")).execute();

        for (Map<String, Object> report : List.of(fixture.json(), fixture.yaml())) {
            List<Map<String, Object>> actions = actionsOf(report);
            assertThat(actions.get(0)).containsEntry("status", "SUCCESS");
            assertThat(Instant.parse((String) actions.get(0).get("startTime")))
                    .isEqualTo(fixture.action(0).getStartTime());
            assertThat((String) actions.get(0).get("startTime")).matches("\\d{4}-\\d\\d-\\d\\dT\\d\\d:\\d\\d:\\d\\d\\.\\d{3}Z");
            assertThat((Integer) actions.get(0).get("duration")).isGreaterThanOrEqualTo(10);
            assertThat(actions.get(1)).isEqualTo(Map.of("name", "off", "path", "actions.1.off", "status", "SKIP"));
        }
    }

    @Test
    void listsDisabledStepsAndKeepsPathsConsistent() {
        FlowReportFixture fixture = new FlowReportFixture("skipped",
                step("a"), disabled("off"), failing("broken"), step("never")).execute();

        assertThat(fixture.entry().getActions()).extracting(TestActionResult::getPath)
                .containsExactly("actions.0.a", "actions.1.off", "actions.2.broken");
        assertThat(fixture.entry().getActions()).extracting(TestActionResult::getStatus)
                .containsExactly(RESULT.SUCCESS, RESULT.SKIP, RESULT.FAILURE);
        TestActionResult skipped = fixture.action(1);
        assertThat(skipped.isSkipped()).isTrue();
        assertThat(skipped.isSuccess()).isFalse();
        assertThat(skipped.isFailed()).isFalse();
        assertThat(skipped.getStartTime()).isNull();
        assertThat(skipped.getDuration()).isNull();
        assertThat(fixture.entry().getResult().getFailedActionPath()).isEqualTo("actions.2.broken");
    }

    @Test
    void listsDisabledFinalSteps() {
        FlowReportFixture fixture = new FlowReportFixture("finally", step("a"));
        TestAction disabled = disabled("off");
        TestAction cleanup = step("cleanup");
        fixture.test.addFinalAction(() -> disabled);
        fixture.test.addFinalAction(() -> cleanup);
        fixture.execute();

        assertThat(fixture.entry().getFinalActions()).extracting(TestActionResult::getPath)
                .containsExactly("finally.0.off", "finally.1.cleanup");
        assertThat(fixture.entry().getFinalActions()).extracting(TestActionResult::getStatus)
                .containsExactly(RESULT.SKIP, RESULT.SUCCESS);
    }

    @Test
    void marksDisabledNestedStepsAsSkipped() {
        Sequence sequence = new Sequence.Builder().actions(step("a"), disabled("off"), failing("broken"), step("never")).build();
        FlowReportFixture fixture = new FlowReportFixture("nested", sequence).execute();

        TestActionResult container = fixture.action(0);
        assertThat(container.getStatus()).isEqualTo(RESULT.FAILURE);
        assertThat(container.getActions()).extracting(TestActionResult::getName).containsExactly("a", "off", "broken");
        assertThat(container.getActions()).extracting(TestActionResult::getStatus)
                .containsExactly(RESULT.SUCCESS, RESULT.SKIP, RESULT.FAILURE);
        assertThat(container.getActions().get(1).getStartTime()).isNull();
        assertThat(container.getActions().get(1).getDuration()).isNull();
        assertThat(container.getActions().get(2).getStartTime()).isNotNull();
        assertThat(container.getActions().get(2).getDuration()).isNotNull();
        assertThat(fixture.entry().getResult().getFailedActionPath()).isEqualTo("actions.0.sequential.actions.2.broken");
    }

    @Test
    void doesNotListStepsOfDisabledContainer() {
        AtomicBoolean disabled = new AtomicBoolean();
        Sequence sequence = new Sequence(new Sequence.Builder().actions(step("a"))) {
            @Override
            public boolean isDisabled(TestContext context) {
                return disabled.get();
            }
        };
        FlowReportFixture fixture = new FlowReportFixture("container-off",
                sequence, step("disable", context -> disabled.set(true)), sequence).execute();

        assertThat(fixture.action(0).getActions()).hasSize(1);
        assertThat(fixture.action(2).getStatus()).isEqualTo(RESULT.SKIP);
        assertThat(fixture.action(2).getActions()).isEmpty();
    }

    @Test
    void doesNotListStepsOfDisabledNestedContainer() {
        AtomicBoolean disabled = new AtomicBoolean();
        Sequence child = new Sequence(new Sequence.Builder().actions(step("a"))) {
            @Override
            public boolean isDisabled(TestContext context) {
                return disabled.get();
            }
        };
        Sequence parent = new Sequence.Builder()
                .actions(child, step("disable", context -> disabled.set(true)), child)
                .build();
        FlowReportFixture fixture = new FlowReportFixture("nested-container-off", parent).execute();

        assertThat(fixture.action(0).getActions().get(0).getActions()).hasSize(1);
        assertThat(fixture.action(0).getActions().get(2).getStatus()).isEqualTo(RESULT.SKIP);
        assertThat(fixture.action(0).getActions().get(2).getActions()).isEmpty();
    }

    @Test
    void doesNotShowMessageOfEarlierRunOnSkippedStep() {
        AtomicBoolean disabled = new AtomicBoolean();
        TestAction messageStep = new MessageStep(disabled);
        Sequence sequence = new Sequence.Builder().actions(messageStep).build();
        FlowReportFixture fixture = new FlowReportFixture("stale-message",
                messageStep, step("disable", context -> disabled.set(true)), messageStep, sequence).execute();

        assertThat(fixture.action(0).getMessage()).isNotNull();
        assertThat(fixture.action(2).getStatus()).isEqualTo(RESULT.SKIP);
        assertThat(fixture.action(2).getMessage()).isNull();
        assertThat(fixture.action(3).getActions().get(0).getStatus()).isEqualTo(RESULT.SKIP);
        assertThat(fixture.action(3).getActions().get(0).getMessage()).isNull();
    }

    @Test
    void listsDisabledStepsBeforeAndAfterTest() {
        FlowReportFixture fixture = new FlowReportFixture("lifecycle", step("a"));
        SequenceBeforeTest before = new SequenceBeforeTest();
        before.addTestAction(disabled("off"));
        before.addTestAction(sleeping("prepare", 20));
        SequenceAfterTest after = new SequenceAfterTest();
        after.addTestAction(disabled("off"));
        fixture.context.setBeforeTest(List.of(before));
        fixture.context.setAfterTest(List.of(after));
        fixture.execute();

        assertThat(fixture.entry().getBeforeTestActions()).extracting(TestActionResult::getPath)
                .containsExactly("beforeTest.0.off", "beforeTest.1.prepare");
        assertThat(fixture.entry().getBeforeTestActions()).extracting(TestActionResult::getStatus)
                .containsExactly(RESULT.SKIP, RESULT.SUCCESS);
        assertThat(fixture.entry().getBeforeTestActions().get(1).getDuration()).isGreaterThanOrEqualTo(Duration.ofMillis(10));
        assertThat(fixture.entry().getAfterTestActions()).extracting(TestActionResult::getStatus)
                .containsExactly(RESULT.SKIP);
    }

    @Test
    void namesFailedActionAfterSkippedBeforeTestAndFinalActions() {
        SequenceBeforeTest before = new SequenceBeforeTest();
        before.addTestAction(disabled("off"));
        before.addTestAction(failing("broken"));
        FlowReportFixture beforeFixture = new FlowReportFixture("before-failed", step("never"));
        beforeFixture.context.setBeforeTest(List.of(before));
        beforeFixture.execute();

        assertThat(beforeFixture.entry().getBeforeTestActions()).extracting(TestActionResult::getPath)
                .containsExactly("beforeTest.0.off", "beforeTest.1.broken");
        assertThat(beforeFixture.entry().getResult().getFailedActionPath()).isEqualTo("beforeTest.1.broken");

        FlowReportFixture finalFixture = new FlowReportFixture("final-failed", step("a"));
        finalFixture.test.addFinalAction(() -> disabled("off"));
        finalFixture.test.addFinalAction(() -> failing("broken"));
        finalFixture.execute();

        assertThat(finalFixture.entry().getFinalActions()).extracting(TestActionResult::getPath)
                .containsExactly("finally.0.off", "finally.1.broken");
        assertThat(finalFixture.entry().getResult().getFailedActionPath()).isEqualTo("finally.1.broken");
    }

    @Test
    void namesFailedAfterTestActionAfterSkippedAction() {
        SequenceAfterTest after = new SequenceAfterTest();
        after.addTestAction(disabled("off"));
        after.addTestAction(failing("broken"));
        FlowReportFixture fixture = new FlowReportFixture("after-failed", step("a"));
        fixture.context.setAfterTest(List.of(after));
        fixture.execute();

        assertThat(fixture.entry().getResult().isSuccess()).isTrue();
        assertThat(fixture.entry().getAfterTestActions()).extracting(TestActionResult::getPath)
                .containsExactly("afterTest.0.off", "afterTest.1.broken");
        assertThat(fixture.entry().getFirstFailedAction().getPath()).isEqualTo("afterTest.1.broken");
    }

    @Test
    void reportsStatusAndTimesOfIterations() {
        AtomicInteger runs = new AtomicInteger();
        RepeatOnErrorUntilTrue retry = new RepeatOnErrorUntilTrue.Builder()
                .until((index, context) -> index > 3)
                .autoSleep(Duration.ofMillis(100))
                .actions(sleeping("a", 30), step("b", context -> {
                    if (runs.incrementAndGet() == 1) {
                        throw new CitrusRuntimeException("first");
                    }
                }))
                .build();
        FlowReportFixture fixture = new FlowReportFixture("iterations", retry).execute();

        TestActionResult loop = fixture.action(0);
        List<TestActionResult> iterations = loop.getIterations();
        assertThat(loop.getStatus()).isEqualTo(RESULT.SUCCESS);
        assertThat(iterations).extracting(TestActionResult::getStatus).containsExactly(RESULT.FAILURE, RESULT.SUCCESS);
        assertThat(iterations).allSatisfy(iteration -> {
            assertThat(iteration.getDuration()).isGreaterThanOrEqualTo(iteration.getActions().get(0).getDuration());
            assertThat(iteration.getStartTime()).isBeforeOrEqualTo(iteration.getActions().get(0).getStartTime());
        });
        assertThat(Duration.between(iterations.get(0).getStartTime(), iterations.get(1).getStartTime()))
                .isGreaterThanOrEqualTo(Duration.ofMillis(120));
        assertThat(loop.getDuration()).isGreaterThanOrEqualTo(iterations.get(0).getDuration()
                .plus(iterations.get(1).getDuration()).plusMillis(90));

        for (Map<String, Object> report : List.of(fixture.json(), fixture.yaml())) {
            assertThat((List<?>) actionsOf(report).get(0).get("iterations")).allSatisfy(iteration ->
                    assertThat(((Map<?, ?>) iteration).keySet().stream().map(String::valueOf))
                            .containsExactly("name", "path", "status", "startTime", "duration", "details", "actions"));
        }
    }

    @Test
    void listsDisabledStepInsideIteration() {
        Iterate loop = new Iterate.Builder().times(2)
                .actions(disabled("off"), step("a"))
                .build();
        FlowReportFixture fixture = new FlowReportFixture("iteration-skip", loop).execute();

        TestActionResult result = fixture.action(0);
        assertThat(result.getStatus()).isEqualTo(RESULT.SUCCESS);
        assertThat(result.getIterations()).hasSize(2).allSatisfy(iteration -> {
            assertThat(iteration.getActions()).extracting(TestActionResult::getName).containsExactly("off", "a");
            assertThat(iteration.getActions()).extracting(TestActionResult::getStatus)
                    .containsExactly(RESULT.SKIP, RESULT.SUCCESS);
            assertThat(iteration.getActions().get(0).getStartTime()).isNull();
            assertThat(iteration.getActions().get(0).getDuration()).isNull();
        });
    }

    @Test
    void reportsIterationThatRunsWhenLoopTimesOutAsFailed() {
        CountDownLatch release = new CountDownLatch(1);
        Iterate loop = new Iterate.Builder().times(3).timeout(Duration.ofMillis(200))
                .actions(step("quick"), step("hanging", context -> await(release))).build();
        FlowReportFixture fixture = new FlowReportFixture("timeout", loop).execute();
        release.countDown();

        TestActionResult result = fixture.action(0);
        assertThat(result.getStatus()).isEqualTo(RESULT.FAILURE);
        assertThat(result.getDuration()).isGreaterThanOrEqualTo(Duration.ofMillis(190));
        assertThat(result.getIterations()).hasSize(1);
        TestActionResult iteration = result.getIterations().get(0);
        assertThat(iteration.getStatus()).isEqualTo(RESULT.FAILURE);
        assertThat(iteration.getStartTime()).isNotNull();
        assertThat(iteration.getDuration()).isNull();
        assertThat(iteration.getActions()).extracting(TestActionResult::getName).containsExactly("quick");
    }

    @Test
    void measuresSameStepInParallelBranches() {
        CyclicBarrier barrier = new CyclicBarrier(2);
        AtomicInteger runs = new AtomicInteger();
        TestAction shared = step("shared", context -> {
            meet(barrier);
            if (runs.incrementAndGet() == 1) {
                sleep(200);
            }
        });
        FlowReportFixture fixture = new FlowReportFixture("parallel",
                new Parallel.Builder().actions(shared, shared).build()).execute();

        TestActionResult container = fixture.action(0);
        assertThat(container.getActions()).extracting(TestActionResult::getStatus).containsOnly(RESULT.SUCCESS);
        assertThat(container.getActions()).extracting(TestActionResult::getDuration)
                .satisfiesOnlyOnce(duration -> assertThat(duration).isGreaterThanOrEqualTo(Duration.ofMillis(190)));
        assertThat(container.getDuration()).isGreaterThanOrEqualTo(Duration.ofMillis(190));
    }

    @Test
    void measuresEachRunOfReusedStep() {
        AtomicInteger runs = new AtomicInteger();
        TestAction reused = step("reused", context -> {
            if (runs.incrementAndGet() == 1) {
                sleep(150);
            }
        });
        FlowReportFixture fixture = new FlowReportFixture("reused", reused, reused).execute();

        assertThat(fixture.action(0).getDuration()).isGreaterThanOrEqualTo(Duration.ofMillis(140));
        assertThat(fixture.action(1).getDuration()).isNotNull();
        assertThat(fixture.action(1).getStartTime())
                .isAfterOrEqualTo(fixture.action(0).getStartTime().plusMillis(140));
    }

    @Test
    void hasNoTimesForStepThatFailsBeforeItStarts() {
        TestAction undecided = new TestAction() {
            @Override
            public void execute(TestContext context) {
                throw new IllegalStateException("must not run");
            }

            @Override
            public boolean isDisabled(TestContext context) {
                throw new CitrusRuntimeException("no endpoint");
            }

            @Override
            public String getName() {
                return "undecided";
            }
        };
        FlowReportFixture fixture = new FlowReportFixture("not-started", undecided).execute();

        assertThat(fixture.action(0).getStatus()).isEqualTo(RESULT.FAILURE);
        assertThat(fixture.action(0).getError()).isEqualTo("no endpoint");
        assertThat(fixture.action(0).getStartTime()).isNull();
        assertThat(fixture.action(0).getDuration()).isNull();
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> actionsOf(Map<String, Object> report) {
        return (List<Map<String, Object>>) report.get("actions");
    }

    private static TestAction failing(String name) {
        return step(name, context -> {
            throw new CitrusRuntimeException(name + " failed");
        });
    }

    private static TestAction sleeping(String name, long millis) {
        return step(name, context -> sleep(millis));
    }

    private static TestAction disabled(String name) {
        return new TestAction() {
            @Override
            public void execute(TestContext context) {
                // the framework calls disabled nested steps, too
            }

            @Override
            public boolean isDisabled(TestContext context) {
                return true;
            }

            @Override
            public String getName() {
                return name;
            }
        };
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await(20, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static void meet(CyclicBarrier barrier) {
        try {
            barrier.await(20, TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new CitrusRuntimeException(e);
        }
    }

    private record MessageStep(AtomicBoolean disabled) implements TestAction, MessageAwareTestAction {
        @Override
        public void execute(TestContext context) {
            // the message is always the same
        }

        @Override
        public boolean isDisabled(TestContext context) {
            return disabled.get();
        }

        @Override
        public String getName() {
            return "message";
        }

        @Override
        public Optional<Message> getMessage() {
            return Optional.of(new DefaultMessage("hello"));
        }
    }
}
