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

package org.citrusframework.camel.actions.infra;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.apache.camel.catalog.CamelCatalog;
import org.apache.camel.catalog.DefaultCamelCatalog;
import org.apache.camel.impl.DefaultCamelContext;
import org.citrusframework.TestResource;
import org.citrusframework.TestResourceAware;
import org.citrusframework.api.actions.camel.CamelInfraRunActionBuilder;
import org.citrusframework.camel.actions.AbstractCamelAction;
import org.citrusframework.camel.cli.CamelCliSettings;
import org.citrusframework.context.TestContext;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.util.ClassLoaderHelper;
import org.citrusframework.util.ReflectionHelper;
import org.citrusframework.util.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import static org.citrusframework.camel.dsl.CamelSupport.camel;

/**
 * Starts Camel infra service from Camel catalog.
 * Uses Java reflection to initialize the service and calls initialize method on the infrastructure service to start the service.
 * Exposes service properties such as host, port, serviceUrl as test variables.
 * Saves service instance and metadata to the test context for later reference (e.g. when stopping the service.
 * Supports auto removal of the service after the test has finished.
 * Optionally reuses a service that has been started with the Camel CLI before the test. The test never stops such a service.
 */
public class CamelRunInfraAction extends AbstractCamelAction implements TestResourceAware {

    /** Logger */
    private static final Logger logger = LoggerFactory.getLogger(CamelRunInfraAction.class);

    /** Error reported by Docker and Podman when the container name is in use, quotes may be escaped as part of a Json message */
    private static final Pattern CONTAINER_NAME_CONFLICT_PATTERN = Pattern.compile(
            "container name \\\\*\"/?([^\"\\\\]+)\\\\*\" is already in use", Pattern.CASE_INSENSITIVE);

    private final CamelCatalog catalog;

    private final String serviceName;
    private final String implementation;

    private final int port;
    private final boolean fixedPort;

    private final boolean reuse;
    private final Path camelDir;

    private final boolean autoRemove;
    private final boolean dumpServiceOutput;

    /** Resource of the Camel infra service started or reused by this action, exposed to the test report */
    private CamelInfraResource resource;

    protected CamelRunInfraAction(Builder builder) {
        super("infra:run", builder);

        this.catalog = builder.catalog;
        this.serviceName = builder.serviceName;
        this.implementation = builder.implementation;
        this.fixedPort = builder.fixedPort;
        this.port = builder.port;
        this.reuse = builder.reuse;
        this.camelDir = builder.camelDir;
        this.autoRemove = builder.autoRemove;
        this.dumpServiceOutput = builder.dumpServiceOutput;
    }

    @Override
    public void doExecute(TestContext context) {
        String resolvedServiceName = context.replaceDynamicContentInString(serviceName);
        String resolvedImplementation = Optional.ofNullable(implementation).map(context::replaceDynamicContentInString).orElse(null);
        String fullServiceName = StringUtils.hasText(resolvedImplementation) ? resolvedServiceName + "." + resolvedImplementation : resolvedServiceName;

        try {
            Optional<InfraService> infraService = InfraServiceUtils.resolveInfraService(catalog, resolvedServiceName, resolvedImplementation);

            if (infraService.isEmpty()) {
                throw new CitrusRuntimeException("Failed to resolve Camel infra service for '%s'".formatted(fullServiceName));
            }

            if (reuse) {
                Optional<RunningInfraService> runningService = RunningInfraService.find(camelDir, resolvedServiceName);
                if (runningService.isPresent()) {
                    reuseService(runningService.get(), infraService.get(), fullServiceName, context);
                    return;
                }
            }

            logger.info("Starting Camel infra service '{}' ...", fullServiceName);

            int servicePort = port;
            if (servicePort < 0) {
                servicePort = CamelInfraSettings.getServicePort(fullServiceName);
            }

            // Set the fixed port property BEFORE instantiating the service so it uses fixed ports
            boolean useFixedPort = fixedPort || servicePort > 0;
            System.setProperty(CamelInfraSettings.CAMEL_INFRA_FIXED_PORT_PROPERTY, String.valueOf(useFixedPort));
            // Set the port property if a specific port was requested
            if (servicePort > 0) {
                System.setProperty(CamelInfraSettings.CAMEL_INFRA_PORT_PROPERTY, String.valueOf(servicePort));
            }

            ClassLoader classLoader = ClassLoaderHelper.getClassLoader();
            Class<?> serviceType = Class.forName(infraService.get().service(), true, classLoader);
            Object instance = Class.forName(infraService.get().implementation(), true, classLoader).getDeclaredConstructor().newInstance();

            if (isNotInfrastructureService(instance)) {
                throw new CitrusRuntimeException("Camel infra service '%s' is not an infrastructure service".formatted(instance.getClass().getName()));
            }

            if (dumpServiceOutput) {
                if (Arrays.stream(instance.getClass().getInterfaces()).anyMatch(c -> c.getName().contains("ContainerService"))) {
                    Path workDir = CamelCliSettings.getWorkDir();
                    Path logFile = workDir.resolve(String.format("camel-infra-%s-output.txt", fullServiceName));
                    Object containerLogConsumer = Class.forName("org.apache.camel.test.infra.common.CamelLogConsumer", true, classLoader)
                            .getConstructor(Path.class, boolean.class).newInstance(logFile, true);

                    instance.getClass()
                            .getMethod("followLog", Class.forName("org.testcontainers.containers.output.BaseConsumer", true, classLoader))
                            .invoke(instance, containerLogConsumer);
                }
            }

            // Start the service now
            instance.getClass().getMethod("initialize").invoke(instance);

            HashMap<String, Object> serviceProperties = new HashMap<>();
            ReflectionHelper.doWithMethods(serviceType, method -> {
                if (method.getParameterCount() == 0 &&
                        !method.getName().equals("initialize") &&
                        !method.getName().equals("close") &&
                        !method.getName().equals("shutdown") &&
                        !method.getName().contains("registerProperties")) {
                    try {
                        serviceProperties.put(method.getName(), method.invoke(instance));
                    } catch (InvocationTargetException e) {
                        // do nothing ignore
                    }
                }
            });

            exposeService(fullServiceName, infraService.get(), instance, serviceProperties, context);

            if (autoRemove) {
                context.doFinally(camel()
                        .infra()
                        .stop()
                        .meta(infraService.get())
                        .instance(instance)
                );
            }

            logger.info("Successfully started Camel infra service '{}'", fullServiceName);
        } catch (IOException | ClassNotFoundException | NoSuchMethodException | InstantiationException |
                 IllegalAccessException | InvocationTargetException e) {
            throw new CitrusRuntimeException(getErrorMessage(e, resolvedServiceName, fullServiceName), e);
        }
    }

    /**
     * Uses the service that is running already instead of starting a new one. Does not register the service for auto removal,
     * because it has not been started by the test.
     */
    private void reuseService(RunningInfraService runningService, InfraService infraService, String fullServiceName, TestContext context) {
        if (!runningService.serviceName().equals(fullServiceName)) {
            logger.warn("Can not verify that the running Camel infra service '{}' uses the requested implementation '{}'",
                    runningService.serviceName(), fullServiceName);
        }

        exposeService(fullServiceName, infraService, runningService, runningService.properties(), context);

        logger.info("Reusing running Camel infra service '{}' (PID: {})", fullServiceName, runningService.pid());
    }

    /**
     * Exposes the service instance, its metadata and its properties as test variables.
     */
    private void exposeService(String fullServiceName, InfraService infraService, Object instance,
                               Map<String, Object> serviceProperties, TestContext context) {
        context.setVariable("%s%s:meta".formatted(CamelInfraSettings.CAMEL_INFRA_PROPERTY_PREFIX, fullServiceName.toLowerCase()), infraService);
        context.setVariable("%s%s".formatted(CamelInfraSettings.CAMEL_INFRA_PROPERTY_PREFIX, fullServiceName.toLowerCase()), instance);

        if (logger.isDebugEnabled()) {
            logger.debug("Camel infra service properties: {}", serviceProperties.entrySet()
                    .stream()
                    .map((entry) -> context.getLogModifier().mask("%s='%s'".formatted(entry.getKey(), entry.getValue())))
                    .collect(Collectors.joining(System.lineSeparator())));
        }

        String serviceVariableName = fullServiceName.replaceAll("[^a-zA-Z0-9]", "_").toUpperCase();
        exposeServiceProperties(serviceProperties, serviceVariableName, context);

        resource = new CamelInfraResource(fullServiceName, instance, serviceProperties, context.getLogModifier());
        context.setVariable(fullServiceName.toLowerCase() + CamelInfraResource.CONTEXT_VARIABLE_SUFFIX, resource);
    }

    /**
     * Explains the error when the service failed to start, because a container with the same fixed name exists already.
     */
    private String getErrorMessage(Throwable error, String resolvedServiceName, String fullServiceName) {
        Optional<String> containerName = findConflictingContainer(error);
        if (containerName.isEmpty()) {
            return "Failed to run Camel infra service '%s'".formatted(fullServiceName);
        }

        if (RunningInfraService.find(camelDir, resolvedServiceName).isPresent()) {
            return ("Camel infra service '%s' is already running on this machine (container %s). " +
                    "Stop it with 'camel infra stop %s', or enable the 'reuse' option to use the running service")
                    .formatted(fullServiceName, containerName.get(), resolvedServiceName);
        }

        return ("Failed to run Camel infra service '%s' because the container %s already exists on this machine. " +
                "The container does not belong to a service started with 'camel infra run', so it can not be reused. " +
                "Remove the container, or do not use a fixed port").formatted(fullServiceName, containerName.get());
    }

    private static Optional<String> findConflictingContainer(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause.getMessage() != null) {
                Matcher matcher = CONTAINER_NAME_CONFLICT_PATTERN.matcher(cause.getMessage());
                if (matcher.find()) {
                    return Optional.of(matcher.group(1));
                }
            }
        }

        return Optional.empty();
    }

    /**
     * When true the action uses a running service that has been started with the Camel CLI.
     */
    public boolean isReuse() {
        return reuse;
    }

    @Override
    public List<TestResource> getTestResources() {
        return resource == null ? List.of() : List.of(resource);
    }

    @SuppressWarnings("unchecked")
    private void exposeServiceProperties(Map<String, Object> serviceProperties, String serviceVariableName, TestContext context) {
        serviceProperties.forEach((key, value) -> {
            if (value instanceof Map valueMap) {
                exposeServiceProperties(valueMap, serviceVariableName, context);
            }

            String name = "%s%s_%s".formatted(CamelInfraSettings.CAMEL_INFRA_ENV_PREFIX, serviceVariableName, normalizeKey(key));
            context.setVariable(name, Optional.ofNullable(value).orElse(""));
            logger.info("Exposing service property {}",
                    context.getLogModifier().mask("%s='%s'".formatted(name, Optional.ofNullable(value).orElse(""))));
        });
    }

    private static String normalizeKey(String key) {
        String result =  key.replaceAll("([A-Z])", "_$1");

        if (result.startsWith("get_")) {
            result = result.replaceFirst("get_", "").toUpperCase();
        }

        if (result.startsWith("is_")) {
            result = result.replaceFirst("is_", "").toUpperCase();
        }

        return result.replaceAll("\\.", "_").toUpperCase();
    }

    private static boolean isNotInfrastructureService(Object instance) {
        AtomicBoolean matchesCriteria = new AtomicBoolean(false);
        ReflectionHelper.doWithMethods(instance.getClass(), method -> {
            if (method.getName().contains("initialize")) {
                matchesCriteria.set(true);
            }
        });

        return !matchesCriteria.get();
    }

    /**
     * Action builder.
     */
    public static class Builder extends AbstractCamelAction.Builder<CamelRunInfraAction, Builder>
            implements CamelInfraRunActionBuilder<CamelRunInfraAction, Builder> {

        private String serviceName;
        private String implementation;

        private int port = CamelInfraSettings.port();
        private boolean fixedPort = CamelInfraSettings.isFixedPort();

        private boolean reuse = CamelInfraSettings.isReuse();
        private Path camelDir = RunningInfraService.getDefaultCamelDir();

        private String catalogName;
        private CamelCatalog catalog;

        private boolean autoRemove = CamelInfraSettings.isAutoRemoveServices();
        private boolean dumpServiceOutput = CamelInfraSettings.isDumpServiceOutput();

        public Builder() {
            // Camel context is optional for this action - set a default context so users do not have to set it explicitly
            camelContext = new DefaultCamelContext();
        }

        @Override
        public Builder service(String serviceName, String implementation) {
            this.serviceName = serviceName;
            this.implementation = implementation;
            return this;
        }

        @Override
        public Builder service(String serviceName) {
            if (serviceName.contains(".")) {
                String[] tokens = serviceName.split("\\.", 2);
                this.serviceName = tokens[0];
                this.implementation = tokens[1];
            } else {
                this.serviceName = serviceName;
            }

            return this;
        }

        @Override
        public Builder implementation(String implementation) {
            this.implementation = implementation;
            return this;
        }

        @Override
        public Builder port(int port) {
            this.port = port;
            return this;
        }

        @Override
        public Builder fixedPort(boolean fixedPort) {
            this.fixedPort = fixedPort;
            return this;
        }

        @Override
        public Builder reuse(boolean reuse) {
            this.reuse = reuse;
            return this;
        }

        /**
         * Sets the directory where the Camel CLI saves the state of running services.
         */
        Builder camelDir(Path camelDir) {
            this.camelDir = camelDir;
            return this;
        }

        @Override
        public Builder autoRemove(boolean autoRemove) {
            this.autoRemove = autoRemove;
            return this;
        }

        @Override
        public Builder dumpServiceOutput(boolean dumpServiceOutput) {
            this.dumpServiceOutput = dumpServiceOutput;
            return this;
        }

        @Override
        public Builder catalog(String name) {
            this.catalogName = name;
            return this;
        }

        @Override
        public Builder catalog(Object o) {
            if (o instanceof CamelCatalog catalog) {
                this.catalog = catalog;
            } else {
                throw new CitrusRuntimeException("Invalid catalog object, expected CamelCatalog, but got %s".formatted(o.getClass().getName()));
            }

            return this;
        }

        public Builder catalog(CamelCatalog catalog) {
            this.catalog = catalog;
            return this;
        }

        @Override
        protected CamelRunInfraAction doBuild() {
            if (StringUtils.hasText(catalogName) && referenceResolver != null) {
                if (referenceResolver.isResolvable(catalogName, CamelCatalog.class))  {
                    catalog = referenceResolver.resolve(catalogName, CamelCatalog.class);
                } else {
                    throw new CitrusRuntimeException("Missing Camel catalog for name '%s'");
                }
            }

            if (catalog == null) {
                if (referenceResolver != null && referenceResolver.isResolvable(CamelCatalog.class)) {
                    catalog = referenceResolver.resolve(CamelCatalog.class);
                } else {
                    catalog = new DefaultCamelCatalog();
                }
            }

            return new CamelRunInfraAction(this);
        }
    }
}
