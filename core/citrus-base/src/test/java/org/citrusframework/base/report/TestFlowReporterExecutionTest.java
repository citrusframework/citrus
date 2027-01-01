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
import java.util.Optional;

import org.citrusframework.CitrusSettings;
import org.citrusframework.ReceivedMessageAware;
import org.citrusframework.TestAction;
import org.citrusframework.TestActionResult;
import org.citrusframework.TestCase;
import org.citrusframework.TestResource;
import org.citrusframework.TestResourceAware;
import org.citrusframework.TestResult;
import org.citrusframework.actions.ApplyTestBehaviorAction;
import org.citrusframework.actions.EchoAction;
import org.citrusframework.actions.FailAction;
import org.citrusframework.actions.ReceiveMessageAction;
import org.citrusframework.base.DefaultTestCase;
import org.citrusframework.container.Catch;
import org.citrusframework.container.Parallel;
import org.citrusframework.container.Sequence;
import org.citrusframework.container.RepeatOnErrorUntilTrue;
import org.citrusframework.container.SequenceAfterTest;
import org.citrusframework.container.SequenceBeforeTest;
import org.citrusframework.api.container.TestActionContainer;
import org.citrusframework.context.TestContext;
import org.citrusframework.context.TestContextFactory;
import org.citrusframework.endpoint.Endpoint;
import org.citrusframework.endpoint.EndpointConfiguration;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.exceptions.TestCaseFailedException;
import org.citrusframework.exceptions.ValidationException;
import org.citrusframework.message.DefaultMessage;
import org.citrusframework.message.Message;
import org.citrusframework.messaging.Consumer;
import org.citrusframework.report.TestActionContainerListener;
import org.citrusframework.report.TestActionListener;
import org.citrusframework.validation.MessageValidator;
import org.citrusframework.validation.context.ValidationContext;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TestFlowReporterExecutionTest {

    @Test
    void keepsValidationAndResourcesOfEachRetryExecution() {
        SnapshotAction action = new SnapshotAction("receive", true, false);
        RepeatOnErrorUntilTrue retry = new RepeatOnErrorUntilTrue.Builder()
                .until((index, context) -> false)
                .autoSleep(Duration.ZERO)
                .actions(action)
                .build();
        Fixture fixture = new Fixture("retry", retry);

        fixture.execute();

        TestActionResult retryResult = fixture.entry().getActions().get(0);
        assertThat(retryResult.getIterations()).hasSize(2);
        TestActionResult first = retryResult.getIterations().get(0).getActions().get(0);
        TestActionResult second = retryResult.getIterations().get(1).getActions().get(0);
        assertThat(first.getError()).isEqualTo("receive-error-1");
        assertThat(first.getExpected()).isEqualTo("receive-expected-1");
        assertThat(first.getActual()).isEqualTo("receive-actual-1");
        assertThat(first.getValidator()).isEqualTo("receive-validator-1");
        assertThat(second.isSuccess()).isTrue();
        assertThat(first.getPath()).isNotEqualTo(second.getPath());
        assertThat(fixture.entry().getIntegrations())
                .extracting(result -> result.getResource().getName())
                .containsExactly("receive-resource-1", "receive-resource-2");
        assertThat(fixture.entry().getResult().isSuccess()).isTrue();
        assertThat(fixture.entry().getResult().getFailedActionName()).isNull();
    }

    @Test
    void successfulRetryDoesNotMaskLaterUnrelatedFailure() {
        SnapshotAction action = new SnapshotAction("receive", true, false);
        RepeatOnErrorUntilTrue retry = new RepeatOnErrorUntilTrue.Builder()
                .until((index, context) -> false)
                .autoSleep(Duration.ZERO)
                .actions(action)
                .build();
        Fixture fixture = new Fixture("retry-then-later-failure", retry,
                new FailAction.Builder().message("later failure").build());

        fixture.execute();

        assertThat(fixture.entry().getResult().getFailedActionName()).isEqualTo("fail");
        assertThat(fixture.entry().getResult().getFailedActionPath()).isEqualTo("actions.1.fail");
        TestActionResult retryResult = fixture.entry().getActions().get(0);
        assertThat(retryResult.getIterations().get(0).getActions().get(0).getError()).isEqualTo("receive-error-1");
    }

    @Test
    void absorbingCatchSuppressesFailureCandidatesAcrossItsWholeSubtree() {
        Sequence sequence = new Sequence.Builder()
                .actions(new FailAction.Builder().message("absorbed boom").build())
                .build();
        Catch absorbing = new Catch.Builder().actions(sequence).build();
        Fixture fixture = new Fixture("catch-subtree", absorbing,
                new FailAction.Builder().message("later failure").build());

        fixture.execute();

        assertThat(fixture.entry().getResult().getFailedActionName()).isEqualTo("fail");
        assertThat(fixture.entry().getResult().getFailedActionPath()).isEqualTo("actions.1.fail");
        TestActionResult nested = fixture.entry().getActions().get(0).getActions().get(0);
        assertThat(nested.getActions().get(0).getError()).isEqualTo("absorbed boom");
    }

    @Test
    void deeplyNestedAbsorbingContainerSuppressesFailureCandidatesAcrossItsWholeSubtree() {
        Sequence deepest = new Sequence.Builder()
                .actions(new FailAction.Builder().message("deep absorbed boom").build())
                .build();
        Sequence middle = new Sequence.Builder().actions(deepest).build();
        Sequence outer = new Sequence.Builder().actions(middle).build();
        Catch absorbing = new Catch.Builder().actions(outer).build();
        Fixture fixture = new Fixture("deep-catch-subtree", absorbing,
                new FailAction.Builder().message("later failure").build());

        fixture.execute();

        assertThat(fixture.entry().getResult().getFailedActionName()).isEqualTo("fail");
        assertThat(fixture.entry().getResult().getFailedActionPath()).isEqualTo("actions.1.fail");
        TestActionResult nested = fixture.entry().getActions().get(0)
                .getActions().get(0)
                .getActions().get(0)
                .getActions().get(0);
        assertThat(nested.getError()).isEqualTo("deep absorbed boom");
    }

    @Test
    void reusedContainerInstanceDoesNotLeakSuppressionAcrossExecutions() {
        Sequence reused = new Sequence.Builder()
                .actions(new FailAction.Builder().message("reused failure").build())
                .build();
        Catch absorbing = new Catch.Builder().actions(reused).build();
        Parallel parent = new Parallel.Builder().actions(reused, absorbing).build();
        Fixture fixture = new Fixture("reused-container-siblings", parent);

        fixture.execute();

        TestActionResult parentResult = fixture.entry().getActions().get(0);
        TestActionResult failingSibling = parentResult.getActions().stream()
                .filter(action -> "sequential".equals(action.getName()))
                .filter(action -> "reused failure".equals(action.getError()))
                .findFirst()
                .orElseThrow();
        String actualFailedDescendant = failingSibling.getActions().get(0).getPath();
        assertThat(fixture.entry().getResult().getFailedActionName()).isEqualTo("fail");
        assertThat(fixture.entry().getResult().getFailedActionPath()).isEqualTo(actualFailedDescendant);

        TestActionResult absorbed = parentResult.getActions().stream()
                .filter(action -> "catch".equals(action.getName()))
                .findFirst()
                .orElseThrow();
        assertThat(absorbed.getActions().get(0).getActions().get(0).getError()).isEqualTo("reused failure");
    }

    @Test
    void keepsRunEntryAcrossGarbageCollection() {
        EchoAction echo = new EchoAction.Builder().message("after gc").build();
        Fixture fixture = new Fixture("gc-run-entry");
        fixture.reporter.onTestStart(fixture.test);

        for (int i = 0; i < 5; i++) {
            System.gc();
        }

        fixture.reporter.onTestActionStart(fixture.test, echo);
        fixture.reporter.onTestActionFinish(fixture.test, echo);

        assertThat(fixture.entry().getActions())
                .extracting(TestActionResult::getName)
                .containsExactly("echo");
    }

    @Test
    void rendersNestedSlicesWhenNoStartCallbacksReachReporter() {
        Sequence inner = new Sequence.Builder()
                .actions(new EchoAction.Builder().message("inner echo").build(),
                        new FailAction.Builder().message("deep boom").build())
                .build();
        Sequence outer = new Sequence.Builder().actions(inner).build();
        Fixture fixture = new Fixture("no-start-callbacks", true, outer);

        fixture.execute();

        TestActionResult outerResult = fixture.entry().getActions().get(0);
        assertThat(outerResult.getName()).isEqualTo("sequential");
        assertThat(outerResult.getActions()).hasSize(1);
        TestActionResult innerResult = outerResult.getActions().get(0);
        assertThat(innerResult.getName()).isEqualTo("sequential");
        assertThat(innerResult.getPath()).isEqualTo("actions.0.sequential.actions.0.sequential");
        assertThat(innerResult.getActions())
                .extracting(TestActionResult::getName)
                .containsExactly("echo", "fail");
        assertThat(innerResult.getActions().get(0).getPath())
                .isEqualTo("actions.0.sequential.actions.0.sequential.actions.0.echo");
        TestActionResult leaf = innerResult.getActions().get(1);
        assertThat(leaf.getError()).isEqualTo("deep boom");
        assertThat(leaf.getPath()).isEqualTo("actions.0.sequential.actions.0.sequential.actions.1.fail");
        assertThat(fixture.entry().getResult().getFailedActionName()).isEqualTo("fail");
        assertThat(fixture.entry().getResult().getFailedActionPath()).isEqualTo(leaf.getPath());
    }

    @Test
    void absorbedFailureDoesNotBecomeFailedActionWhenNoStartCallbacksReachReporter() {
        Sequence sequence = new Sequence.Builder()
                .actions(new FailAction.Builder().message("absorbed boom").build())
                .build();
        Catch absorbing = new Catch.Builder().actions(sequence).build();
        Fixture fixture = new Fixture("no-start-catch", true, absorbing, new SnapshotAction("later", true));

        fixture.execute();

        assertThat(fixture.entry().getResult().getFailedActionName()).isEqualTo("later");
        assertThat(fixture.entry().getResult().getFailedActionPath()).isEqualTo("actions.1.later");
        TestActionResult absorbedLeaf = fixture.entry().getActions().get(0)
                .getActions().get(0)
                .getActions().get(0);
        assertThat(absorbedLeaf.getName()).isEqualTo("fail");
        assertThat(absorbedLeaf.getError()).isEqualTo("absorbed boom");
        assertThat(absorbedLeaf.getPath())
                .isEqualTo("actions.0.catch.actions.0.sequential.actions.0.fail");
    }

    @Test
    void failingContainerLeafBecomesFailedActionWhenNoStartCallbacksReachReporter() {
        Sequence inner = new Sequence.Builder()
                .actions(new FailAction.Builder().message("deep boom").build())
                .build();
        Sequence outer = new Sequence.Builder().actions(inner).build();
        Fixture fixture = new Fixture("no-start-failing-container", true, outer);

        fixture.execute();

        assertThat(fixture.entry().getResult().getFailedActionName()).isEqualTo("fail");
        assertThat(fixture.entry().getResult().getFailedActionPath())
                .isEqualTo("actions.0.sequential.actions.0.sequential.actions.0.fail");
    }

    @Test
    void repeatedParallelKeepsEarlierExecutionResources() {
        SnapshotAction action = new SnapshotAction("receive", false, false);
        Parallel parallel = new Parallel.Builder().actions(action).build();
        Fixture fixture = new Fixture("parallel-repeat", parallel, parallel);

        fixture.execute();

        assertThat(fixture.entry().getIntegrations())
                .extracting(result -> result.getResource().getName())
                .containsExactly("receive-resource-1", "receive-resource-2");
        assertThat(fixture.entry().getActions().get(0).getActions())
                .extracting(TestActionResult::getPath)
                .containsExactly("actions.0.parallel.actions.0.receive");
        assertThat(fixture.entry().getActions().get(1).getActions())
                .extracting(TestActionResult::getPath)
                .containsExactly("actions.1.parallel.actions.0.receive");
    }

    @Test
    void rendersPerExecutionSnapshotsWhenParallelCallbackAndExecutedOrderDiffer() {
        SnapshotAction first = new SnapshotAction("receive", true, false);
        SnapshotAction other = new SnapshotAction("other", true);
        Parallel parallel = mock(Parallel.class);
        when(parallel.getName()).thenReturn("parallel");
        when(parallel.getExecutedActions()).thenReturn(List.of(other, first, first));

        TestResult result = TestResult.failed("parallel", "ParallelTest", new CitrusRuntimeException("failed"));
        TestCase test = mock(TestCase.class);
        when(test.getName()).thenReturn("parallel");
        when(test.getTestResult()).thenReturn(result);
        when(test.getActionIndex(parallel)).thenReturn(0);
        TestFlowReporter reporter = new TestFlowReporter();
        TestContext context = context("parallel", test);
        reporter.onTestStart(test);

        runNested(reporter, parallel, first, context);
        runNested(reporter, parallel, other, context);
        runNested(reporter, parallel, first, context);
        reporter.onTestActionFailed(test, parallel, new CitrusRuntimeException("failed"));
        reporter.onTestFailure(test, result.getCause());

        TestActionResult parallelResult = reporter.getFlowReport().get("parallel").orElseThrow()
                .getActions().get(0);
        assertThat(parallelResult.getActions())
                .extracting(TestActionResult::getName)
                .containsExactly("receive", "other", "receive");
        TestActionResult firstFailure = parallelResult.getActions().get(0);
        assertThat(firstFailure.getExpected()).isEqualTo("receive-expected-1");
        assertThat(firstFailure.getActual()).isEqualTo("receive-actual-1");
        assertThat(firstFailure.getValidator()).isEqualTo("receive-validator-1");
        assertThat(parallelResult.getActions().get(1).getError()).isEqualTo("other-error-1");
        assertThat(parallelResult.getActions().get(2).isSuccess()).isTrue();
        assertThat(reporter.getFlowReport().get("parallel").orElseThrow().getIntegrations())
                .extracting(resource -> resource.getResource().getName())
                .containsExactly("receive-resource-1", "other-resource-1", "receive-resource-2");
    }

    @Test
    void reportsFailureInsideAppliedBehaviour() {
        ApplyTestBehaviorAction behaviour = new ApplyTestBehaviorAction.Builder()
                .behavior(runner -> runner.run(new FailAction.Builder().message("behaviour boom").build()))
                .build();
        Fixture fixture = new Fixture("behaviour", behaviour);

        fixture.execute();

        TestActionResult behaviourResult = fixture.entry().getActions().get(0);
        assertThat(behaviourResult.getActions()).hasSize(1);
        assertThat(behaviourResult.getActions().get(0).getError()).isEqualTo("behaviour boom");
        assertThat(fixture.entry().getResult().getFailedActionName()).isEqualTo("fail");
        assertThat(fixture.entry().getResult().getFailedActionPath())
                .isEqualTo("actions.0.behavior.actions.0.fail");
    }

    @Test
    void beforeTestFailureBecomesFirstFailedAction() {
        SequenceBeforeTest before = new SequenceBeforeTest.Builder()
                .actions(new FailAction.Builder().message("setup boom").build())
                .build();
        Fixture fixture = new Fixture("before", new TestAction[0]);
        fixture.context.setBeforeTest(List.of(before));

        fixture.execute();

        assertThat(fixture.test.getTestResult().isFailed()).isTrue();
        assertThat(fixture.entry().getBeforeTestActions().get(0).getError()).contains("setup boom");
        assertThat(fixture.entry().getResult().getFailedActionName()).isEqualTo("fail");
        assertThat(fixture.entry().getResult().getFailedActionPath()).isEqualTo("beforeTest.0.fail");
        assertThat(fixture.test.getTestResult().getFailedActionName()).isNull();
        assertThat(fixture.test.getTestResult().getFailedActionPath()).isNull();
    }

    @Test
    void skippedLifecycleOutcomeDoesNotLeakIntoLaterContainer() {
        SnapshotAction action = new SnapshotAction("receive", true);
        SequenceBeforeTest before = mock(SequenceBeforeTest.class);
        org.citrusframework.container.Sequence sequence = mock(org.citrusframework.container.Sequence.class);
        when(sequence.getName()).thenReturn("sequence");
        when(sequence.getExecutedActions()).thenReturn(List.of(action));
        TestResult result = TestResult.failed("skipped-before", "SkippedBeforeTest", "failed");
        TestCase test = mock(TestCase.class);
        when(test.getName()).thenReturn("skipped-before");
        when(test.getTestResult()).thenReturn(result);
        when(test.getActionIndex(sequence)).thenReturn(0);
        TestFlowReporter reporter = new TestFlowReporter();
        TestContext context = context("skipped-before", test);
        reporter.onTestStart(test);

        reporter.onBeforeTestStart(test);
        reporter.onNestedActionSkipped(before, action, context);
        reporter.onBeforeTestEnd(test);
        CitrusRuntimeException failure = null;
        try {
            action.execute(context);
        } catch (CitrusRuntimeException e) {
            failure = e;
        }
        reporter.onNestedActionFailed(sequence, action, context, failure);
        reporter.onTestActionFailed(test, sequence, failure);
        reporter.onTestFailure(test, failure);

        TestFlowReporter.ReportEntry entry = reporter.getFlowReport().get("skipped-before").orElseThrow();
        assertThat(entry.getBeforeTestActions()).extracting(TestActionResult::getStatus).containsExactly(TestResult.RESULT.SKIP);
        TestActionResult nested = entry.getActions().get(0).getActions().get(0);
        assertThat(nested.getError()).isEqualTo("receive-error-1");
        assertThat(entry.getResult().getFailedActionName()).isEqualTo("receive");
    }

    @Test
    void afterTestFailureDoesNotTurnPassingTestIntoFailedAction() {
        SequenceAfterTest after = new SequenceAfterTest.Builder()
                .actions(new FailAction.Builder().message("cleanup boom").build())
                .build();
        Fixture fixture = new Fixture("after", new TestAction[0]);
        fixture.context.setAfterTest(List.of(after));

        fixture.execute();

        assertThat(fixture.test.getTestResult().isSuccess()).isTrue();
        assertThat(fixture.entry().getAfterTestActions().get(0).getError()).contains("cleanup boom");
        assertThat(fixture.entry().getResult().getFailedActionName()).isNull();
        assertThat(fixture.entry().getResult().getFailedActionPath()).isNull();
    }

    @Test
    void reportsValidationFieldsFromRealReceiveAction() throws Exception {
        Endpoint endpoint = mock(Endpoint.class);
        Consumer consumer = mock(Consumer.class);
        EndpointConfiguration configuration = mock(EndpointConfiguration.class);
        when(endpoint.createConsumer()).thenReturn(consumer);
        when(endpoint.getEndpointConfiguration()).thenReturn(configuration);
        when(configuration.getTimeout()).thenReturn(1000L);
        when(consumer.receive(any(TestContext.class), anyLong())).thenReturn(new DefaultMessage("actual"));

        ReceiveMessageAction receive = new ReceiveMessageAction.Builder()
                .endpoint(endpoint)
                .message((context, type) -> new DefaultMessage("expected"))
                .validator(new MessageValidator<>() {
                    @Override
                    public void validateMessage(Message received, Message control, TestContext context,
                            List<ValidationContext> contexts) {
                        throw new ValidationException("mismatch");
                    }

                    @Override
                    public boolean supportsMessageType(String messageType, Message message) {
                        return true;
                    }
                })
                .build();
        Fixture fixture = new Fixture("receive", receive);

        fixture.execute();

        TestActionResult failed = fixture.entry().getActions().get(0);
        assertThat(failed.getExpected()).isEqualTo("expected");
        assertThat(failed.getActual()).isEqualTo("actual");
        assertThat(failed.getValidator()).isNotBlank();
        assertThat(fixture.entry().getResult().getFailedActionName()).isEqualTo("receive");
    }

    private static void runNested(TestFlowReporter reporter, Parallel parallel, SnapshotAction action, TestContext context) {
        try {
            action.execute(context);
            reporter.onNestedActionSuccess(parallel, action, context);
        } catch (CitrusRuntimeException e) {
            reporter.onNestedActionFailed(parallel, action, context, e);
        }
    }

    private static TestContext context(String name, Object test) {
        TestContext context = TestContextFactory.newInstance().getObject();
        context.setVariable(CitrusSettings.getTestNameVariable(), name);
        context.setVariable(CitrusSettings.getTestIdVariable(), name + "@" + System.identityHashCode(test));
        return context;
    }

    /** Delegates every callback except start notifications, as a partial listener configuration would. */
    private static final class NoStartCallbacks implements TestActionListener, TestActionContainerListener {
        private final TestFlowReporter delegate;

        private NoStartCallbacks(TestFlowReporter delegate) {
            this.delegate = delegate;
        }

        @Override
        public void onTestActionStart(TestCase testCase, TestAction testAction) {
        }

        @Override
        public void onTestActionFinish(TestCase testCase, TestAction testAction) {
            delegate.onTestActionFinish(testCase, testAction);
        }

        @Override
        public void onTestActionFailed(TestCase testCase, TestAction testAction, Throwable cause) {
            delegate.onTestActionFailed(testCase, testAction, cause);
        }

        @Override
        public void onTestActionSkipped(TestCase testCase, TestAction testAction) {
            delegate.onTestActionSkipped(testCase, testAction);
        }

        @Override
        public void onNestedActionStart(TestActionContainer container, TestAction action, TestContext context) {
        }

        @Override
        public void onNestedActionSuccess(TestActionContainer container, TestAction action, TestContext context) {
            delegate.onNestedActionSuccess(container, action, context);
        }

        @Override
        public void onNestedActionFailed(TestActionContainer container, TestAction action, TestContext context, Throwable cause) {
            delegate.onNestedActionFailed(container, action, context, cause);
        }

        @Override
        public void onNestedActionSkipped(TestActionContainer container, TestAction action, TestContext context) {
            delegate.onNestedActionSkipped(container, action, context);
        }
    }

    private static final class Fixture {
        private final TestFlowReporter reporter = new TestFlowReporter();
        private final DefaultTestCase test = new DefaultTestCase();
        private final TestContext context;

        private Fixture(String name, TestAction... actions) {
            this(name, false, actions);
        }

        private Fixture(String name, boolean omitStartCallbacks, TestAction... actions) {
            test.setName(name);
            for (TestAction action : actions) {
                test.addTestAction(action);
            }
            context = context(name, test);
            context.getTestListeners().addTestListener(reporter);
            context.getTestActionListeners().addTestActionListener(
                    omitStartCallbacks ? new NoStartCallbacks(reporter) : reporter);
        }

        private void execute() {
            try {
                test.execute(context);
            } catch (TestCaseFailedException ignored) {
                // Failed fixtures assert the recorded result below.
            }
            try {
                test.finish(context);
            } catch (TestCaseFailedException ignored) {
                // Failed fixtures assert the recorded result below.
            }
        }

        private TestFlowReporter.ReportEntry entry() {
            return reporter.getFlowReport().get(test.getName()).orElseThrow();
        }
    }

    private static final class SnapshotAction implements TestAction, ReceivedMessageAware, TestResourceAware {
        private final String name;
        private final boolean[] failures;
        private int executions;
        private Message control;
        private Message received;
        private String validator;
        private TestResource resource;

        private SnapshotAction(String name, boolean... failures) {
            this.name = name;
            this.failures = failures;
        }

        @Override
        public void execute(TestContext context) {
            int execution = ++executions;
            control = new DefaultMessage(name + "-expected-" + execution);
            received = new DefaultMessage(name + "-actual-" + execution);
            validator = name + "-validator-" + execution;
            resource = new SnapshotResource(name + "-resource-" + execution);
            if (failures[execution - 1]) {
                throw new CitrusRuntimeException(name + "-error-" + execution);
            }
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public Optional<Message> getControlMessage() {
            return Optional.ofNullable(control);
        }

        @Override
        public Optional<Message> getReceivedMessage() {
            return Optional.ofNullable(received);
        }

        @Override
        public Optional<String> getFailedValidator() {
            return Optional.ofNullable(validator);
        }

        @Override
        public List<TestResource> getTestResources() {
            return resource == null ? List.of() : List.of(resource);
        }
    }

    private static final class SnapshotResource implements TestResource {
        private final String name;

        private SnapshotResource(String name) {
            this.name = name;
        }

        @Override
        public Kind getKind() {
            return Kind.INTEGRATION;
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public String getId() {
            return name;
        }

        @Override
        public String getStatus() {
            return "running";
        }

        @Override
        public String getError() {
            return null;
        }

        @Override
        public String getOutputTail(int lines) {
            return name;
        }

        @Override
        public String getOutput() {
            return name;
        }
    }
}
