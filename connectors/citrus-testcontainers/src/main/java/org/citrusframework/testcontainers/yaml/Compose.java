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

package org.citrusframework.testcontainers.yaml;

import java.net.MalformedURLException;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;

import org.citrusframework.TestActor;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.spi.ReferenceResolver;
import org.citrusframework.spi.ReferenceResolverAware;
import org.citrusframework.testcontainers.TestContainersSettings;
import org.citrusframework.testcontainers.WaitStrategyHelper;
import org.citrusframework.testcontainers.actions.AbstractTestcontainersAction;
import org.citrusframework.testcontainers.compose.ComposeDownAction;
import org.citrusframework.testcontainers.compose.ComposeUpAction;
import org.citrusframework.util.ObjectHelper;
import org.citrusframework.util.StringUtils;
import org.citrusframework.api.yaml.SchemaProperty;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.containers.wait.strategy.WaitStrategy;

import static org.citrusframework.api.yaml.SchemaProperty.Kind.ACTION;

public class Compose extends AbstractTestcontainersAction.Builder<AbstractTestcontainersAction, Compose> implements ReferenceResolverAware {

    private AbstractTestcontainersAction.Builder<? extends AbstractTestcontainersAction, ?> delegate;

    @SchemaProperty(kind = ACTION, group = "testcontainers:compose", description = "Starts services from a Docker Compose file.")
    public void setUp(Up composeUp) {
        ComposeUpAction.Builder builder = new ComposeUpAction.Builder();

        builder.containerName(composeUp.getName());
        builder.file(composeUp.getFile());
        builder.autoRemove(composeUp.isAutoRemove());

        if (composeUp.getStartUpTimeout() > 0) {
            builder.withStartupTimeout(composeUp.getStartUpTimeout());
        }

        composeUp.getExposedServices().forEach(exposedService -> {
            if (exposedService.getWaitFor() != null) {
                WaitStrategy waitStrategy;
                if (exposedService.getWaitFor().isDisabled()) {
                    waitStrategy = WaitStrategyHelper.getNoopStrategy();
                } else if (exposedService.getWaitFor().getHttp() != null) {
                    Start.HttpWait http = exposedService.getWaitFor().getHttp();
                    waitStrategy = WaitStrategyHelper.waitForHttp(
                            http.getPath(),
                            http.getPort(),
                            http.getStatusCode(),
                            http.isTls(),
                            http.isAllowInsecure(),
                            http.getBasicAuth() != null ? http.getBasicAuth().getUsername() : null,
                            http.getBasicAuth() != null ? http.getBasicAuth().getPassword() : null,
                            http.getResponseContains()
                    );
                } else if (StringUtils.hasText(exposedService.getWaitFor().getLogMessage())) {
                    waitStrategy = WaitStrategyHelper.waitFor(exposedService.getWaitFor().getLogMessage(), exposedService.getWaitFor().getTimes());
                } else if (exposedService.getWaitFor().isHealthCheck()) {
                    waitStrategy = WaitStrategyHelper.waitForHealthcheck();
                } else if (exposedService.getWaitFor().isListeningPort()) {
                    waitStrategy = WaitStrategyHelper.waitForListeningPort();
                } else if (StringUtils.hasText(exposedService.getWaitFor().getUrl())) {
                    try {
                        waitStrategy = WaitStrategyHelper.waitFor(URI.create(exposedService.getWaitFor().getUrl()).toURL());
                    } catch (IllegalArgumentException | MalformedURLException e) {
                        throw new CitrusRuntimeException("Invalid Http(s) URL to wait for: %s".formatted(exposedService.getWaitFor().getUrl()), e);
                    }
                } else {
                    waitStrategy = Wait.defaultWaitStrategy();
                }

                builder.withExposedService(exposedService.getName(), exposedService.getPort(), waitStrategy);
            } else {
                builder.withExposedService(exposedService.getName(), exposedService.getPort());
            }
        });

        delegate = builder;
    }

    @SchemaProperty(kind = ACTION, group = "testcontainers:compose", description = "Stops services started from a Docker Compose file.")
    public void setDown(Down composeDown) {
        ComposeDownAction.Builder builder = new ComposeDownAction.Builder();
        builder.containerName(composeDown.getName());
        delegate = builder;
    }

    @Override
    public Compose description(String description) {
        delegate.description(description);
        return this;
    }

    @Override
    public Compose actor(TestActor actor) {
        delegate.actor(actor);
        return this;
    }

    @Override
    public void setReferenceResolver(ReferenceResolver referenceResolver) {
        this.delegate.setReferenceResolver(referenceResolver);
    }

    @Override
    public AbstractTestcontainersAction doBuild() {
        ObjectHelper.assertNotNull(delegate);
        return delegate.build();
    }

    public static class Up {

        private String name;

        private String file;

        private int startUpTimeout;

        protected boolean autoRemove = TestContainersSettings.isAutoRemoveResources();

        protected List<ExposedService> exposedServices;

        public String getName() {
            return name;
        }

        @SchemaProperty(description = "Container name for the Compose stack.")
        public void setName(String name) {
            this.name = name;
        }

        public String getFile() {
            return file;
        }

        @SchemaProperty(description = "Path to the Docker Compose file.")
        public void setFile(String file) {
            this.file = file;
        }

        public boolean isAutoRemove() {
            return autoRemove;
        }

        @SchemaProperty(description = "Automatically remove containers after shutdown.")
        public void setAutoRemove(boolean autoRemove) {
            this.autoRemove = autoRemove;
        }

        public int getStartUpTimeout() {
            return startUpTimeout;
        }

        @SchemaProperty(description = "Startup timeout in milliseconds.")
        public void setStartUpTimeout(int startUpTimeout) {
            this.startUpTimeout = startUpTimeout;
        }

        @SchemaProperty(description = "Services to expose with optional wait strategies.")
        public void setExposedServices(List<ExposedService> services) {
            this.exposedServices = services;
        }

        public List<ExposedService> getExposedServices() {
            if (exposedServices == null) {
                exposedServices = new ArrayList<>();
            }
            return exposedServices;
        }
    }

    public static class ExposedService {

        protected String name;

        protected int port;

        protected WaitFor waitFor;

        public String getName() {
            return name;
        }

        @SchemaProperty(description = "Exposed service name.")
        public void setName(String value) {
            this.name = value;
        }

        public int getPort() {
            return port;
        }

        @SchemaProperty(description = "Exposed service port.")
        public void setPort(int port) {
            this.port = port;
        }

        public WaitFor getWaitFor() {
            return waitFor;
        }

        @SchemaProperty(description = "Wait strategy for the exposed service.")
        public void setWaitFor(WaitFor waitFor) {
            this.waitFor = waitFor;
        }

        public static class WaitFor {

            private String logMessage;

            private int times = 1;

            private String url;

            private Start.HttpWait http;

            private boolean healthCheck;

            private boolean listeningPort;

            private boolean disabled;

            public String getLogMessage() {
                return logMessage;
            }

            @SchemaProperty(description = "Wait until this log message appears.")
            public void setLogMessage(String logMessage) {
                this.logMessage = logMessage;
            }

            public int getTimes() {
                return times;
            }

            @SchemaProperty(description = "Number of times the log message must appear. Used with logMessage.")
            public void setTimes(int times) {
                this.times = times;
            }

            public String getUrl() {
                return url;
            }

            @SchemaProperty(description = "Wait until this URL becomes available.")
            public void setUrl(String url) {
                this.url = url;
            }

            public Start.HttpWait getHttp() {
                return http;
            }

            @SchemaProperty(description = "Wait for an HTTP endpoint to become available with configurable port, status code, TLS, basic auth and response matching.")
            public void setHttp(Start.HttpWait http) {
                this.http = http;
            }

            public boolean isHealthCheck() {
                return healthCheck;
            }

            @SchemaProperty(description = "Wait for the Docker health check to report healthy.")
            public void setHealthCheck(boolean healthCheck) {
                this.healthCheck = healthCheck;
            }

            public boolean isListeningPort() {
                return listeningPort;
            }

            @SchemaProperty(description = "Wait for the container port to start listening.")
            public void setListeningPort(boolean listeningPort) {
                this.listeningPort = listeningPort;
            }

            public boolean isDisabled() {
                return disabled;
            }

            @SchemaProperty(description = "Disable the wait strategy.")
            public void setDisabled(boolean disabled) {
                this.disabled = disabled;
            }
        }
    }

    public static class Down {

        private String name;

        public String getName() {
            return name;
        }

        @SchemaProperty(required = true, description = "Container name of the Compose stack to stop.")
        public void setName(String name) {
            this.name = name;
        }
    }
}
