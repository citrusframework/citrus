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

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.stream.Collectors;

import org.citrusframework.TestAction;
import org.citrusframework.TestActionBuilder;
import org.citrusframework.TestActionSourceLocations;
import org.citrusframework.api.container.TestActionContainer;
import org.citrusframework.api.yaml.SchemaProperty;
import org.citrusframework.container.AbstractActionContainer;
import org.citrusframework.context.TestContext;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.spi.ReferenceResolver;
import org.citrusframework.spi.ReferenceResolverAware;
import org.citrusframework.util.StringUtils;
import org.citrusframework.yaml.TestActions;

public class Container implements TestActionBuilder<TestActionContainer>, ReferenceResolverAware {

    private String reference;
    private final List<TestActions> actions = new ArrayList<>();
    private ReferenceResolver referenceResolver;

    @SchemaProperty(description = "The reference to the custom test action container in the bean registry.")
    public void setReference(String reference) {
        this.reference = reference;
    }

    @SchemaProperty(description = "The reference to the custom test action container in the bean registry.")
    public void setRef(String reference) {
        this.reference = reference;
    }

    @SchemaProperty(description = "The actions to execute inside the custom container.")
    public void setActions(List<TestActions> actions) {
        this.actions.clear();
        if (actions != null) {
            this.actions.addAll(actions);
        }
    }

    @Override
    public TestActionContainer build() {
        if (!StringUtils.hasText(reference) || referenceResolver == null
                || !referenceResolver.isResolvable(reference, TestActionContainer.class)) {
            throw new CitrusRuntimeException(String.format("Unable to resolve test action container with reference '%s'", reference));
        }

        TestActionContainer container = referenceResolver.resolve(reference, TestActionContainer.class);
        List<TestActionBuilder<?>> builders = new ArrayList<>();
        for (TestActions action : actions) {
            builders.add(action.get());
        }

        builders.stream()
                .filter(action -> action instanceof ReferenceResolverAware)
                .forEach(action -> ((ReferenceResolverAware) action).setReferenceResolver(referenceResolver));

        return new ContainerReference(container, builders);
    }

    @Override
    public void setReferenceResolver(ReferenceResolver referenceResolver) {
        this.referenceResolver = referenceResolver;
    }

    /**
     * Runs the referenced container with the nested actions of a single use. The referenced container is a shared
     * bean, so its nested actions are set right before the execution and concurrent uses run one after another.
     */
    private static final class ContainerReference extends AbstractActionContainer {

        /** Nested actions that the shared containers had before their first use with other nested actions */
        private static final Map<TestActionContainer, List<TestAction>> INITIAL_ACTIONS =
                Collections.synchronizedMap(new WeakHashMap<>());

        private final TestActionContainer container;
        private final List<TestActionBuilder<?>> nestedActions;

        private ContainerReference(TestActionContainer container, List<TestActionBuilder<?>> nestedActions) {
            super("container");
            this.container = container;
            this.nestedActions = nestedActions;
            addTestAction(container);
        }

        @Override
        public void doExecute(TestContext context) {
            synchronized (container) {
                prepareNestedActions();
                executeAction(container, context);
            }
        }

        private void prepareNestedActions() {
            if (nestedActions.isEmpty()) {
                List<TestAction> initialActions = INITIAL_ACTIONS.get(container);
                if (initialActions != null) {
                    container.setActions(initialActions);
                }
                return;
            }

            if (!INITIAL_ACTIONS.containsKey(container)) {
                INITIAL_ACTIONS.put(container, container.getActions());
            }

            if (container instanceof AbstractActionContainer actionContainer) {
                // Keep the builders, so each nested action is built when the container gets to it
                actionContainer.setActions(List.of());
                actionContainer.addTestActions(nestedActions.toArray(TestActionBuilder<?>[]::new));
            } else {
                container.setActions(nestedActions.stream()
                        .map(TestActionSourceLocations::build)
                        .collect(Collectors.toList()));
            }
        }
    }
}
