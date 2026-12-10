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

package org.citrusframework.testcontainers.compose;

import java.util.List;

import org.citrusframework.TestResource;
import org.citrusframework.api.actions.testcontainers.TestcontainersComposeDownActionBuilder;
import org.citrusframework.context.TestContext;
import org.citrusframework.testcontainers.actions.AbstractTestcontainersAction;
import org.citrusframework.testcontainers.actions.TestcontainersResource;
import org.testcontainers.containers.ComposeContainer;

public class ComposeDownAction extends AbstractTestcontainersAction {

    private static final String CONTEXT_VARIABLE_PREFIX = "citrus:testcontainers-compose-resources:";

    private final String containerName;
    private final ComposeContainer container;

    public ComposeDownAction(Builder builder) {
        super("compose-down", builder);

        this.containerName = builder.containerName;
        this.container = builder.container;
    }

    @Override
    public void doExecute(TestContext context) {
        if (container != null) {
            stop(container, context);
        } else if (containerName != null && context.getReferenceResolver().isResolvable(containerName)) {
            Object maybeContainer = context.getReferenceResolver().resolve(containerName);
            if (maybeContainer instanceof ComposeContainer composeContainer) {
                stop(composeContainer, context);
            }
        }
    }

    static void registerResources(TestContext context, ComposeContainer container, List<TestResource> resources) {
        context.setVariable(CONTEXT_VARIABLE_PREFIX + System.identityHashCode(container), List.copyOf(resources));
    }

    private static void stop(ComposeContainer container, TestContext context) {
        captureResourcesBeforeStop(context, container);
        container.stop();
    }

    private static void captureResourcesBeforeStop(TestContext context, ComposeContainer container) {
        Object registered = context.getVariables().get(CONTEXT_VARIABLE_PREFIX + System.identityHashCode(container));
        if (registered instanceof List<?> resources) {
            resources.stream()
                    .filter(TestcontainersResource.class::isInstance)
                    .map(TestcontainersResource.class::cast)
                    .forEach(resource -> {
                        resource.captureBeforeStop();
                        resource.markStoppedByTest();
                    });
        }
    }

    /**
     * Action builder.
     */
    public static class Builder extends AbstractTestcontainersAction.Builder<ComposeDownAction, Builder>
            implements TestcontainersComposeDownActionBuilder<ComposeContainer, ComposeDownAction, Builder> {

        protected String containerName;
        private ComposeContainer container;

        @Override
        public Builder containerName(String name) {
            this.containerName = name;
            return this;
        }

        @Override
        public Builder container(ComposeContainer container) {
            this.container = container;
            return this;
        }

        @Override
        public ComposeDownAction doBuild() {
            return new ComposeDownAction(this);
        }
    }
}
