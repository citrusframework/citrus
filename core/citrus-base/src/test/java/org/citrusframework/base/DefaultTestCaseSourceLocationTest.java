/*
 * Copyright the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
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
import org.citrusframework.container.Sequence;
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

    /** Direct TestAction implementation, not based on AbstractTestAction. */
    private static final class DirectTestAction implements TestAction {
        private final boolean fail;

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
