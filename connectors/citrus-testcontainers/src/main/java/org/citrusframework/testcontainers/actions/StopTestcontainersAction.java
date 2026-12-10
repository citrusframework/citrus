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

package org.citrusframework.testcontainers.actions;

import java.util.Optional;

import org.citrusframework.api.actions.testcontainers.TestcontainersStopActionBuilder;
import org.citrusframework.context.TestContext;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.testcontainers.containers.GenericContainer;

public class StopTestcontainersAction extends AbstractTestcontainersAction {

    private final String containerName;
    private final GenericContainer<?> container;

    public StopTestcontainersAction(Builder builder) {
        super("stop", builder);

        this.containerName = builder.containerName;
        this.container = builder.container;
    }

    @Override
    public void doExecute(TestContext context) {
        if (container != null) {
            stop(container, "", context);
        } else if (containerName != null) {
            if (context.getReferenceResolver().isResolvable(containerName)) {
                Object maybeContainer = context.getReferenceResolver().resolve(containerName);
                if (maybeContainer instanceof GenericContainer<?> genericContainer) {
                    stop(genericContainer, containerName, context);
                }
            } else {
                logger.warn("Unable to stop Testcontainers container '{}'", containerName);
            }
        } else {
            throw new CitrusRuntimeException("Unable to stop Testcontainers container - neither container nor container name provided");
        }
    }

    private void stop(GenericContainer<?> container, String name, TestContext context) {
        String containerName = getContainerName(container, name);
        if (container.isRunning()) {
            String containerId = Optional.ofNullable(container.getContainerId()).orElse("unknown");
            captureResourceBeforeStop(context, container);
            container.stop();
            logger.info("Successfully stopped Testcontainers container '{}' with id {}", containerName, containerId);
        } else {
            logger.debug("Testcontainers container '{}' is stopped", containerName);
        }
    }

    /**
     * Captures the output of the container and marks it as stopped by the test, so the report shows the
     * output of a container that is removed when it is stopped.
     * @param context the current test context
     * @param container the container that is about to be stopped
     */
    private static void captureResourceBeforeStop(TestContext context, GenericContainer<?> container) {
        String containerId = container.getContainerId();
        if (containerId == null) {
            return;
        }

        Object resource = context.getVariables().get(TestcontainersResource.CONTEXT_VARIABLE_PREFIX + containerId);
        if (resource instanceof TestcontainersResource testcontainersResource) {
            testcontainersResource.captureBeforeStop();
            testcontainersResource.markStoppedByTest();
        }
    }

    /**
     * Action builder.
     */
    public static class Builder extends AbstractTestcontainersAction.Builder<StopTestcontainersAction, Builder>
            implements TestcontainersStopActionBuilder<StopTestcontainersAction, Builder> {

        protected String containerName;
        private GenericContainer<?> container;

        @Override
        public Builder containerName(String name) {
            this.containerName = name;
            return this;
        }

        @Override
        public Builder container(Object o) {
            if (o instanceof GenericContainer<?> genericContainer) {
                this.container = genericContainer;
            } else {
                throw new CitrusRuntimeException("");
            }

            return this;
        }

        public Builder container(GenericContainer<?> container) {
            this.container = container;
            return this;
        }

        @Override
        public StopTestcontainersAction doBuild() {
            return new StopTestcontainersAction(this);
        }
    }
}
