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
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import org.citrusframework.ReceivedMessageAware;
import org.citrusframework.TestAction;
import org.citrusframework.TestActionResult;
import org.citrusframework.TestActor;
import org.citrusframework.actions.ApplyTestBehaviorAction;
import org.citrusframework.actions.EchoAction;
import org.citrusframework.actions.FailAction;
import org.citrusframework.api.container.TestActionContainer;
import org.citrusframework.container.Catch;
import org.citrusframework.container.RepeatOnErrorUntilTrue;
import org.citrusframework.container.Sequence;
import org.citrusframework.container.Template;
import org.citrusframework.context.TestContext;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.message.DefaultMessage;
import org.citrusframework.message.Message;
import org.citrusframework.report.AbstractTestActionListener;
import org.citrusframework.report.TestActionContainerListener;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.citrusframework.base.report.FlowReportFixture.step;
import static org.citrusframework.base.report.FlowReportFixture.steps;
import static org.citrusframework.base.report.FlowReportFixture.withoutTimes;
import static org.citrusframework.base.report.FlowReportFixture.stepsPerIteration;

/**
 * Verifies that the flow report shows the steps inside templates.
 */
class TestFlowReporterTemplateTest {

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void reportsStepsOfTemplate(boolean globalContext) {
        FlowReportFixture fixture = new FlowReportFixture("success",
                template("greet", globalContext, step("a"), step("b")), step("after")).execute();

        assertThat(fixture.entry().getActions()).extracting(TestActionResult::getPath)
                .containsExactly("actions.0.template:greet", "actions.1.after");
        assertThat(steps(fixture.action(0))).containsExactly("0.a", "1.b");
        assertThat(fixture.action(0).getActions()).allMatch(TestActionResult::isSuccess);
        assertThat(fixture.entry().getResult().isSuccess()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void reportsFailedStepOfTemplateWithMessageAndValidation(boolean globalContext) {
        FlowReportFixture fixture = new FlowReportFixture("failure",
                template("greet", globalContext, step("a"), new FailingReceive(), step("never"))).execute();

        TestActionResult template = fixture.action(0);
        assertThat(template.getError()).isEqualTo("mismatch");
        assertThat(steps(template)).containsExactly("0.a", "1.receive");
        TestActionResult receive = template.getActions().get(1);
        assertThat(receive.getError()).isEqualTo("mismatch");
        assertThat(receive.getMessage().getPayload(String.class)).isEqualTo("actual");
        assertThat(receive.getExpected()).isEqualTo("expected");
        assertThat(receive.getActual()).isEqualTo("actual");
        assertThat(receive.getValidator()).isEqualTo("some-validator");
        assertThat(fixture.entry().getResult().getFailedActionName()).isEqualTo("receive");
        assertThat(fixture.entry().getResult().getFailedActionPath())
                .isEqualTo("actions.0.template:greet.actions.1.receive");
    }

    @Test
    void writesStepsOfTemplateToJsonAndYaml() {
        FlowReportFixture fixture = new FlowReportFixture("formats",
                template("greet", false, step("a"), fail("boom: \"1\""))).execute();

        assertThat(withoutTimes(fixture.json().get("actions"))).isEqualTo(greetWithError("boom: \"1\""));
        // texts in block style end with a line break
        assertThat(withoutTimes(fixture.yaml().get("actions"))).isEqualTo(greetWithError("boom: \"1\"\n"));
    }

    private static List<Map<String, Object>> greetWithError(String error) {
        return List.of(Map.of(
                "name", "template:greet",
                "path", "actions.0.template:greet",
                "status", "FAILURE",
                "error", error,
                "actions", List.of(
                        Map.of("name", "a", "path", "actions.0.template:greet.actions.0.a", "status", "SUCCESS"),
                        Map.of("name", "fail", "path", "actions.0.template:greet.actions.1.fail", "status", "FAILURE", "error", error))));
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void reportsStepsOfNestedTemplates(boolean globalContext) {
        Template inner = template("inner", globalContext, step("a"), fail("boom"));
        FlowReportFixture fixture = new FlowReportFixture("nested",
                template("outer", globalContext, step("before"), inner)).execute();

        TestActionResult outer = fixture.action(0);
        assertThat(steps(outer)).containsExactly("0.before", "1.template:inner");
        assertThat(steps(outer.getActions().get(1))).containsExactly("0.a", "1.fail");
        assertThat(fixture.entry().getResult().getFailedActionPath())
                .isEqualTo("actions.0.template:outer.actions.1.template:inner.actions.1.fail");
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void reportsContainerInsideTemplate(boolean globalContext) {
        Sequence sequence = new Sequence.Builder().actions(step("a"), fail("boom")).build();
        FlowReportFixture fixture = new FlowReportFixture("container-in-template",
                template("outer", globalContext, sequence)).execute();

        TestActionResult result = fixture.action(0).getActions().get(0);
        assertThat(result.getName()).isEqualTo("sequential");
        assertThat(steps(result)).containsExactly("0.a", "1.fail");
        assertThat(fixture.entry().getResult().getFailedActionPath())
                .isEqualTo("actions.0.template:outer.actions.0.sequential.actions.1.fail");
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void reportsTemplateInsideRetry(boolean globalContext) {
        AtomicInteger runs = new AtomicInteger();
        Template template = template("flaky", globalContext, step("a"), step("b", context -> {
            if (runs.incrementAndGet() == 1) {
                throw new CitrusRuntimeException("first");
            }
        }), step("c"));
        RepeatOnErrorUntilTrue retry = new RepeatOnErrorUntilTrue.Builder()
                .until((index, context) -> index > 3)
                .autoSleep(Duration.ZERO)
                .actions(template)
                .build();
        FlowReportFixture fixture = new FlowReportFixture("template-in-retry", retry, fail("later")).execute();

        TestActionResult result = fixture.action(0);
        assertThat(stepsPerIteration(result))
                .containsExactly(List.of("0.template:flaky"), List.of("1.template:flaky"));
        assertThat(steps(result.getIterations().get(0).getActions().get(0))).containsExactly("0.a", "1.b");
        assertThat(steps(result.getIterations().get(1).getActions().get(0))).containsExactly("0.a", "1.b", "2.c");
        assertThat(fixture.entry().getResult().getFailedActionPath()).isEqualTo("actions.1.fail");
    }

    @Test
    void reportsOnlyOwnStepsWhenSameTemplateRunsTwiceInTest() {
        AtomicInteger runs = new AtomicInteger();
        Template template = template("greet", true, step("a"), step("b", context -> {
            if (runs.incrementAndGet() == 2) {
                throw new CitrusRuntimeException("second");
            }
        }));
        FlowReportFixture fixture = new FlowReportFixture("reused-template", template, template).execute();

        assertThat(steps(fixture.action(0))).containsExactly("0.a", "1.b");
        assertThat(steps(fixture.action(1))).containsExactly("0.a", "1.b");
        assertThat(fixture.action(0).getActions()).allMatch(TestActionResult::isSuccess);
        assertThat(fixture.entry().getResult().getFailedActionPath())
                .isEqualTo("actions.1.template:greet.actions.1.b");
    }

    @Test
    void doesNotNameStepOfTemplateWhenFailureIsCaught() {
        Catch absorbing = new Catch.Builder().actions(template("broken", false, fail("caught"))).build();
        FlowReportFixture fixture = new FlowReportFixture("caught", absorbing, fail("later")).execute();

        assertThat(fixture.action(0).getActions().get(0).getActions().get(0).getError()).isEqualTo("caught");
        assertThat(fixture.entry().getResult().getFailedActionPath()).isEqualTo("actions.1.fail");
    }

    @Test
    void reportsStepsOfIsolatedBehaviour() {
        ApplyTestBehaviorAction behaviour = new ApplyTestBehaviorAction.Builder()
                .behavior(runner -> runner.run(new FailAction.Builder().message("boom")))
                .globalContext(false)
                .build();
        FlowReportFixture fixture = new FlowReportFixture("isolated-behaviour", behaviour).execute();

        assertThat(fixture.action(0).getActions().get(0).getError()).isEqualTo("boom");
        assertThat(fixture.entry().getResult().getFailedActionName()).isEqualTo("fail");
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void notifiesListenersOncePerStepWithContextOfTemplate(boolean globalContext) {
        TestActor disabledActor = new TestActor();
        disabledActor.setDisabled(true);
        Template template = new Template.Builder()
                .templateName("greet")
                .globalContext(globalContext)
                .parameter("user", "citrus")
                .actions(step("a"),
                        new EchoAction.Builder().message("skipped").actor(disabledActor).build(),
                        fail("boom"))
                .build();
        RecordingListener listener = new RecordingListener();
        new FlowReportFixture("events", template).listener(listener).execute();

        assertThat(listener.events).containsExactly(
                "start:template:greet/a:citrus", "success:template:greet/a:citrus",
                "skipped:template:greet/echo:citrus",
                "start:template:greet/fail:citrus", "failed:template:greet/fail:citrus");
    }

    private static Template template(String name, boolean globalContext, TestAction... actions) {
        return new Template.Builder()
                .templateName(name)
                .globalContext(globalContext)
                .actions(actions)
                .build();
    }

    private static TestAction fail(String message) {
        return new FailAction.Builder().message(message).build();
    }

    private static final class FailingReceive implements TestAction, ReceivedMessageAware {
        @Override
        public void execute(TestContext context) {
            throw new CitrusRuntimeException("mismatch");
        }

        @Override
        public String getName() {
            return "receive";
        }

        @Override
        public Optional<Message> getControlMessage() {
            return Optional.of(new DefaultMessage("expected"));
        }

        @Override
        public Optional<Message> getReceivedMessage() {
            return Optional.of(new DefaultMessage("actual"));
        }

        @Override
        public Optional<String> getFailedValidator() {
            return Optional.of("some-validator");
        }
    }

    private static final class RecordingListener extends AbstractTestActionListener
            implements TestActionContainerListener {
        private final List<String> events = new CopyOnWriteArrayList<>();

        @Override
        public void onNestedActionStart(TestActionContainer container, TestAction action, TestContext context) {
            record("start", container, action, context);
        }

        @Override
        public void onNestedActionSuccess(TestActionContainer container, TestAction action, TestContext context) {
            record("success", container, action, context);
        }

        @Override
        public void onNestedActionFailed(TestActionContainer container, TestAction action, TestContext context, Throwable cause) {
            record("failed", container, action, context);
        }

        @Override
        public void onNestedActionSkipped(TestActionContainer container, TestAction action, TestContext context) {
            record("skipped", container, action, context);
        }

        private void record(String event, TestActionContainer container, TestAction action, TestContext context) {
            events.add("%s:%s/%s:%s".formatted(event, container.getName(), action.getName(), context.getVariable("user")));
        }
    }
}
