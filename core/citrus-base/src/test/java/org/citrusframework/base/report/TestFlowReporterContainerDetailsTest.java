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
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntConsumer;
import java.util.function.Predicate;

import com.sun.net.httpserver.HttpServer;
import org.citrusframework.TestAction;
import org.citrusframework.TestActionResult;
import org.citrusframework.TestResult.RESULT;
import org.citrusframework.condition.AbstractCondition;
import org.citrusframework.container.Conditional;
import org.citrusframework.container.Iterate;
import org.citrusframework.container.Parallel;
import org.citrusframework.container.RepeatOnErrorUntilTrue;
import org.citrusframework.container.RepeatUntilTrue;
import org.citrusframework.container.Wait;
import org.citrusframework.context.TestContext;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.message.DefaultMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Isolated;

import static org.assertj.core.api.Assertions.assertThat;
import static org.citrusframework.base.report.FlowReportFixture.step;

/**
 * Verifies that the flow report tells why a conditional, a loop or a wait action ended as it did.
 */
@Isolated("Depends on the JVM-wide flow report system properties and on short timeouts")
class TestFlowReporterContainerDetailsTest {

    private static final TestAction OK = step("ok");
    private static final TestAction BROKEN = step("broken", context -> {
        throw new CitrusRuntimeException("password=topsecret does not work");
    });

    @Test
    void conditionalShowsConditionAndResult() {
        FlowReportFixture fixture = new FlowReportFixture("conditional",
                new Conditional.Builder().when("${count} > 5").actions(OK).build(),
                new Conditional.Builder().when("1 = 1").actions(OK).build(),
                new Conditional.Builder().when("@contains('x')@").actions(OK).build());
        fixture.context.setVariable("count", "3");
        fixture.execute();

        assertThat(details(fixture.action(0))).containsExactly("condition=${count} > 5", "condition.resolved=3 > 5", "result=false");
        assertThat(details(fixture.action(1))).containsExactly("condition=1 = 1", "result=true");
        assertThat(details(fixture.action(2))).contains("condition=@contains('x')@", "result=false");
    }

    @Test
    void conditionalWithJavaConditionShowsResultOnly() {
        AtomicInteger evaluations = new AtomicInteger();
        FlowReportFixture fixture = new FlowReportFixture("javaConditional",
                new Conditional.Builder().when(context -> evaluations.incrementAndGet() == 1).actions(OK).build()).execute();

        assertThat(details(fixture.action(0))).containsExactly("result=true");
    }

    @Test
    void conditionalShowsConditionThatCannotBeEvaluated() {
        FlowReportFixture fixture = new FlowReportFixture("brokenConditional",
                new Conditional.Builder().when("${unknown} = 1").actions(OK).build(),
                OK).execute();

        assertThat(details(fixture.action(0))).containsExactly("condition=${unknown} = 1");

        fixture = new FlowReportFixture("brokenExpression",
                new Conditional.Builder().when("${value} what").actions(OK).build());
        fixture.context.setVariable("value", "1");
        fixture.execute();

        assertThat(details(fixture.action(0))).containsExactly("condition=${value} what", "condition.resolved=1 what");
    }

    @Test
    void conditionalMasksResolvedConditionWithSecretVariable() {
        FlowReportFixture fixture = new FlowReportFixture("secretConditional",
                new Conditional.Builder().when("${count} = ${password}").actions(OK).build(),
                new Conditional.Builder().when("citrus:absolute(${password}) = 1").actions(OK).build());
        fixture.context.setVariable("count", "3");
        fixture.context.setVariable("password", "471147");
        fixture.execute();

        assertThat(details(fixture.action(0))).containsExactly("condition=${count} = ${password}", "condition.resolved=****", "result=false");
        assertThat(details(fixture.action(1))).containsExactly("condition=citrus:absolute(${password}) = 1", "condition.resolved=****", "result=false");
        assertThat(fixture.entry().toJson()).doesNotContain("471147");
    }

    @Test
    void conditionalInLoopShowsResultOfEachIteration() {
        FlowReportFixture fixture = new FlowReportFixture("nestedConditional",
                new Iterate.Builder().condition("i <= 2").index("i")
                        .actions(new Conditional.Builder().when("${i} = 2").actions(OK).build()).build()).execute();

        List<TestActionResult> iterations = fixture.action(0).getIterations();
        assertThat(details(iterations.get(0).getActions().get(0))).containsExactly("condition=${i} = 2", "condition.resolved=1 = 2", "result=false");
        assertThat(details(iterations.get(1).getActions().get(0))).containsExactly("condition=${i} = 2", "condition.resolved=2 = 2", "result=true");
    }

    @Test
    void loopsEndByCondition() {
        FlowReportFixture fixture = new FlowReportFixture("loops",
                new Iterate.Builder().condition("i lt 4").actions(OK).build(),
                new Iterate.Builder().condition("i lt 1").actions(OK).build(),
                new RepeatUntilTrue.Builder().until("i gt 2").actions(OK).build(),
                new RepeatUntilTrue.Builder().until((index, context) -> index > 3).actions(OK).build()).execute();

        assertThat(details(fixture.action(0))).containsExactly("condition=i lt 4", "attempts=3", "endReason=condition");
        assertThat(details(fixture.action(1))).containsExactly("condition=i lt 1", "attempts=0", "endReason=condition");
        assertThat(details(fixture.action(2))).containsExactly("condition=i gt 2", "attempts=2", "endReason=condition");
        assertThat(details(fixture.action(3))).containsExactly("attempts=3", "endReason=condition");
    }

    @Test
    void loopEndsByError() {
        assertThat(details(run(new Iterate.Builder().condition("i lt 4").actions(OK, BROKEN).build())))
                .containsExactly("condition=i lt 4", "attempts=1", "endReason=error");
        assertThat(details(run(new RepeatUntilTrue.Builder().until("i gt 2").actions(BROKEN).build())))
                .containsExactly("condition=i gt 2", "attempts=1", "endReason=error");
    }

    @Test
    void retryEndsBySuccess() {
        AtomicInteger calls = new AtomicInteger();
        TestAction second = step("second", context -> {
            if (calls.incrementAndGet() < 2) {
                throw new CitrusRuntimeException("not yet");
            }
        });

        assertThat(details(run(retry("i gt 5").actions(second).build())))
                .containsExactly("condition=i gt 5", "attempts=2", "endReason=success");
    }

    @Test
    void retryIsExhausted() {
        assertThat(details(run(retry("i gt 3").actions(BROKEN).build())))
                .containsExactly("condition=i gt 3", "attempts=3", "endReason=exhausted");
    }

    @Test
    void retryEndsByConditionWhenItNeverRan() {
        assertThat(details(run(retry("i gt 0").actions(BROKEN).build())))
                .containsExactly("condition=i gt 0", "attempts=0", "endReason=condition");
    }

    @Test
    void retryEndsByErrorThatIsNotRetried() {
        TestAction bug = step("bug", context -> {
            throw new IllegalStateException("bug");
        });

        assertThat(details(run(retry("i gt 3").actions(bug).build())))
                .containsExactly("condition=i gt 3", "attempts=1", "endReason=error");
    }

    @Test
    void failureInLoopWithTimeoutIsNoTimeout() {
        TestActionResult loop = run(new Iterate.Builder().condition("i lt 4").timeout(Duration.ofSeconds(20)).actions(BROKEN).build());

        // the failure of the test stays the same
        assertThat(loop.getError()).contains("Iteration reached timeout!");
        assertThat(details(loop)).containsExactly("condition=i lt 4", "attempts=1", "endReason=error",
                "error=" + CitrusRuntimeException.class.getName() + ": password=****");

        assertThat(details(run(retry("i gt 2").timeout(Duration.ofSeconds(20)).actions(BROKEN).build())))
                .startsWith("condition=i gt 2", "attempts=2", "endReason=exhausted").hasSize(4);
        assertThat(details(run(retry("i gt 2").timeout(Duration.ofSeconds(20)).actions(OK).build())))
                .containsExactly("condition=i gt 2", "attempts=1", "endReason=success");
    }

    @Test
    void loopEndsByTimeout() {
        CountDownLatch release = new CountDownLatch(1);
        try {
            TestActionResult loop = run(new Iterate.Builder().condition("i lt 4").timeout(Duration.ofMillis(300))
                    .actions(step("hanging", context -> await(release, "2".equals(context.getVariable("i"))))).build());

            assertThat(loop.getStatus()).isEqualTo(RESULT.FAILURE);
            assertThat(details(loop)).containsExactly("condition=i lt 4", "attempts=2", "endReason=timeout");
        } finally {
            release.countDown();
        }
    }

    @Test
    void loopCountsAttemptsOfEachExecution() {
        TestAction loop = new Iterate.Builder().condition("i lt 3").index("i").actions(OK).build();

        FlowReportFixture fixture = new FlowReportFixture("reused", loop, loop).execute();

        assertThat(details(fixture.action(0))).contains("attempts=2");
        assertThat(details(fixture.action(1))).contains("attempts=2");
    }

    @Test
    void loopsInParallelKeepTheirDetails() {
        FlowReportFixture fixture = new FlowReportFixture("parallelLoops", new Parallel.Builder().actions(
                new Iterate.Builder().condition("a lt 3").index("a").actions(OK).build(),
                new Iterate.Builder().condition("b lt 5").index("b").actions(OK).build()).build()).execute();

        assertThat(fixture.action(0).getActions()).extracting(TestFlowReporterContainerDetailsTest::details).containsExactlyInAnyOrder(
                List.of("condition=a lt 3", "attempts=2", "endReason=condition"),
                List.of("condition=b lt 5", "attempts=4", "endReason=condition"));
    }

    @Test
    void waitForHttpShowsLastStatus() throws IOException {
        Queue<Integer> statuses = new ConcurrentLinkedQueue<>(List.of(503, 204));
        withServer(statuses, port -> {
            List<String> details = details(run(Wait.Builder.waitFor().http()
                    .url("http://localhost:" + port + "/health?password=topsecret&a=b").status(204).method("GET").timeout(5000L)
                    .interval(200L).milliseconds(5000L).build()));

            assertThat(withoutWaitedTime(details)).containsExactly("condition=http",
                    "url=http://localhost:" + port + "/health?password=****&a=b", "expectedStatus=204", "method=GET",
                    "lastStatus=204", "attempts=2");
            assertThat(waitedTime(details)).isBetween(150L, 5000L);
        });
    }

    @Test
    void failedWaitForHttpShowsLastStatus() throws IOException {
        withServer(new ConcurrentLinkedQueue<>(), port -> {
            TestActionResult result = run(Wait.Builder.waitFor().http().url("http://localhost:" + port)
                    .timeout(5000L).interval(200L).milliseconds(400L).build());

            assertThat(result.getStatus()).isEqualTo(RESULT.FAILURE);
            assertThat(withoutWaitedTime(details(result))).containsExactly("condition=http", "url=http://localhost:" + port,
                    "expectedStatus=200", "method=HEAD", "lastStatus=503", "attempts=2");
            assertThat(waitedTime(details(result))).isGreaterThanOrEqualTo(350L);
        });
    }

    @Test
    void waitForHttpShowsConnectionError() throws IOException {
        AtomicInteger closedPort = new AtomicInteger();
        withServer(new ConcurrentLinkedQueue<>(), closedPort::set);

        List<String> details = details(run(Wait.Builder.waitFor().http().url("http://user:topsecret@localhost:" + closedPort)
                .interval(200L).milliseconds(200L).build()));

        assertThat(withoutWaitedTime(details)).contains("url=http://****@localhost:" + closedPort, "attempts=1")
                .anyMatch(detail -> detail.startsWith("lastError=java.net.ConnectException"))
                .noneMatch(detail -> detail.startsWith("lastStatus"));
    }

    @Test
    void waitShowsCheckThatDidNotFinish() {
        CountDownLatch release = new CountDownLatch(1);
        try {
            List<String> details = details(run(Wait.Builder.waitFor().execution()
                    .action(step("hanging", context -> await(release, true)))
                    .interval(100L).milliseconds(100L).build()));

            assertThat(withoutWaitedTime(details)).containsExactly("condition=action", "action=hanging",
                    "lastState=no result within 100 ms", "attempts=1");
        } finally {
            release.countDown();
        }
    }

    @Test
    void lateCheckDoesNotChangeTheReport() throws InterruptedException {
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch finished = new CountDownLatch(1);
        AtomicInteger calls = new AtomicInteger();
        TestAction action = step("late", context -> {
            if (calls.incrementAndGet() == 1) {
                await(release, true);
                finished.countDown();
                throw new CitrusRuntimeException("too late");
            }
        });
        TestAction afterwards = step("afterwards", context -> {
            release.countDown();
            await(finished, true);
        });

        FlowReportFixture fixture = new FlowReportFixture("late",
                Wait.Builder.waitFor().execution().action(action).interval(200L).milliseconds(2000L).build(), afterwards).execute();

        assertThat(withoutWaitedTime(details(fixture.action(0)))).containsExactly("condition=action", "action=late",
                "lastState=completed", "attempts=2");
    }

    @Test
    void waitForActionShowsLastError() {
        assertThat(withoutWaitedTime(details(run(Wait.Builder.waitFor().execution().action(BROKEN)
                .interval(100L).milliseconds(100L).build())))).containsExactly("condition=action", "action=broken", "lastState=failed",
                "lastError=" + CitrusRuntimeException.class.getName() + ": password=****", "attempts=1");
    }

    @Test
    void waitForFileShowsPathAndState(@TempDir Path directory) throws IOException {
        Path file = Files.createFile(directory.resolve("done.txt"));
        FlowReportFixture fixture = new FlowReportFixture("files",
                Wait.Builder.waitFor().file().path("${dir}/done.txt").interval(100L).milliseconds(100L).build(),
                Wait.Builder.waitFor().file().resource(directory.toFile()).interval(100L).milliseconds(100L).build());
        fixture.context.setVariable("dir", directory.toString());
        fixture.execute();

        assertThat(withoutWaitedTime(details(fixture.action(0)))).containsExactly("condition=file", "file=" + file,
                "lastState=found", "attempts=1");
        assertThat(withoutWaitedTime(details(fixture.action(1)))).containsExactly("condition=file", "file=" + directory,
                "lastState=not a file", "attempts=1");
        assertThat(withoutWaitedTime(details(run(Wait.Builder.waitFor().file().path(directory + "/other.txt")
                .interval(100L).milliseconds(100L).build())))).contains("file=" + directory + "/other.txt", "attempts=1")
                .anyMatch(detail -> detail.startsWith("lastError=") && detail.endsWith("does not exist"));
    }

    @Test
    void waitForMessageShowsNameAndState() {
        FlowReportFixture fixture = new FlowReportFixture("messages",
                Wait.Builder.waitFor().message().name("${order}").interval(100L).milliseconds(100L).build(),
                Wait.Builder.waitFor().message().name("other").interval(100L).milliseconds(100L).build());
        fixture.context.setVariable("order", "order-1");
        fixture.context.getMessageStore().storeMessage("order-1", new DefaultMessage("x"));
        fixture.execute();

        assertThat(withoutWaitedTime(details(fixture.action(0)))).containsExactly("condition=message", "message=order-1",
                "lastState=found", "attempts=1");
        assertThat(withoutWaitedTime(details(fixture.action(1)))).containsExactly("condition=message", "message=other",
                "lastState=missing", "attempts=1");
    }

    @Test
    void waitForCustomConditionShowsNameAndResult() {
        assertThat(withoutWaitedTime(details(run(Wait.Builder.waitFor().condition(new CustomCondition(context -> false))
                .interval(100L).milliseconds(200L).build()))))
                .containsExactly("condition=custom", "lastState=not satisfied", "attempts=2");
        assertThat(withoutWaitedTime(details(run(Wait.Builder.waitFor().condition(new CustomCondition(context -> {
            throw new IllegalStateException("password=topsecret");
        })).interval(100L).milliseconds(100L).build()))))
                .containsExactly("condition=custom", "lastError=java.lang.IllegalStateException: password=****", "attempts=1");
    }

    @Test
    void errorWithoutDescriptionDoesNotChangeTheTest() {
        TestAction failing = step("failing", context -> {
            throw new CitrusRuntimeException("x") {
                @Override
                public String toString() {
                    throw new UnsupportedOperationException("no description");
                }
            };
        });

        TestActionResult result = run(Wait.Builder.waitFor().execution().action(failing).interval(100L).milliseconds(100L).build());

        assertThat(result.getError()).contains("Failed to check test action condition");
        assertThat(details(result)).contains("lastState=failed", "attempts=1");
    }

    @Test
    void waitShowsConditionWhenTheTimeIsInvalid() {
        assertThat(withoutWaitedTime(details(run(Wait.Builder.waitFor().message().name("x").milliseconds("abc").build()))))
                .containsExactly("condition=message", "attempts=0");
    }

    private static final class CustomCondition extends AbstractCondition {

        private final Predicate<TestContext> logic;

        private CustomCondition(Predicate<TestContext> logic) {
            super("custom");
            this.logic = logic;
        }

        @Override
        public boolean isSatisfied(TestContext context) {
            return logic.test(context);
        }

        @Override
        public String getSuccessMessage(TestContext context) {
            return "ok";
        }

        @Override
        public String getErrorMessage(TestContext context) {
            return "not ok";
        }
    }

    private static RepeatOnErrorUntilTrue.Builder retry(String condition) {
        return new RepeatOnErrorUntilTrue.Builder().until(condition).autoSleep(Duration.ZERO);
    }

    private static TestActionResult run(TestAction action) {
        return new FlowReportFixture("details", action).execute().action(0);
    }

    /** Answers with the given statuses and with 503 when there are no more */
    private static void withServer(Queue<Integer> statuses, IntConsumer logic) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            Integer status = statuses.poll();
            exchange.sendResponseHeaders(status == null ? 503 : status, -1);
            exchange.close();
        });
        server.start();
        try {
            logic.accept(server.getAddress().getPort());
        } finally {
            server.stop(0);
        }
    }

    private static void await(CountDownLatch latch, boolean condition) {
        if (condition) {
            try {
                latch.await();
            } catch (InterruptedException e) {
                // a check that does not react to the end of the wait action
                try {
                    latch.await();
                } catch (InterruptedException again) {
                    Thread.currentThread().interrupt();
                }
            }
        }
    }

    private static List<String> details(TestActionResult result) {
        return result.getDetails().stream().map(detail -> detail.getName() + "=" + detail.getValue()).toList();
    }

    private static List<String> withoutWaitedTime(List<String> details) {
        assertThat(details).anyMatch(detail -> detail.matches("waitedTime=\\d+ ms"));
        return details.stream().filter(detail -> !detail.startsWith("waitedTime=")).toList();
    }

    private static long waitedTime(List<String> details) {
        return details.stream().filter(detail -> detail.startsWith("waitedTime="))
                .mapToLong(detail -> Long.parseLong(detail.replaceAll("\\D", ""))).findFirst().orElseThrow();
    }
}
