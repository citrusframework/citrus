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
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;

import org.citrusframework.AbstractTestContainerBuilder;
import org.citrusframework.TestAction;
import org.citrusframework.TestActionDetail;
import org.citrusframework.TestActionResult;
import org.citrusframework.actions.AbstractTestAction;
import org.citrusframework.actions.ApplyTestBehaviorAction;
import org.citrusframework.actions.CreateVariablesAction;
import org.citrusframework.actions.EchoAction;
import org.citrusframework.actions.ReceiveMessageAction;
import org.citrusframework.container.Async;
import org.citrusframework.container.AbstractActionContainer;
import org.citrusframework.container.Iterate;
import org.citrusframework.container.Parallel;
import org.citrusframework.container.RepeatOnErrorUntilTrue;
import org.citrusframework.container.Sequence;
import org.citrusframework.container.SequenceAfterTest;
import org.citrusframework.container.SequenceBeforeTest;
import org.citrusframework.container.Template;
import org.citrusframework.context.TestContext;
import org.citrusframework.endpoint.direct.DirectEndpoint;
import org.citrusframework.endpoint.direct.DirectEndpointConfiguration;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.message.DefaultMessage;
import org.citrusframework.message.DefaultMessageQueue;
import org.citrusframework.message.MessageQueue;
import org.citrusframework.variable.MessageHeaderVariableExtractor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.parallel.Isolated;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import uk.org.webcompere.systemstubs.jupiter.SystemStub;
import uk.org.webcompere.systemstubs.jupiter.SystemStubsExtension;
import uk.org.webcompere.systemstubs.properties.SystemProperties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.citrusframework.base.report.FlowReportFixture.step;

/**
 * Verifies which step of the flow report shows a variable.
 */
@Timeout(30)
@Isolated("Sets the JVM-wide flow report system properties")
@ExtendWith(SystemStubsExtension.class)
class TestFlowReporterVariablesTest {

    @SystemStub
    private SystemProperties systemProperties;

    @Test
    void showsVariablesInOrderOfSetting() {
        FlowReportFixture fixture = new FlowReportFixture("order",
                new CreateVariablesAction.Builder().variable("orderId", "42").variable("customer", "joe").build(),
                step("none"),
                set("b", 2, "${a}", true)).execute();

        assertThat(details(fixture.action(0))).containsExactly("variables.orderId=42", "variables.customer=joe");
        assertThat(details(fixture.action(1))).isEmpty();
        assertThat(details(fixture.action(2))).containsExactly("variables.b=2", "variables.a=true");
    }

    @Test
    void showsDetailsOfActionFirst() {
        FlowReportFixture fixture = new FlowReportFixture("own-first", new AbstractTestAction() {
            @Override
            public void doExecute(TestContext context) {
                context.setVariable("orderId", "42");
                reportDetails().add("topic", "orders");
            }
        }).execute();

        assertThat(details(fixture.action(0))).containsExactly("topic=orders", "variables.orderId=42");
    }

    @Test
    void showsLastValueOfStep() {
        FlowReportFixture fixture = new FlowReportFixture("twice",
                set("a", "1", "b", "x", "a", "2"),
                set("a", "3"),
                set("a", "4", "a", new Object())).execute();

        assertThat(details(fixture.action(0))).containsExactly("variables.a=2", "variables.b=x");
        assertThat(details(fixture.action(1))).containsExactly("variables.a=3");
        assertThat(details(fixture.action(2))).isEmpty();
    }

    @Test
    void showsVariablesOfFailedStep() {
        FlowReportFixture fixture = new FlowReportFixture("failed", step("fail", context -> {
            context.setVariable("orderId", "42");
            throw new CitrusRuntimeException("failed");
        })).execute();

        assertThat(fixture.action(0).isFailed()).isTrue();
        assertThat(details(fixture.action(0))).containsExactly("variables.orderId=42");
    }

    @Test
    void showsVariableAtNestedStepOnly() {
        FlowReportFixture fixture = new FlowReportFixture("nested",
                new Sequence.Builder().actions(new Sequence.Builder().actions(set("a", "1")).build(), set("b", "2")).build()).execute();

        TestActionResult outer = fixture.action(0);
        TestActionResult inner = outer.getActions().get(0);
        assertThat(details(outer)).isEmpty();
        assertThat(details(inner)).isEmpty();
        assertThat(details(inner.getActions().get(0))).containsExactly("variables.a=1");
        assertThat(details(outer.getActions().get(1))).containsExactly("variables.b=2");
    }

    @Test
    void showsVariablesThatContainerSetsItself() {
        FlowReportFixture fixture = new FlowReportFixture("container", new SettingContainer(set("nested", "2"))).execute();

        assertThat(details(fixture.action(0))).containsExactly("variables.before=1", "variables.after=3");
        assertThat(details(fixture.action(0).getActions().get(0))).containsExactly("variables.nested=2");
    }

    @Test
    void doesNotMixVariablesOfParallelSteps() {
        CyclicBarrier barrier = new CyclicBarrier(2);
        Parallel parallel = new Parallel.Builder().actions(
                step("a", context -> setTogether(context, barrier, "a")),
                step("b", context -> setTogether(context, barrier, "b"))).build();
        FlowReportFixture fixture = new FlowReportFixture("parallel", parallel).execute();

        assertThat(details(fixture.action(0))).isEmpty();
        assertThat(fixture.action(0).getActions()).hasSize(2).allSatisfy(branch ->
                assertThat(details(branch)).containsExactly(
                        "variables.%s1=1".formatted(branch.getName()), "variables.%s2=2".formatted(branch.getName())));
    }

    @ParameterizedTest
    @ValueSource(longs = {0, 20_000})
    void showsIndexAtIteration(long timeout) {
        Iterate.Builder loop = new Iterate.Builder().condition("i lt= 2").index("i")
                .actions(new EchoAction.Builder().message("round").build(), set("square", "x"));
        if (timeout > 0) {
            loop.timeout(Duration.ofMillis(timeout));
        }
        FlowReportFixture fixture = new FlowReportFixture("loop", loop.build()).execute();

        TestActionResult result = fixture.action(0);
        assertThat(details(result)).containsExactly("condition=i lt= 2", "attempts=2", "endReason=condition");
        assertThat(result.getIterations()).extracting(TestFlowReporterVariablesTest::details)
                .containsExactly(List.of("variables.i=1"), List.of("variables.i=2"));
        assertThat(result.getIterations()).allSatisfy(iteration -> {
            assertThat(details(iteration.getActions().get(0))).containsExactly("message=round");
            assertThat(details(iteration.getActions().get(1))).containsExactly("variables.square=x");
        });
    }

    @Test
    void showsIndexOfNestedLoops() {
        Iterate inner = new Iterate.Builder().times(1).index("j").actions(step("a")).build();
        FlowReportFixture fixture = new FlowReportFixture("nested-loops",
                new Iterate.Builder().times(1).index("i").actions(inner).build()).execute();

        TestActionResult outerIteration = fixture.action(0).getIterations().get(0);
        TestActionResult innerLoop = outerIteration.getActions().get(0);
        assertThat(details(outerIteration)).containsExactly("variables.i=1");
        assertThat(details(innerLoop)).noneMatch(detail -> detail.startsWith("variables."));
        assertThat(details(innerLoop.getIterations().get(0))).containsExactly("variables.j=1");
    }

    @Test
    void showsStepThatSetsVariableWithNameOfIndex() {
        FlowReportFixture fixture = new FlowReportFixture("index-name",
                new Iterate.Builder().times(1).index("i").actions(set("i", "x")).build()).execute();

        TestActionResult iteration = fixture.action(0).getIterations().get(0);
        assertThat(details(iteration)).containsExactly("variables.i=1");
        assertThat(details(iteration.getActions().get(0))).containsExactly("variables.i=x");
    }

    @Test
    void showsVariablesOfEachAttempt() {
        RepeatOnErrorUntilTrue retry = new RepeatOnErrorUntilTrue.Builder().until("i = 4").index("i").autoSleep(Duration.ZERO)
                .actions(step("try", context -> context.setVariable("copy", context.getVariable("i"))),
                        new CreateVariablesAction.Builder().variable("bad", "${unknown}").build()).build();
        FlowReportFixture fixture = new FlowReportFixture("attempts", retry).execute();

        assertThat(fixture.action(0).getIterations())
                .extracting(iteration -> details(iteration.getActions().get(0)))
                .containsExactly(List.of("variables.copy=1"), List.of("variables.copy=2"), List.of("variables.copy=3"));
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void showsParametersOfTemplate(boolean globalContext) {
        Template template = new Template.Builder().templateName("greet").globalContext(globalContext)
                .parameter("user", "${name}").actions(set("greeting", "hello")).build();
        FlowReportFixture fixture = new FlowReportFixture("template", set("name", "joe"), template).execute();

        assertThat(details(fixture.action(1))).containsExactly("variables.user=joe");
        assertThat(details(fixture.action(1).getActions().get(0))).containsExactly("variables.greeting=hello");
    }

    @Test
    void showsVariablesThatBehaviorPublishes() {
        ApplyTestBehaviorAction behavior = new ApplyTestBehaviorAction.Builder()
                .behavior(runner -> runner.run(set("orderId", "42", "internal", "x")))
                .isolated().publish("orderId").build();
        FlowReportFixture fixture = new FlowReportFixture("behavior", behavior).execute();

        assertThat(details(fixture.action(0))).containsExactly("variables.orderId=42");
    }

    @Test
    void showsVariablesExtractedFromMessage() {
        MessageQueue queue = new DefaultMessageQueue("orders");
        queue.send(new DefaultMessage("hello").setHeader("operation", "create"));
        DirectEndpointConfiguration configuration = new DirectEndpointConfiguration();
        configuration.setQueue(queue);
        DirectEndpoint endpoint = new DirectEndpoint(configuration);
        endpoint.setName("orders");
        FlowReportFixture fixture = new FlowReportFixture("extract", new ReceiveMessageAction.Builder().endpoint(endpoint)
                .process(new MessageHeaderVariableExtractor.Builder().header("operation", "${kind}").build()).build()).execute();

        assertThat(details(fixture.action(0)))
                .containsExactly("endpoint.name=orders", "endpoint.direction=inbound", "endpoint.address=orders", "variables.kind=create");
    }

    @Test
    void showsVariablesBeforeAndAfterTestAndOfFinalActions() {
        FlowReportFixture fixture = new FlowReportFixture("lifecycle", step("a"));
        SequenceBeforeTest before = new SequenceBeforeTest();
        before.addTestAction(set("prepared", "1"));
        fixture.context.setBeforeTest(List.of(before));
        SequenceAfterTest after = new SequenceAfterTest();
        after.addTestAction(set("removed", "3"));
        fixture.context.setAfterTest(List.of(after));
        fixture.test.addFinalAction(() -> set("cleaned", "2"));
        fixture.execute();

        assertThat(details(fixture.entry().getBeforeTestActions().get(0))).containsExactly("variables.prepared=1");
        assertThat(details(fixture.entry().getFinalActions().get(0))).containsExactly("variables.cleaned=2");
        assertThat(details(fixture.entry().getAfterTestActions().get(0))).containsExactly("variables.removed=3");
    }

    @Test
    void showsVariablesOfAsyncSteps() {
        CountDownLatch finished = new CountDownLatch(1);
        Async.Builder steps = new Async.Builder().actions(set("a", "1")).successAction(step("finished", context -> finished.countDown()));
        // a step that ends after its container is not in the report
        Async async = new Async(steps) {
            @Override
            public void doExecute(TestContext context) {
                super.doExecute(context);
                try {
                    assertThat(finished.await(10, TimeUnit.SECONDS)).isTrue();
                } catch (InterruptedException e) {
                    throw new CitrusRuntimeException("Interrupted", e);
                }
            }
        };
        FlowReportFixture fixture = new FlowReportFixture("async", async).execute();

        assertThat(fixture.action(0).isSuccess()).isTrue();
        assertThat(details(fixture.action(0))).isEmpty();
        assertThat(fixture.json().toString()).contains("name=variables.a, value=1");
    }

    @Test
    void leavesOutVariablesThatNoStepSets() {
        FlowReportFixture fixture = new FlowReportFixture("no-step", step("a"), step("thread", context -> {
            Thread thread = new Thread(() -> context.setVariable("late", "1"));
            thread.start();
            join(thread);
        }), set("citrus_message_correlator_x", "id = '1'"));
        fixture.context.setVariable("global", "1");
        fixture.test.setVariableDefinitions(Map.of("ofTest", "2"));
        fixture.test.setParameters(new String[] {"parameter"}, new Object[] {"3"});
        fixture.execute();

        assertThat(fixture.entry().getActions()).hasSize(3).allSatisfy(action -> assertThat(details(action)).isEmpty());
        assertThat(fixture.context.getVariable("late")).isEqualTo("1");
    }

    @Test
    void cutsOffLongValues() {
        FlowReportFixture fixture = new FlowReportFixture("long", set("text", "a".repeat(3000))).execute();

        assertThat(details(fixture.action(0))).containsExactly("variables.text=" + "a".repeat(2048) + "... (truncated)");
    }

    @Test
    void writesVariablesToJsonAndYaml() {
        FlowReportFixture fixture = new FlowReportFixture("formats",
                new Iterate.Builder().times(1).index("i").actions(set("a.b", "say \"hi\"\n- x: 1")).build()).execute();

        for (Map<String, Object> report : List.of(fixture.json(), fixture.yaml())) {
            Map<?, ?> loop = (Map<?, ?>) ((List<?>) report.get("actions")).get(0);
            Map<?, ?> iteration = (Map<?, ?>) ((List<?>) loop.get("iterations")).get(0);
            Map<?, ?> step = (Map<?, ?>) ((List<?>) iteration.get("actions")).get(0);
            assertThat(iteration.get("details")).isEqualTo(List.of(Map.of("name", "variables.i", "value", "1")));
            assertThat(step.get("details")).isEqualTo(List.of(Map.of("name", "variables.a.b", "value", "say \"hi\"\n- x: 1")));
        }
    }

    @Test
    void leavesOutVariablesWhenDisabled() {
        systemProperties.set("citrus.test.flow.report.variables", "false");
        FlowReportFixture fixture = new FlowReportFixture("disabled",
                set("a", "1"), new Iterate.Builder().times(1).index("i").actions(new EchoAction.Builder().message("hello").build()).build()).execute();

        assertThat(details(fixture.action(0))).isEmpty();
        assertThat(details(fixture.action(1).getIterations().get(0))).isEmpty();
        assertThat(details(fixture.action(1).getIterations().get(0).getActions().get(0))).containsExactly("message=hello");
    }

    @Test
    void collectsNothingWhenReportIsDisabled() {
        systemProperties.set("citrus.test.flow.report.enabled", "false");
        FlowReportFixture fixture = new FlowReportFixture("report-disabled", set("a", "1")).execute();

        assertThat(fixture.context.getVariable("a")).isEqualTo("1");
        assertThat(fixture.reporter.getFlowReport().getEntries()).isEmpty();
    }

    static TestAction set(Object... namesAndValues) {
        return step("set", context -> {
            for (int i = 0; i < namesAndValues.length; i += 2) {
                context.setVariable((String) namesAndValues[i], namesAndValues[i + 1]);
            }
        });
    }

    static List<String> details(TestActionResult result) {
        return result.getDetails().stream().map(TestFlowReporterVariablesTest::text).toList();
    }

    private static String text(TestActionDetail detail) {
        return detail.getName() + "=" + detail.getValue();
    }

    private static void setTogether(TestContext context, CyclicBarrier barrier, String name) {
        meet(barrier);
        context.setVariable(name + "1", "1");
        meet(barrier);
        context.setVariable(name + "2", "2");
        meet(barrier);
    }

    private static void meet(CyclicBarrier barrier) {
        try {
            barrier.await(10, TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new CitrusRuntimeException("Steps did not run at the same time", e);
        }
    }

    private static void join(Thread thread) {
        try {
            thread.join();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Sets a variable before and after its nested actions. */
    private static final class SettingContainer extends AbstractActionContainer {

        private SettingContainer(TestAction nested) {
            super("setting", new Builder().actions(nested));
        }

        @Override
        public void doExecute(TestContext context) {
            context.setVariable("before", "1");
            actions.forEach(action -> executeAction(action.build(), context));
            context.setVariable("after", "3");
        }

        private static final class Builder extends AbstractTestContainerBuilder<SettingContainer, Builder> {
            @Override
            protected SettingContainer doBuild() {
                throw new UnsupportedOperationException();
            }
        }
    }
}
