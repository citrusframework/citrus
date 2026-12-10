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

import java.net.URL;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.citrusframework.TestResource;
import org.citrusframework.TestResourceAware;
import org.citrusframework.api.actions.testcontainers.TestcontainersStartActionBuilder;
import org.citrusframework.api.actions.testcontainers.TestcontainersStartActionBuilderBase;
import org.citrusframework.context.TestContext;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.spi.Resource;
import org.citrusframework.spi.Resources;
import org.citrusframework.testcontainers.TestContainersSettings;
import org.citrusframework.testcontainers.TestcontainersTestVariables;
import org.citrusframework.testcontainers.WaitStrategyHelper;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.Network;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.containers.wait.strategy.WaitStrategy;
import org.testcontainers.utility.MountableFile;

import static org.citrusframework.testcontainers.TestcontainersHelper.getEnvVarName;

public class StartTestcontainersAction<C extends GenericContainer<?>> extends AbstractTestcontainersAction implements TestResourceAware {

    protected final String serviceName;
    protected final String containerName;
    private final C container;
    private final boolean autoRemoveResources;

    /** Resource of the container started by this action, exposed to the test report */
    private TestcontainersResource resource;

    private final TestcontainersActionBuilder testcontainers = new TestcontainersActionBuilder();

    public StartTestcontainersAction(AbstractBuilder<C, ? extends StartTestcontainersAction<C>, ?> builder) {
        super("start", builder);

        this.serviceName = builder.serviceName;
        this.containerName = builder.containerName;
        this.container = builder.container;
        this.autoRemoveResources = builder.autoRemoveResources;
    }

    @Override
    public void doExecute(TestContext context) {
        logger.debug("Starting Testcontainers container '{}'", containerName);

        // Give subclasses a chance to configure the container with the test context.
        configure(container, context);

        container.start();

        String containerId = container.getContainerId();
        if (containerId != null) {
            context.setVariable(TestcontainersResource.CONTEXT_VARIABLE_PREFIX + containerId, resource());
        }

        if (containerName != null) {
            context.getReferenceResolver().bind(containerName, container);
        }

        exposeConnectionSettings(container, context);

        if (autoRemoveResources) {
            if (logger.isDebugEnabled()) {
                logger.debug("Auto remove enabled for Testcontainers container '{}' " +
                        "- container will be stopped automatically after the test", getContainerName(container, containerName));
            }

            context.doFinally(testcontainers
                    .stop()
                    .container(container));
        }

        logger.info("Successfully started Testcontainers container '{}' with id {}", getContainerName(container, containerName), container.getContainerId());
    }

    @Override
    public List<TestResource> getTestResources() {
        return container == null ? List.of() : List.of(resource());
    }

    /**
     * Creates the resource of the container on first access and keeps it, so the report shows the same
     * resource that the stop action captures before the container is stopped.
     */
    private synchronized TestcontainersResource resource() {
        if (resource == null) {
            resource = new TestcontainersResource(container, () -> resourceName(container, containerName));
        }

        return resource;
    }

    /**
     * Resolves the name of the container for the test report. A failing read falls back to the configured
     * container name, because the report must be written even when the container cannot be read.
     */
    private String resourceName(C container, String containerName) {
        try {
            return getContainerName(container, containerName);
        } catch (RuntimeException e) {
            logger.debug("Failed to read the name of Testcontainers container '{}'", containerName, e);
            return containerName;
        }
    }

    /**
     * Subclasses may add custom configuration with the current test context.
     */
    protected void configure(C container, TestContext context) {
    }

    /**
     * Sets the connection settings in current test context in the form of test variables.
     */
    protected void exposeConnectionSettings(C container, TestContext context) {
        if (container.getContainerId() != null) {
            String dockerContainerId = container.getContainerId().substring(0, 12);
            String dockerContainerName = container.getContainerName();

            if (dockerContainerName.startsWith("/")) {
                dockerContainerName = dockerContainerName.substring(1);
            }

            if (containerName != null) {
                String containerType = containerName.toUpperCase().replaceAll("-", "_").replaceAll("\\.", "_");
                context.setVariable(getEnvVarName(containerType, TestcontainersTestVariables.HOST.suffix()), container.getHost());
                context.setVariable(getEnvVarName(containerType, TestcontainersTestVariables.CONTAINER_IP.suffix()), container.getHost());
                context.setVariable(getEnvVarName(containerType, TestcontainersTestVariables.CONTAINER_ID.suffix()), dockerContainerId);
                context.setVariable(getEnvVarName(containerType, TestcontainersTestVariables.CONTAINER_NAME.suffix()), dockerContainerName);

                if (!container.getExposedPorts().isEmpty()) {
                    context.setVariable(getEnvVarName(containerType, TestcontainersTestVariables.PORT.suffix()), container.getFirstMappedPort());
                }
            }
        }
    }

    public C getContainer() {
        return container;
    }

    public static class Builder<C extends GenericContainer<?>> extends AbstractBuilder<C, StartTestcontainersAction<C>, Builder<C>>
            implements TestcontainersStartActionBuilder<C, StartTestcontainersAction<C>, Builder<C>> {
        @Override
        protected StartTestcontainersAction<C> doBuild() {
            return new StartTestcontainersAction<>(this);
        }
    }

    /**
     * Abstract start action builder.
     */
    public static abstract class AbstractBuilder<C extends GenericContainer<?>, T extends StartTestcontainersAction<C>, B extends AbstractBuilder<C, T, B>>
            extends AbstractTestcontainersAction.Builder<T, B>
            implements TestcontainersStartActionBuilderBase<C, T, B> {

        protected String image;
        protected String containerName;
        protected String serviceName;
        private final Map<String, String> labels = new HashMap<>();
        protected final Map<String, String> env = new HashMap<>();
        private final List<String> commandLine = new ArrayList<>();
        protected C container;
        protected Network network;
        protected Duration startupTimeout = Duration.ofSeconds(TestContainersSettings.getStartupTimeout());

        protected final Set<Integer> exposedPorts = new HashSet<>();
        protected final List<String> portBindings = new ArrayList<>();

        protected final Map<MountableFile, String> volumeMounts = new HashMap<>();

        protected WaitStrategy waitStrategy;

        private boolean autoRemoveResources = TestContainersSettings.isAutoRemoveResources();

        @Override
        public B containerName(String name) {
            this.containerName = name;
            return self;
        }

        @Override
        public B serviceName(String name) {
            this.serviceName = name;
            return self;
        }

        @Override
        public B image(String image) {
            this.image = image;
            return self;
        }

        @Override
        public B container(C container) {
            this.container = container;
            return self;
        }

        @Override
        public B container(String name, C container) {
            this.containerName = name;
            this.container = container;
            return self;
        }

        @Override
        public B withStartupTimeout(int timeout) {
            this.startupTimeout = Duration.ofSeconds(timeout);
            return self;
        }

        @Override
        public B withStartupTimeout(Duration timeout) {
            this.startupTimeout = timeout;
            return self;
        }

        @Override
        public B withNetwork() {
            network = Network.newNetwork();
            return self;
        }

        @Override
        public B withNetwork(Object o) {
            if (o instanceof Network n) {
                this.network = n;
            } else {
                throw new CitrusRuntimeException("Invalid network object, expected a Network but got: %s".formatted(o.getClass().getName()));
            }

            return self;
        }

        public B withNetwork(Network network) {
            this.network = network;
            return self;
        }

        @Override
        public B withoutNetwork() {
            network = null;
            return self;
        }

        @Override
        public B withEnv(String key, String value) {
            this.env.put(key, value);
            return self;
        }

        @Override
        public B withEnv(Map<String, String> env) {
            this.env.putAll(env);
            return self;
        }

        @Override
        public B withLabel(String label, String value) {
            this.labels.put(label, value);
            return self;
        }

        @Override
        public B withLabels(Map<String, String> labels) {
            this.labels.putAll(labels);
            return self;
        }

        @Override
        public B withCommand(String... command) {
            this.commandLine.addAll(List.of(command));
            return self;
        }

        @Override
        public B autoRemove(boolean enabled) {
            this.autoRemoveResources = enabled;
            return self;
        }

        @Override
        public B addExposedPort(int port) {
            this.exposedPorts.add(port);
            return self;
        }

        @Override
        public B addExposedPorts(int... ports) {
            for (int port : ports) {
                addExposedPort(port);
            }
            return self;
        }

        @Override
        public B addExposedPorts(List<Integer> ports) {
            exposedPorts.addAll(ports);
            return self;
        }

        @Override
        public B addPortBinding(String binding) {
            this.portBindings.add(binding);
            return self;
        }

        @Override
        public B addPortBindings(String... bindings) {
            for (String binding : bindings) {
                addPortBinding(binding);
            }
            return self;
        }

        @Override
        public B addPortBindings(List<String> bindings) {
            portBindings.addAll(bindings);
            return self;
        }

        @Override
        public B waitFor(Object o) {
            if (o instanceof WaitStrategy strategy) {
                this.waitStrategy = strategy;
            } else {
                throw new CitrusRuntimeException("Invalid wait strategy, expected a WaitStrategy but got: %s".formatted(o.getClass().getName()));
            }

            return self;
        }

        public B waitFor(WaitStrategy waitStrategy) {
            this.waitStrategy = waitStrategy;
            return self;
        }

        @Override
        public B waitFor(URL url) {
            this.waitStrategy = WaitStrategyHelper.waitFor(url);
            return self;
        }

        @Override
        public B waitFor(String logMessage) {
            return waitFor(logMessage, 1);
        }

        @Override
        public B waitFor(String logMessage, int times) {
            this.waitStrategy = Wait.forLogMessage(logMessage, times);
            return self;
        }

        @Override
        public B waitStrategyDisabled() {
            this.waitStrategy = WaitStrategyHelper.getNoopStrategy();
            return self;
        }

        @Override
        public B withVolumeMount(Object o, String containerPath) {
            if (o instanceof MountableFile mountable) {
                return withVolumeMount(mountable, containerPath);
            } else {
                throw new CitrusRuntimeException("Invalid mountable file, expected a MountableFile but got: %s".formatted(o.getClass().getName()));
            }
        }

        public B withVolumeMount(MountableFile mountableFile, String containerPath) {
            this.volumeMounts.put(mountableFile, containerPath);
            return self;
        }

        @Override
        public B withVolumeMount(String mountableFile, String mountPath) {
            return withVolumeMount(Resources.create(mountableFile), mountPath);
        }

        @Override
        public B withVolumeMount(Resource mountableFile, String mountPath) {
            if (mountableFile instanceof Resources.ClasspathResource) {
                this.volumeMounts.put(MountableFile.forClasspathResource(mountableFile.location()), mountPath);
            } else if (mountableFile instanceof Resources.FileSystemResource) {
                this.volumeMounts.put(MountableFile.forHostPath(mountableFile.file().getAbsolutePath()), mountPath);
            } else {
                this.volumeMounts.put(MountableFile.forHostPath(mountableFile.location()), mountPath);
            }
            return self;
        }

        protected void prepareBuild() {
        }

        @SuppressWarnings("unchecked")
        protected C buildContainer() {
            String imageName = TestContainersSettings.getDockerImageName(image);

            C container = (C) new GenericContainer<>(imageName);

            if (network != null) {
                container.withNetwork(network);
                if (serviceName != null) {
                    container.withNetworkAliases(serviceName);
                } else if (containerName != null) {
                    container.withNetworkAliases(containerName);
                }
            }

            return container;
        }

        protected void configureContainer(C container) {
            container.withLabels(labels);
            container.withEnv(env);

            exposedPorts.forEach(container::addExposedPort);
            container.setPortBindings(portBindings);

            volumeMounts.forEach(container::withCopyFileToContainer);

            if (waitStrategy != null) {
                container.waitingFor(waitStrategy);
            }

            container.withStartupTimeout(startupTimeout);

            if (!commandLine.isEmpty()) {
                container.withCommand(commandLine.toArray(String[]::new));
            }
        }

        @Override
        public T build() {
            prepareBuild();

            if (container == null) {
                container = buildContainer();
            }

            configureContainer(container);

            if (containerName == null && image != null) {
                if (image.contains(":")) {
                    containerName = image.split(":")[0];
                } else {
                    containerName = image;
                }
            }

            return doBuild();
        }
    }
}
