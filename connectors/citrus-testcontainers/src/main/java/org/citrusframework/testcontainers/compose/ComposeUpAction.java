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

import java.lang.reflect.Field;
import java.time.Duration;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

import org.citrusframework.TestResource;
import org.citrusframework.TestResourceAware;
import org.citrusframework.api.actions.testcontainers.TestcontainersComposeUpActionBuilder;
import org.citrusframework.context.TestContext;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.spi.Resource;
import org.citrusframework.spi.Resources;
import org.citrusframework.testcontainers.TestContainersSettings;
import org.citrusframework.testcontainers.actions.AbstractTestcontainersAction;
import org.citrusframework.testcontainers.actions.TestcontainersActionBuilder;
import org.citrusframework.testcontainers.actions.TestcontainersResource;
import org.citrusframework.util.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.testcontainers.containers.ComposeContainer;
import org.testcontainers.containers.ContainerState;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.containers.wait.strategy.WaitStrategy;
import org.testcontainers.utility.Base58;

import static org.citrusframework.testcontainers.TestcontainersHelper.getEnvVarName;

public class ComposeUpAction extends AbstractTestcontainersAction implements TestResourceAware {

    private final ComposeContainer container;
    private final String containerName;

    private final boolean autoRemoveResources;

    private final Map<String, Integer> exposedServices;

    /** Resources of the service containers started by this action, exposed to the test report */
    private final List<TestResource> resources = new CopyOnWriteArrayList<>();

    private final TestcontainersActionBuilder testcontainers = new TestcontainersActionBuilder();

    /** Logger */
    private static final Logger logger = LoggerFactory.getLogger(ComposeUpAction.class);

    public ComposeUpAction(Builder builder) {
        super("compose-up", builder);

        this.container = builder.container;
        this.containerName = builder.containerName;
        this.autoRemoveResources = builder.autoRemoveResources;
        this.exposedServices = builder.exposedServices;
    }

    @Override
    public void doExecute(TestContext context) {
        container.start();

        Map<String, ContainerState> discoveredServices = discoverServiceContainers();
        if (!discoveredServices.isEmpty()) {
            discoveredServices.forEach((instanceName, serviceContainer) ->
                    resources.add(new TestcontainersResource(instanceName.replaceFirst("[-_]\\d+$", ""), serviceContainer)));
        } else {
            for (String serviceName : exposedServices.keySet()) {
                container.getContainerByServiceName(serviceName)
                        .ifPresent(serviceContainer -> resources.add(new TestcontainersResource(serviceName, serviceContainer)));
            }
        }
        ComposeDownAction.registerResources(context, container, resources);

        if (containerName != null && !context.getReferenceResolver().isResolvable(containerName)) {
            context.getReferenceResolver().bind(containerName, container);
        }

        exposeConnectionSettings(container, context);

        if (autoRemoveResources) {
            context.doFinally(testcontainers
                    .compose()
                    .down()
                    .container(container));
        }
    }

    @Override
    public List<TestResource> getTestResources() {
        return List.copyOf(resources);
    }

    /**
     * Reads Testcontainers' internal service map when available. Any reflection failure falls back to
     * the public exposed-service lookup, without affecting compose startup or shutdown.
     */
    private Map<String, ContainerState> discoverServiceContainers() {
        Map<String, ContainerState> discovered = new LinkedHashMap<>();
        try {
            Field delegateField = ComposeContainer.class.getDeclaredField("composeDelegate");
            if (!delegateField.trySetAccessible()) {
                return Map.of();
            }
            Object delegate = delegateField.get(container);
            if (delegate == null) {
                return Map.of();
            }

            Class<?> delegateType = Class.forName("org.testcontainers.containers.ComposeDelegate");
            Field servicesField = delegateType.getDeclaredField("serviceInstanceMap");
            if (!servicesField.trySetAccessible()) {
                return Map.of();
            }
            Object services = servicesField.get(delegate);
            if (services instanceof Map<?, ?> serviceMap) {
                serviceMap.forEach((instanceName, serviceContainer) -> {
                    if (instanceName instanceof String name && serviceContainer instanceof ContainerState state) {
                        discovered.put(name, state);
                    }
                });
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            logger.debug("Unable to discover all compose services; using exposed services only", e);
            return Map.of();
        }
        return discovered;
    }

    /**
     * Sets the connection settings in current test context in the form of test variables.
     * @param container
     * @param context
     */
    protected void exposeConnectionSettings(ComposeContainer container, TestContext context) {
        for (Map.Entry<String, Integer> service : exposedServices.entrySet()) {
            String containerType = service.getKey().toUpperCase().replaceAll("-", "_").replaceAll("\\.", "_");

            Optional<ContainerState> containerState = container.getContainerByServiceName(service.getKey());
            if (containerState.isPresent()) {
                if (containerState.get().getContainerId() != null) {
                    String dockerContainerId = containerState.get().getContainerId().substring(0, 12);
                    String dockerContainerName = containerState.get().getContainerInfo().getName();

                    if (dockerContainerName.startsWith("/")) {
                        dockerContainerName = dockerContainerName.substring(1);
                    }

                    context.setVariable(getEnvVarName(containerType, "SERVICE_HOST"), container.getServiceHost(service.getKey(), service.getValue()));
                    context.setVariable(getEnvVarName(containerType, "SERVICE_PORT"), container.getServicePort(service.getKey(), service.getValue()));

                    context.setVariable(getEnvVarName(containerType, "HOST"), containerState.get().getHost());
                    context.setVariable(getEnvVarName(containerType, "CONTAINER_IP"), container.getServiceHost(service.getKey(), service.getValue()));
                    context.setVariable(getEnvVarName(containerType, "CONTAINER_ID"), dockerContainerId);
                    context.setVariable(getEnvVarName(containerType, "CONTAINER_NAME"), dockerContainerName);

                    if (!containerState.get().getExposedPorts().isEmpty()) {
                        context.setVariable(getEnvVarName(containerType, "PORT"), containerState.get().getFirstMappedPort());
                    }
                }
            }
        }

    }

    /**
     * Action builder.
     */
    public static class Builder extends AbstractTestcontainersAction.Builder<ComposeUpAction, Builder>
            implements TestcontainersComposeUpActionBuilder<ComposeContainer, ComposeUpAction, Builder> {

        private ComposeContainer container;

        private String containerName = ComposeContainerSettings.getContainerName();

        private String filePath;

        private Resource fileResource;

        private Duration startupTimeout = Duration.ofSeconds(TestContainersSettings.getStartupTimeout());

        private boolean autoRemoveResources = TestContainersSettings.isAutoRemoveResources();

        private final Map<String, Integer> exposedServices = new HashMap<>();

        private final Map<String, WaitStrategy> waitStrategies = new HashMap<>();

        public Builder() {
            withStartupTimeout(ComposeContainerSettings.getStartupTimeout());
        }

        @Override
        public Builder containerName(String name) {
            this.containerName = name;
            return self;
        }

        @Override
        public Builder container(ComposeContainer container) {
            this.container = container;
            return self;
        }

        @Override
        public Builder container(String name, ComposeContainer container) {
            this.containerName = name;
            this.container = container;
            return self;
        }

        @Override
        public Builder file(String filePath) {
            this.filePath = filePath;
            return this;
        }

        @Override
        public Builder file(Resource fileResource) {
            this.fileResource = fileResource;
            return this;
        }

        @Override
        public Builder withStartupTimeout(int timeout) {
            this.startupTimeout = Duration.ofSeconds(timeout);
            return this;
        }

        @Override
        public Builder withStartupTimeout(Duration timeout) {
            this.startupTimeout = timeout;
            return this;
        }

        @Override
        public Builder autoRemove(boolean enabled) {
            this.autoRemoveResources = enabled;
            return self;
        }

        @Override
        public Builder withExposedService(String serviceName, int port) {
            this.exposedServices.put(serviceName, port);
            return self;
        }

        @Override
        public Builder withExposedService(String serviceName, int port, Object o) {
            if (o instanceof WaitStrategy strategy) {
                this.exposedServices.put(serviceName, port);
                this.waitStrategies.put(serviceName, strategy);
            } else {
                throw new CitrusRuntimeException("Unsupported wait strategy type, expected WaitStrategy, but got: %s".formatted(o.getClass().getName()));
            }

            return self;
        }

        public Builder withExposedService(String serviceName, int port, WaitStrategy waitStrategy) {
            this.exposedServices.put(serviceName, port);
            this.waitStrategies.put(serviceName, waitStrategy);
            return self;
        }

        @Override
        public Builder withExposedServices(Map<String, Integer> services) {
            exposedServices.putAll(services);
            return self;
        }

        @Override
        public Builder withWaitStrategy(String serviceName, Object o) {
            if (o instanceof WaitStrategy strategy) {
                this.waitStrategies.put(serviceName, strategy);
            } else {
                throw new CitrusRuntimeException("Unsupported wait strategy type, expected WaitStrategy, but got: %s".formatted(o.getClass().getName()));
            }

            return self;
        }

        public Builder withWaitStrategy(String serviceName, WaitStrategy waitStrategy) {
            this.waitStrategies.put(serviceName, waitStrategy);
            return self;
        }

        @Override
        public Builder withWaitStrategies(Map<String, Object> strategies) {
            strategies.forEach(this::withWaitStrategy);
            return self;
        }

        @Override
        public ComposeUpAction doBuild() {
            String identifier = StringUtils.hasText(containerName) ? containerName.toLowerCase() : Base58.randomString(6).toLowerCase();

            if (fileResource != null) {
                container = new ComposeContainer(identifier, fileResource.file());
            } else if (StringUtils.hasText(filePath)) {
                container = new ComposeContainer(identifier, Resources.create(filePath).file());
            } else if (referenceResolver != null) {
                if (StringUtils.hasText(containerName) && referenceResolver.isResolvable(containerName, ComposeContainer.class)) {
                    container = referenceResolver.resolve(containerName, ComposeContainer.class);
                } else if (referenceResolver.isResolvable(ComposeContainer.class)) {
                    container = referenceResolver.resolve(ComposeContainer.class);
                }
            }

            if (container == null && Resources.create("compose.yaml").exists()) {
                container = new ComposeContainer(identifier, Resources.create("compose.yaml").file());
            }

            if (container == null) {
                throw new CitrusRuntimeException("Missing proper ComposeContainer specification - either provide a container name or compose file resource");
            }

            for (Map.Entry<String, Integer> service : exposedServices.entrySet()) {
                WaitStrategy waitStrategy = waitStrategies.getOrDefault(service.getKey(), Wait.forListeningPort().withStartupTimeout(startupTimeout));
                container.withExposedService(service.getKey(), service.getValue(), waitStrategy);
            }

            return new ComposeUpAction(this);
        }
    }
}
