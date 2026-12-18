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

package org.citrusframework.base;

import org.citrusframework.TestAction;
import org.citrusframework.TestActionBuilder;
import org.citrusframework.TestActionSourceLocations;
import org.citrusframework.TestSourceLocation;
import org.citrusframework.actions.EchoAction;
import org.citrusframework.actions.FailAction;
import org.citrusframework.container.Assert;
import org.citrusframework.container.Parallel;
import org.citrusframework.container.Sequence;
import org.citrusframework.container.Template;
import org.citrusframework.context.TestContext;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.exceptions.TestCaseFailedException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class DefaultTestCaseSourceLocationTest extends UnitTestSupport {

    private DefaultTestCase fixture;

    @BeforeEach
    void beforeEach() {
        fixture = new DefaultTestCase();
        fixture.setName("DefaultTestCaseSourceLocationTest");
    }

    @Test
    public void failedActionLocationIsStoredOnTestResult() {
        TestSourceLocation location = new TestSourceLocation("orders.citrus.it.yaml", 23, 5);
        fixture.addTestAction(new EchoAction.Builder().message("first"));
        fixture.addTestAction(new FailAction.Builder().message("boom").sourceLocation(location));

        assertThrows(TestCaseFailedException.class, () -> fixture.doExecute(context));

        assertThat(fixture.getTestResult()).isNotNull();
        assertThat(fixture.getTestResult().getSourceLocation()).isEqualTo(location);
    }

    @Test
    public void registryLocationIsAttachedAtBuildSite() {
        TestSourceLocation location = new TestSourceLocation("orders.citrus.it.yaml", 31, 7);
        FailAction.Builder builder = new FailAction.Builder().message("boom");
        TestActionSourceLocations.register(builder, location);
        fixture.addTestAction(builder);

        assertThrows(TestCaseFailedException.class, () -> fixture.doExecute(context));

        assertThat(fixture.getTestResult().getSourceLocation()).isEqualTo(location);
    }

    @Test
    public void nestedInnermostLocationWins() {
        TestSourceLocation sequenceLocation = new TestSourceLocation("orders.citrus.it.yaml", 10, 3);
        TestSourceLocation innerLocation = new TestSourceLocation("orders.citrus.it.yaml", 23, 5);
        Sequence.Builder sequence = new Sequence.Builder()
                .sourceLocation(sequenceLocation)
                .actions(
                        new EchoAction.Builder().message("first"),
                        new FailAction.Builder().message("boom").sourceLocation(innerLocation));
        fixture.addTestAction(sequence);

        assertThrows(TestCaseFailedException.class, () -> fixture.doExecute(context));

        assertThat(fixture.getTestResult().getSourceLocation()).isEqualTo(innerLocation);
    }

    @Test
    public void noLocationWhenActionHasNone() {
        fixture.addTestAction(new FailAction.Builder().message("boom"));

        assertThrows(TestCaseFailedException.class, () -> fixture.doExecute(context));

        assertThat(fixture.getTestResult().getSourceLocation()).isNull();
    }

    @Test
    public void locationIsKeptForActionsNotBasedOnAbstractTestAction() {
        TestSourceLocation location = new TestSourceLocation("orders.citrus.it.yaml", 42, 3);
        TestAction action = new DirectTestAction(false);
        action.setSourceLocation(location);

        assertThat(action.getSourceLocation()).isEqualTo(location);
    }

    @Test
    public void failureOfActionNotBasedOnAbstractTestActionKeepsLocation() {
        TestSourceLocation location = new TestSourceLocation("orders.citrus.it.yaml", 42, 3);
        TestActionBuilder<DirectTestAction> builder = () -> new DirectTestAction(true);
        TestActionSourceLocations.register(builder, location);
        fixture.addTestAction(builder);

        assertThrows(TestCaseFailedException.class, () -> fixture.doExecute(context));

        assertThat(fixture.getTestResult().getSourceLocation()).isEqualTo(location);
    }

    @Test
    public void parallelFailureReportsFailingAction() {
        TestSourceLocation failLocation = new TestSourceLocation("orders.citrus.it.yaml", 7, 5);
        TestSourceLocation echoLocation = new TestSourceLocation("orders.citrus.it.yaml", 9, 5);
        TestActionBuilder<?> slowEcho = () -> context -> {
            try {
                Thread.sleep(100L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        };
        TestActionSourceLocations.register(slowEcho, echoLocation);
        fixture.addTestAction(new Parallel.Builder().actions(
                new FailAction.Builder().message("boom").sourceLocation(failLocation), slowEcho));

        assertThrows(TestCaseFailedException.class, () -> fixture.doExecute(context));

        assertThat(fixture.getTestResult().getSourceLocation()).isEqualTo(failLocation);
    }

    @Test
    public void containerOwnFailureReportsContainerLocation() {
        TestSourceLocation assertLocation = new TestSourceLocation("orders.citrus.it.yaml", 6, 3);
        TestSourceLocation echoLocation = new TestSourceLocation("orders.citrus.it.yaml", 9, 5);
        fixture.addTestAction(new Assert.Builder()
                .sourceLocation(assertLocation)
                .actions(new EchoAction.Builder().message("hi").sourceLocation(echoLocation)));

        assertThrows(TestCaseFailedException.class, () -> fixture.doExecute(context));

        assertThat(fixture.getTestResult().getSourceLocation()).isEqualTo(assertLocation);
    }

    @Test
    public void assertMismatchReportsAssertLocation() {
        TestSourceLocation assertLocation = new TestSourceLocation("orders.citrus.it.yaml", 6, 3);
        TestSourceLocation failLocation = new TestSourceLocation("orders.citrus.it.yaml", 9, 5);
        fixture.addTestAction(new Assert.Builder()
                .sourceLocation(assertLocation)
                .exception(CitrusRuntimeException.class)
                .message("expected message")
                .actions(new FailAction.Builder().message("other").sourceLocation(failLocation)));

        assertThrows(TestCaseFailedException.class, () -> fixture.doExecute(context));

        assertThat(fixture.getTestResult().getSourceLocation()).isEqualTo(assertLocation);
    }

    @Test
    public void templateFailureReportsInnerActionLocation() {
        TestSourceLocation applyLocation = new TestSourceLocation("orders.citrus.it.yaml", 12, 3);
        TestSourceLocation innerLocation = new TestSourceLocation("template.citrus.template.yaml", 8, 7);
        fixture.addTestAction(new Template.Builder()
                .name("locTemplate")
                .sourceLocation(applyLocation)
                .actions(new FailAction.Builder().message("boom").sourceLocation(innerLocation)));

        assertThrows(TestCaseFailedException.class, () -> fixture.doExecute(context));

        assertThat(fixture.getTestResult().getSourceLocation()).isEqualTo(innerLocation);
    }

    @Test
    public void finallyFailureLocationIsStoredOnTestResult() {
        TestSourceLocation location = new TestSourceLocation("orders.citrus.it.yaml", 20, 5);
        fixture.addTestAction(new EchoAction.Builder().message("first"));
        fixture.addFinalAction(new FailAction.Builder().message("finally boom").sourceLocation(location));

        fixture.doExecute(context);
        assertThrows(TestCaseFailedException.class, () -> fixture.finish(context));

        assertThat(fixture.getTestResult()).isNotNull();
        assertThat(fixture.getTestResult().getSourceLocation()).isEqualTo(location);
    }

    @Test
    public void finallyFailureKeepsOriginalLocationWhenTestAlreadyFailed() {
        TestSourceLocation location = new TestSourceLocation("orders.citrus.it.yaml", 5, 5);
        TestSourceLocation finallyLocation = new TestSourceLocation("orders.citrus.it.yaml", 20, 5);
        fixture.addTestAction(new FailAction.Builder().message("boom").sourceLocation(location));
        fixture.addFinalAction(new FailAction.Builder().message("finally boom").sourceLocation(finallyLocation));

        assertThrows(TestCaseFailedException.class, () -> fixture.doExecute(context));
        fixture.finish(context);

        assertThat(fixture.getTestResult().getSourceLocation()).isEqualTo(location);
    }

    @Test
    public void sharedActionLocationIsOverwrittenByCurrentBuilder() {
        TestSourceLocation firstLocation = new TestSourceLocation("a.citrus.it.yaml", 5, 3);
        TestSourceLocation secondLocation = new TestSourceLocation("b.citrus.it.yaml", 9, 3);
        DirectTestAction shared = new DirectTestAction(false);
        TestActionBuilder<DirectTestAction> first = () -> {
            shared.fail = false;
            return shared;
        };
        TestActionBuilder<DirectTestAction> second = () -> {
            shared.fail = true;
            return shared;
        };
        TestActionSourceLocations.register(first, firstLocation);
        TestActionSourceLocations.register(second, secondLocation);
        fixture.addTestAction(first);
        fixture.addTestAction(second);

        assertThrows(TestCaseFailedException.class, () -> fixture.doExecute(context));

        assertThat(fixture.getTestResult().getSourceLocation()).isEqualTo(secondLocation);
    }

    /** Direct TestAction implementation, not based on AbstractTestAction. */
    private static final class DirectTestAction implements TestAction {
        private boolean fail;

        private DirectTestAction(boolean fail) {
            this.fail = fail;
        }

        @Override
        public void execute(TestContext context) {
            if (fail) {
                throw new CitrusRuntimeException("boom");
            }
        }
    }
}
