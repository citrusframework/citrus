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

package org.citrusframework.yaml.container;

import org.citrusframework.TestCase;
import org.citrusframework.actions.EchoAction;
import org.citrusframework.api.container.TestActionContainer;
import org.citrusframework.container.AbstractActionContainer;
import org.citrusframework.container.Sequence;
import org.citrusframework.context.TestContext;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.yaml.YamlTestLoader;
import org.citrusframework.yaml.actions.AbstractYamlActionTest;
import org.citrusframework.yaml.actions.JavaActionTestBean;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class ContainerTest extends AbstractYamlActionTest {

    @Test
    public void shouldLoadAndExecuteCustomContainer() {
        ReverseActionContainer container = new ReverseActionContainer();
        JavaActionTestBean bean = new JavaActionTestBean();
        context.getReferenceResolver().bind("reverseContainer", container);
        context.getReferenceResolver().bind("invocationDummy", bean);
        YamlTestLoader testLoader = createTestLoader("classpath:org/citrusframework/yaml/container/container.citrus.it.yaml");

        testLoader.load();
        TestCase result = testLoader.getTestCase();
        Assertions.assertEquals(1L, result.getActionCount());
        Assertions.assertSame(container, ((TestActionContainer) result.getTestAction(0)).getTestAction(0));
        Assertions.assertEquals(2, container.getActionCount());
        Assertions.assertInstanceOf(EchoAction.class, container.getActions().get(0));
        Assertions.assertEquals("First", ((EchoAction) container.getActions().get(0)).getMessage());
        Assertions.assertEquals("nested", bean.getInvokedText());
    }

    @Test
    public void shouldFailForUnresolvedContainer() {
        YamlTestLoader testLoader = createTestLoader("classpath:org/citrusframework/yaml/container/container.citrus.it.yaml");

        CitrusRuntimeException error = Assertions.assertThrows(CitrusRuntimeException.class, testLoader::load);
        Assertions.assertTrue(error.getMessage().contains("Unable to resolve test action container with reference 'reverseContainer'"));
    }

    @Test
    public void shouldKeepActionsOfParallelContainersWithSharedBean() {
        context.getReferenceResolver().bind("sharedContainer", new SlowActionContainer());

        createTestLoader("classpath:org/citrusframework/yaml/container/container-shared-bean.citrus.it.yaml").load();
        Assertions.assertEquals("A", context.getVariable("first"));
        Assertions.assertEquals("B", context.getVariable("second"));
    }

    @Test
    public void shouldNotRepeatActionsOfPreviousContainerUse() {
        JavaActionTestBean bean = new JavaActionTestBean();
        context.getReferenceResolver().bind("sharedContainer", new Sequence.Builder().build());
        context.getReferenceResolver().bind("invocationDummy", bean);

        createTestLoader("classpath:org/citrusframework/yaml/container/container-no-actions.citrus.it.yaml").load();
        Assertions.assertEquals("outside", bean.getInvokedText());
    }

    @Test
    public void shouldResolveReferenceCreatedByPreviousNestedAction() {
        context.getReferenceResolver().bind("sharedContainer", new Sequence.Builder().build());

        createTestLoader("classpath:org/citrusframework/yaml/container/container-lazy-reference.citrus.it.yaml").load();
        Assertions.assertTrue(context.getReferenceResolver().isResolvable("lateEndpoint"));
    }

    /** Waits before reading its actions, so another use of the same bean has time to replace them. */
    private static class SlowActionContainer extends AbstractActionContainer {

        public SlowActionContainer() {
            super("slow");
        }

        @Override
        public void doExecute(TestContext context) {
            try {
                Thread.sleep(200L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            getActions().forEach(action -> executeAction(action, context));
        }
    }

    private static class ReverseActionContainer extends AbstractActionContainer {

        public ReverseActionContainer() {
            super("reverse");
        }

        @Override
        public void doExecute(TestContext context) {
            for (int i = getActions().size(); i > 0; i--) {
                executeAction(getActions().get(i - 1), context);
            }
        }
    }
}
