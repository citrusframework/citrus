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

package org.citrusframework.testcontainers.xml;

import java.net.MalformedURLException;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import jakarta.xml.bind.annotation.XmlAccessType;
import jakarta.xml.bind.annotation.XmlAccessorType;
import jakarta.xml.bind.annotation.XmlAttribute;
import jakarta.xml.bind.annotation.XmlElement;
import jakarta.xml.bind.annotation.XmlRootElement;
import jakarta.xml.bind.annotation.XmlType;
import jakarta.xml.bind.annotation.XmlValue;
import org.citrusframework.TestActor;
import org.citrusframework.api.actions.testcontainers.aws2.AwsService;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.spi.ReferenceResolver;
import org.citrusframework.spi.ReferenceResolverAware;
import org.citrusframework.spi.Resources;
import org.citrusframework.testcontainers.TestContainersSettings;
import org.citrusframework.testcontainers.WaitStrategyHelper;
import org.citrusframework.testcontainers.actions.AbstractTestcontainersAction;
import org.citrusframework.testcontainers.actions.StartTestcontainersAction;
import org.citrusframework.testcontainers.aws2.FlociSettings;
import org.citrusframework.testcontainers.aws2.LocalStackSettings;
import org.citrusframework.testcontainers.aws2.StartFlociAction;
import org.citrusframework.testcontainers.aws2.StartLocalStackAction;
import org.citrusframework.testcontainers.kafka.StartKafkaAction;
import org.citrusframework.testcontainers.mongodb.StartMongoDBAction;
import org.citrusframework.testcontainers.postgresql.StartPostgreSQLAction;
import org.citrusframework.testcontainers.redpanda.StartRedpandaAction;
import org.citrusframework.util.ObjectHelper;
import org.citrusframework.util.StringUtils;

@XmlRootElement(name = "start")
public class Start extends AbstractTestcontainersAction.Builder<StartTestcontainersAction<?>, Start> implements ReferenceResolverAware {

    private StartTestcontainersAction.AbstractBuilder<?, ?, ?> delegate;

    @XmlElement
    public void setContainer(Container container) {
        StartTestcontainersAction.Builder<?> builder = new StartTestcontainersAction.Builder<>();
        configureStartActionBuilder(builder, container);
        delegate = builder;
    }

    @XmlElement(name = "localstack")
    public void setLocalstack(LocalStack container) {
        StartLocalStackAction.Builder builder = new StartLocalStackAction.Builder();
        if (container.getVersion() != null) {
            builder.version(container.getVersion());
        }

        builder.autoCreateClients(container.isAutoCreateClients());

        if (StringUtils.hasText(container.getAuthToken())) {
            builder.authToken(container.getAuthToken());
        }

        if (StringUtils.hasText(container.getSecretKey())) {
            builder.secretKey(container.getSecretKey());
        }

        if (StringUtils.hasText(container.getAccessKey())) {
            builder.accessKey(container.getAccessKey());
        }

        if (StringUtils.hasText(container.getRegion())) {
            builder.region(container.getRegion());
        }

        if (container.getOptions() != null) {
            container.getOptions().getOptions().forEach(option -> builder.withOption(option.getName(), option.getValue()));
        }

        configureStartActionBuilder(builder, container);

        if (container.getServices() != null) {
            container.getServices().getServices().forEach(service -> builder.withService(AwsService.valueOf(service)));
        }

        if (container.getServiceList() != null) {
            Stream.of(container.getServiceList().split(",")).forEach(service -> builder.withService(AwsService.valueOf(service)));
        }

        delegate = builder;
    }

    @XmlElement
    public void setFloci(Floci container) {
        StartFlociAction.Builder builder = new StartFlociAction.Builder();
        if (container.getVersion() != null) {
            builder.version(container.getVersion());
        }

        builder.autoCreateClients(container.isAutoCreateClients());

        if (StringUtils.hasText(container.getAccountId())) {
            builder.accountId(container.getAccountId());
        }

        if (StringUtils.hasText(container.getAvailabilityZone())) {
            builder.availabilityZone(container.getAvailabilityZone());
        }

        if (StringUtils.hasText(container.getRegion())) {
            builder.region(container.getRegion());
        }

        if (container.getOptions() != null) {
            container.getOptions().getOptions().forEach(option -> builder.withOption(option.getName(), option.getValue()));
        }

        configureStartActionBuilder(builder, container);

        if (container.getServices() != null) {
            container.getServices().getServices().forEach(service -> builder.withService(AwsService.valueOf(service)));
        }

        if (container.getServiceList() != null) {
            Stream.of(container.getServiceList().split(",")).forEach(service -> builder.withService(AwsService.valueOf(service)));
        }

        delegate = builder;
    }

    @XmlElement(name = "mongodb")
    public void setMongodb(MongoDB container) {
        StartMongoDBAction.Builder builder = new StartMongoDBAction.Builder();
        if (container.getVersion() != null) {
            builder.version(container.getVersion());
        }

        configureStartActionBuilder(builder, container);

        delegate = builder;
    }

    @XmlElement
    public void setKafka(Kafka container) {
        StartKafkaAction.Builder builder = new StartKafkaAction.Builder<>();
        if (container.getVersion() != null) {
            builder.version(container.getVersion());
        }

        if (container.getPort() > 0) {
            builder.port(container.getPort());
        }

        if (container.getImplementation() != null) {
            builder.implementation(container.getImplementation());
        }

        if (container.getTopics() != null) {
            container.getTopics().getTopics().forEach(builder::topics);
        }

        if (container.getTopicList() != null) {
            builder.topics(container.getTopicList().split(","));
        }

        configureStartActionBuilder(builder, container);

        delegate = builder;
    }

    @XmlElement(name = "redpanda")
    public void setRedpanda(Redpanda container) {
        StartRedpandaAction.Builder builder = new StartRedpandaAction.Builder();
        if (container.getVersion() != null) {
            builder.version(container.getVersion());
        }

        builder.enableSasl(container.isEnableSasl());
        builder.enableAuthorization(container.isEnableAuthorization());
        builder.securedSchemaRegistry(container.isSecuredSchemaRegistry());

        if (container.getSuperuser() != null) {
            builder.superuser(container.getSuperuser());
        }

        configureStartActionBuilder(builder, container);

        delegate = builder;
    }

    @XmlElement(name = "postgresql")
    public void setPostgresql(PostgreSQL container) {
        StartPostgreSQLAction.Builder builder = new StartPostgreSQLAction.Builder();
        if (container.getVersion() != null) {
            builder.version(container.getVersion());
        }

        configureStartActionBuilder(builder, container);

        if (container.getDataSourceName() != null) {
            builder.dataSourceName(container.getDataSourceName());
        }

        if (container.getDatabase() != null) {
            builder.databaseName(container.getDatabase());
        }

        if (container.getUsername() != null) {
            builder.username(container.getUsername());
        }

        if (container.getPassword() != null) {
            builder.password(container.getPassword());
        }

        if (container.getInitScript() != null) {
            if (container.getInitScript().getFile() != null) {
                builder.initScript(Resources.create(container.getInitScript().getFile()));
            }

            if (container.getInitScript().getValue() != null) {
                builder.initScript(container.getInitScript().getValue());
            }
        }

        delegate = builder;
    }

    @Override
    public Start description(String description) {
        delegate.description(description);
        return this;
    }

    @Override
    public Start actor(TestActor actor) {
        delegate.actor(actor);
        return this;
    }

    @Override
    public void setReferenceResolver(ReferenceResolver referenceResolver) {
        this.delegate.setReferenceResolver(referenceResolver);
    }

    @Override
    public StartTestcontainersAction<?> doBuild() {
        ObjectHelper.assertNotNull(delegate);
        return delegate.build();
    }

    private void configureStartActionBuilder(StartTestcontainersAction.AbstractBuilder<?, ?, ?> builder, Container container) {
        builder.containerName(container.getName());
        builder.serviceName(container.getServiceName());
        builder.image(container.getImage());

        builder.autoRemove(container.isAutoRemove());

        if (container.getStartUpTimeout() > 0) {
            builder.withStartupTimeout(container.getStartUpTimeout());
        }

        if (container.getCommand() != null) {
            builder.withCommand(container.getCommand().split(" "));
        }

        if (container.getEnvironmentVariables() != null) {
            container.getEnvironmentVariables().getVariables().forEach(variable -> builder.withEnv(variable.getName(), variable.getValue()));
        }

        if (container.getLabels() != null) {
            container.getLabels().getLabels().forEach(label -> builder.withLabel(label.getName(), label.getValue()));
        }

        if (container.getWaitFor() != null) {
            if (container.getWaitFor().isDisabled()) {
                builder.waitStrategyDisabled();
            } else if (container.getWaitFor().getHttp() != null) {
                Container.WaitFor.Http http = container.getWaitFor().getHttp();
                builder.waitFor(WaitStrategyHelper.waitForHttp(
                        http.getPath(),
                        http.getPort(),
                        http.getStatusCode(),
                        http.isTls(),
                        http.isAllowInsecure(),
                        http.getBasicAuth() != null ? http.getBasicAuth().getUsername() : null,
                        http.getBasicAuth() != null ? http.getBasicAuth().getPassword() : null,
                        http.getResponseContains()
                ));
            } else if (StringUtils.hasText(container.getWaitFor().getLogMessage())) {
                builder.waitFor(container.getWaitFor().getLogMessage(), container.getWaitFor().getTimes());
            } else if (container.getWaitFor().isHealthCheck()) {
                builder.waitFor(WaitStrategyHelper.waitForHealthcheck());
            } else if (container.getWaitFor().isListeningPort()) {
                builder.waitFor(WaitStrategyHelper.waitForListeningPort());
            } else if (StringUtils.hasText(container.getWaitFor().getUrl())) {
                try {
                    builder.waitFor(URI.create(container.getWaitFor().getUrl()).toURL());
                } catch (IllegalArgumentException | MalformedURLException e) {
                    throw new CitrusRuntimeException("Invalid Http(s) URL to wait for: %s".formatted(container.getWaitFor().getUrl()), e);
                }
            }
        }

        if (container.getExposedPorts() != null) {
            container.getExposedPorts().getPorts().forEach(builder::addExposedPort);
        }

        if (container.getPortBindings() != null) {
            container.getPortBindings().getBindings().forEach(builder::addPortBinding);
        }

        if (container.getVolumeMounts() != null) {
            container.getVolumeMounts().getMounts().forEach(mount ->
                    builder.withVolumeMount(mount.getFile(), mount.getMountPath()));
        }
    }

    @XmlAccessorType(XmlAccessType.FIELD)
    @XmlType(name = "", propOrder = {
            "labels",
            "environmentVariables",
            "exposedPorts",
            "portBindings",
            "waitFor",
            "volumeMounts"
    })
    public static class Container {

        @XmlAttribute
        private String name;

        @XmlAttribute(name = "service-name")
        private String serviceName;

        @XmlAttribute
        private String image;

        @XmlAttribute(name = "startup-timeout")
        private int startUpTimeout;

        @XmlAttribute
        protected String command;

        @XmlAttribute(name = "auto-remove")
        protected boolean autoRemove = TestContainersSettings.isAutoRemoveResources();

        @XmlElement(name = "env")
        protected EnvironmentVariables environmentVariables;

        @XmlElement
        protected Labels labels;

        @XmlElement(name = "wait-for")
        protected WaitFor waitFor;

        @XmlElement(name = "exposed-ports")
        protected ExposedPorts exposedPorts;

        @XmlElement(name = "port-bindings")
        protected PortBindings portBindings;

        @XmlElement(name = "volume-mounts")
        protected VolumeMounts volumeMounts;

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public String getServiceName() {
            return serviceName;
        }

        public void setServiceName(String serviceName) {
            this.serviceName = serviceName;
        }

        public String getImage() {
            return image;
        }

        public void setImage(String image) {
            this.image = image;
        }

        public String getCommand() {
            return command;
        }

        public void setCommand(String command) {
            this.command = command;
        }

        public boolean isAutoRemove() {
            return autoRemove;
        }

        public void setAutoRemove(boolean autoRemove) {
            this.autoRemove = autoRemove;
        }

        public int getStartUpTimeout() {
            return startUpTimeout;
        }

        public void setStartUpTimeout(int startUpTimeout) {
            this.startUpTimeout = startUpTimeout;
        }

        public EnvironmentVariables getEnvironmentVariables() {
            return environmentVariables;
        }

        public void setEnvironmentVariables(EnvironmentVariables environmentVariables) {
            this.environmentVariables = environmentVariables;
        }

        public Labels getLabels() {
            return labels;
        }

        public void setLabels(Labels labels) {
            this.labels = labels;
        }

        public void setWaitFor(WaitFor waitFor) {
            this.waitFor = waitFor;
        }

        public WaitFor getWaitFor() {
            return waitFor;
        }

        public ExposedPorts getExposedPorts() {
            return exposedPorts;
        }

        public void setExposedPorts(ExposedPorts exposedPorts) {
            this.exposedPorts = exposedPorts;
        }

        public PortBindings getPortBindings() {
            return portBindings;
        }

        public void setPortBindings(PortBindings portBindings) {
            this.portBindings = portBindings;
        }

        public VolumeMounts getVolumeMounts() {
            return volumeMounts;
        }

        public void setVolumeMounts(VolumeMounts volumeMounts) {
            this.volumeMounts = volumeMounts;
        }

        @XmlAccessorType(XmlAccessType.FIELD)
        @XmlType(name = "", propOrder = {
                "mounts"
        })
        public static class VolumeMounts {

            @XmlElement(name = "mount")
            private List<Mount> mounts;

            public List<Mount> getMounts() {
                if (mounts == null) {
                    mounts = new ArrayList<>();
                }
                return mounts;
            }

            public void setMounts(List<Mount> mounts) {
                this.mounts = mounts;
            }

            @XmlAccessorType(XmlAccessType.FIELD)
            @XmlType(name = "")
            public static class Mount {

                @XmlAttribute(name = "file", required = true)
                protected String file;
                @XmlAttribute(name = "mount-path", required = true)
                protected String mountPath;

                public String getFile() {
                    return file;
                }

                public void setFile(String file) {
                    this.file = file;
                }

                public String getMountPath() {
                    return mountPath;
                }

                public void setMountPath(String mountPath) {
                    this.mountPath = mountPath;
                }
            }
        }

        @XmlAccessorType(XmlAccessType.FIELD)
        @XmlType(name = "", propOrder = {
                "http"
        })
        public static class WaitFor {

            @XmlAttribute(name = "log-message")
            private String logMessage;

            @XmlAttribute
            private int times = 1;

            @XmlAttribute
            private String url;

            @XmlElement
            private Http http;

            @XmlAttribute(name = "health-check")
            private boolean healthCheck;

            @XmlAttribute(name = "listening-port")
            private boolean listeningPort;

            @XmlAttribute
            private boolean disabled;

            public String getLogMessage() {
                return logMessage;
            }

            public void setLogMessage(String logMessage) {
                this.logMessage = logMessage;
            }

            public int getTimes() {
                return times;
            }

            public void setTimes(int times) {
                this.times = times;
            }

            public String getUrl() {
                return url;
            }

            public void setUrl(String url) {
                this.url = url;
            }

            public Http getHttp() {
                return http;
            }

            public void setHttp(Http http) {
                this.http = http;
            }

            public boolean isHealthCheck() {
                return healthCheck;
            }

            public void setHealthCheck(boolean healthCheck) {
                this.healthCheck = healthCheck;
            }

            public boolean isListeningPort() {
                return listeningPort;
            }

            public void setListeningPort(boolean listeningPort) {
                this.listeningPort = listeningPort;
            }

            public boolean isDisabled() {
                return disabled;
            }

            public void setDisabled(boolean disabled) {
                this.disabled = disabled;
            }

            @XmlAccessorType(XmlAccessType.FIELD)
            @XmlType(name = "", propOrder = {
                    "basicAuth"
            })
            public static class Http {

                @XmlAttribute
                private String path = "/";

                @XmlAttribute
                private int port;

                @XmlAttribute(name = "status-code")
                private int statusCode;

                @XmlAttribute
                private boolean tls;

                @XmlAttribute(name = "allow-insecure")
                private boolean allowInsecure;

                @XmlElement(name = "basic-auth")
                private BasicAuth basicAuth;

                @XmlAttribute(name = "response-contains")
                private String responseContains;

                public String getPath() {
                    return path;
                }

                public void setPath(String path) {
                    this.path = path;
                }

                public int getPort() {
                    return port;
                }

                public void setPort(int port) {
                    this.port = port;
                }

                public int getStatusCode() {
                    return statusCode;
                }

                public void setStatusCode(int statusCode) {
                    this.statusCode = statusCode;
                }

                public boolean isTls() {
                    return tls;
                }

                public void setTls(boolean tls) {
                    this.tls = tls;
                }

                public boolean isAllowInsecure() {
                    return allowInsecure;
                }

                public void setAllowInsecure(boolean allowInsecure) {
                    this.allowInsecure = allowInsecure;
                }

                public BasicAuth getBasicAuth() {
                    return basicAuth;
                }

                public void setBasicAuth(BasicAuth basicAuth) {
                    this.basicAuth = basicAuth;
                }

                public String getResponseContains() {
                    return responseContains;
                }

                public void setResponseContains(String responseContains) {
                    this.responseContains = responseContains;
                }

                @XmlAccessorType(XmlAccessType.FIELD)
                @XmlType(name = "")
                public static class BasicAuth {

                    @XmlAttribute
                    private String username;

                    @XmlAttribute
                    private String password;

                    public String getUsername() {
                        return username;
                    }

                    public void setUsername(String username) {
                        this.username = username;
                    }

                    public String getPassword() {
                        return password;
                    }

                    public void setPassword(String password) {
                        this.password = password;
                    }
                }
            }
        }

        @XmlAccessorType(XmlAccessType.FIELD)
        @XmlType(name = "", propOrder = {
                "ports"
        })
        public static class ExposedPorts {

            @XmlElement(name = "port")
            private List<Integer> ports;

            public List<Integer> getPorts() {
                if (ports == null) {
                    ports = new ArrayList<>();
                }
                return ports;
            }

            public void setPorts(List<Integer> ports) {
                this.ports = ports;
            }
        }

        @XmlAccessorType(XmlAccessType.FIELD)
        @XmlType(name = "", propOrder = {
                "bindings"
        })
        public static class PortBindings {

            @XmlElement(name = "binding")
            private List<String> bindings;

            public List<String> getBindings() {
                if (bindings == null) {
                    bindings = new ArrayList<>();
                }
                return bindings;
            }

            public void setBindings(List<String> bindings) {
                this.bindings = bindings;
            }
        }
    }

    @XmlAccessorType(XmlAccessType.FIELD)
    @XmlType(name = "", propOrder = {
            "services",
            "options"
    })
    public static class LocalStack extends Container {

        @XmlAttribute
        protected String version;

        @XmlAttribute(name = "auth-token")
        protected String authToken;
        @XmlAttribute(name = "secret-key")
        protected String secretKey;
        @XmlAttribute(name = "access-key")
        protected String accessKey;
        @XmlAttribute
        protected String region;

        @XmlAttribute(name = "auto-create-clients")
        protected boolean autoCreateClients = LocalStackSettings.isAutoCreateClients();

        @XmlAttribute(name = "services")
        protected String serviceList;

        @XmlElement
        protected Services services;

        @XmlElement
        protected Options options;

        public String getVersion() {
            return version;
        }

        public void setVersion(String version) {
            this.version = version;
        }

        public String getAuthToken() {
            return authToken;
        }

        public void setAuthToken(String authToken) {
            this.authToken = authToken;
        }

        public String getSecretKey() {
            return secretKey;
        }

        public void setSecretKey(String secretKey) {
            this.secretKey = secretKey;
        }

        public String getAccessKey() {
            return accessKey;
        }

        public void setAccessKey(String accessKey) {
            this.accessKey = accessKey;
        }

        public String getRegion() {
            return region;
        }

        public void setRegion(String region) {
            this.region = region;
        }

        public String getServiceList() {
            return serviceList;
        }

        public void setServiceList(String serviceList) {
            this.serviceList = serviceList;
        }

        public Services getServices() {
            return services;
        }

        public void setServices(Services services) {
            this.services = services;
        }

        public Options getOptions() {
            return options;
        }

        public void setOptions(Options options) {}

        public boolean isAutoCreateClients() {
            return autoCreateClients;
        }

        public void setAutoCreateClients(boolean autoCreateClients) {
            this.autoCreateClients = autoCreateClients;
        }

        @XmlAccessorType(XmlAccessType.FIELD)
        @XmlType(name = "", propOrder = {
                "services"
        })
        public static class Services {

            @XmlElement(name = "service")
            private List<String> services;

            public List<String> getServices() {
                if (services == null) {
                    services = new ArrayList<>();
                }
                return services;
            }

            public void setServices(List<String> services) {
                this.services = services;
            }
        }

        @XmlAccessorType(XmlAccessType.FIELD)
        @XmlType(name = "", propOrder = {
                "options"
        })
        public static class Options {

            @XmlElement(name = "option")
            private List<Option> options;

            public List<Option> getOptions() {
                if (options == null) {
                    options = new ArrayList<>();
                }
                return options;
            }

            public void setOptions(List<Option> services) {
                this.options = options;
            }

            @XmlAccessorType(XmlAccessType.FIELD)
            @XmlType(name = "", propOrder = {
            })
            public static class Option {

                @XmlAttribute
                private String name;

                @XmlAttribute
                private String value;

                public String getName() {
                    return name;
                }

                public void setName(String name) {
                    this.name = name;
                }

                public String getValue() {
                    return value;
                }

                public void setValue(String value) {}
            }
        }
    }

    @XmlAccessorType(XmlAccessType.FIELD)
    @XmlType(name = "", propOrder = {
            "services",
            "options"
    })
    public static class Floci extends Container {

        @XmlAttribute
        protected String version;

        @XmlAttribute(name = "account-id")
        protected String accountId;
        @XmlAttribute(name = "availability-zone")
        protected String availabilityZone;
        @XmlAttribute
        protected String region;

        @XmlAttribute(name = "auto-create-clients")
        protected boolean autoCreateClients = FlociSettings.isAutoCreateClients();

        @XmlAttribute(name = "services")
        protected String serviceList;

        @XmlElement
        protected Services services;

        @XmlElement
        protected Options options;

        public String getVersion() {
            return version;
        }

        public void setVersion(String version) {
            this.version = version;
        }

        public String getAccountId() {
            return accountId;
        }

        public void setAccountId(String accountId) {
            this.accountId = accountId;
        }

        public String getAvailabilityZone() {
            return availabilityZone;
        }

        public void setAvailabilityZone(String availabilityZone) {
            this.availabilityZone = availabilityZone;
        }

        public String getRegion() {
            return region;
        }

        public void setRegion(String region) {
            this.region = region;
        }

        public String getServiceList() {
            return serviceList;
        }

        public void setServiceList(String serviceList) {
            this.serviceList = serviceList;
        }

        public Services getServices() {
            return services;
        }

        public void setServices(Services services) {
            this.services = services;
        }

        public Options getOptions() {
            return options;
        }

        public void setOptions(Options options) {}

        public boolean isAutoCreateClients() {
            return autoCreateClients;
        }

        public void setAutoCreateClients(boolean autoCreateClients) {
            this.autoCreateClients = autoCreateClients;
        }

        @XmlAccessorType(XmlAccessType.FIELD)
        @XmlType(name = "", propOrder = {
                "services"
        })
        public static class Services {

            @XmlElement(name = "service")
            private List<String> services;

            public List<String> getServices() {
                if (services == null) {
                    services = new ArrayList<>();
                }
                return services;
            }

            public void setServices(List<String> services) {
                this.services = services;
            }
        }

        @XmlAccessorType(XmlAccessType.FIELD)
        @XmlType(name = "", propOrder = {
                "options"
        })
        public static class Options {

            @XmlElement(name = "option")
            private List<Option> options;

            public List<Option> getOptions() {
                if (options == null) {
                    options = new ArrayList<>();
                }
                return options;
            }

            public void setOptions(List<Option> services) {
                this.options = options;
            }

            @XmlAccessorType(XmlAccessType.FIELD)
            @XmlType(name = "", propOrder = {
            })
            public static class Option {

                @XmlAttribute
                private String name;

                @XmlAttribute
                private String value;

                public String getName() {
                    return name;
                }

                public void setName(String name) {
                    this.name = name;
                }

                public String getValue() {
                    return value;
                }

                public void setValue(String value) {}
            }
        }
    }

    @XmlAccessorType(XmlAccessType.FIELD)
    @XmlType(name = "", propOrder = {
    })
    public static class MongoDB extends Container {

        @XmlAttribute
        protected String version;

        public String getVersion() {
            return version;
        }

        public void setVersion(String version) {
            this.version = version;
        }
    }

    @XmlAccessorType(XmlAccessType.FIELD)
    @XmlType(name = "", propOrder = {
            "topics"
    })
    public static class Kafka extends Container {

        @XmlAttribute
        protected String version;

        @XmlAttribute
        protected String implementation;

        @XmlAttribute
        protected int port;

        @XmlAttribute(name = "topics")
        protected String topicList;

        @XmlElement
        protected Topics topics;

        public String getVersion() {
            return version;
        }

        public void setVersion(String version) {
            this.version = version;
        }

        public String getImplementation() {
            return implementation;
        }

        public void setImplementation(String implementation) {
            this.implementation = implementation;
        }

        public int getPort() {
            return port;
        }

        public void setPort(int port) {
            this.port = port;
        }

        public String getTopicList() {
            return topicList;
        }

        public void setTopicList(String topicList) {
            this.topicList = topicList;
        }

        public Topics getTopics() {
            return topics;
        }

        public void setTopics(Topics topics) {
            this.topics = topics;
        }
    }

    @XmlAccessorType(XmlAccessType.FIELD)
    @XmlType(name = "", propOrder = {
            "topics"
    })
    public static class Topics {

        @XmlElement(name = "topic")
        private List<String> topics;

        public List<String> getTopics() {
            if (topics == null) {
                topics = new ArrayList<>();
            }
            return topics;
        }

        public void setTopics(List<String> topics) {
            this.topics = topics;
        }
    }

    @XmlAccessorType(XmlAccessType.FIELD)
    @XmlType(name = "", propOrder = {
    })
    public static class Redpanda extends Container {

        @XmlAttribute
        protected String version;
        @XmlAttribute(name = "enable-sasl")
        protected boolean enableSasl;
        @XmlAttribute(name = "enable-authorization")
        protected boolean enableAuthorization;
        @XmlAttribute(name = "secured-schema-registry")
        protected boolean securedSchemaRegistry;
        @XmlAttribute
        protected String superuser;

        public String getVersion() {
            return version;
        }

        public void setVersion(String version) {
            this.version = version;
        }

        public boolean isEnableSasl() {
            return enableSasl;
        }

        public void setEnableSasl(boolean enabled) {
            this.enableSasl = enabled;
        }

        public boolean isEnableAuthorization() {
            return enableAuthorization;
        }

        public void setEnableAuthorization(boolean enabled) {
            this.enableAuthorization = enabled;
        }

        public boolean isSecuredSchemaRegistry() {
            return securedSchemaRegistry;
        }

        public void setSecuredSchemaRegistry(boolean enabled) {
            this.securedSchemaRegistry = enabled;
        }

        public String getSuperuser() {
            return superuser;
        }

        public void setSuperuser(String username) {
            this.superuser = username;
        }
    }

    @XmlAccessorType(XmlAccessType.FIELD)
    @XmlType(name = "", propOrder = {
            "initScript"
    })
    public static class PostgreSQL extends Container {

        @XmlAttribute
        protected String version;

        @XmlAttribute(name = "datasource-name")
        protected String dataSourceName;

        @XmlAttribute
        protected String database;

        @XmlAttribute
        protected String username;

        @XmlAttribute
        protected String password;

        @XmlElement(name = "init-script")
        protected InitScript initScript;

        public String getVersion() {
            return version;
        }

        public void setVersion(String version) {
            this.version = version;
        }

        public String getDataSourceName() {
            return dataSourceName;
        }

        public void setDataSourceName(String dataSourceName) {
            this.dataSourceName = dataSourceName;
        }

        public String getDatabase() {
            return database;
        }

        public void setDatabase(String database) {
            this.database = database;
        }

        public String getUsername() {
            return username;
        }

        public void setUsername(String username) {
            this.username = username;
        }

        public String getPassword() {
            return password;
        }

        public void setPassword(String password) {
            this.password = password;
        }

        public InitScript getInitScript() {
            return initScript;
        }

        public void setInitScript(InitScript initScript) {
            this.initScript = initScript;
        }

        @XmlAccessorType(XmlAccessType.FIELD)
        @XmlType(name = "")
        public static class InitScript {

            @XmlAttribute
            protected String file;
            @XmlValue
            protected String value;

            public String getFile() {
                return file;
            }

            public void setFile(String file) {
                this.file = file;
            }

            public String getValue() {
                return value;
            }

            public void setValue(String value) {
                this.value = value;
            }

        }
    }

    @XmlAccessorType(XmlAccessType.FIELD)
    @XmlType(name = "", propOrder = {
            "variables"
    })
    public static class EnvironmentVariables {

        @XmlElement(name = "variable")
        private List<Variable> variables;

        public void setVariables(List<Variable> variables) {
            this.variables = variables;
        }

        public List<Variable> getVariables() {
            if (variables == null) {
                variables = new ArrayList<>();
            }
            return variables;
        }

        @XmlAccessorType(XmlAccessType.FIELD)
        @XmlType(name = "")
        public static class Variable {

            @XmlAttribute(required = true)
            protected String name;
            @XmlAttribute(required = true)
            protected String value;

            public String getName() {
                return name;
            }

            public void setName(String value) {
                this.name = value;
            }

            public String getValue() {
                return value;
            }

            public void setValue(String value) {
                this.value = value;
            }

        }
    }

    @XmlAccessorType(XmlAccessType.FIELD)
    @XmlType(name = "", propOrder = {
            "labels"
    })
    public static class Labels {

        @XmlElement(name = "label")
        private List<Label> labels;

        public void setLabels(List<Label> labels) {
            this.labels = labels;
        }

        public List<Label> getLabels() {
            if (labels == null) {
                labels = new ArrayList<>();
            }
            return labels;
        }

        @XmlAccessorType(XmlAccessType.FIELD)
        @XmlType(name = "")
        public static class Label {

            @XmlAttribute(required = true)
            protected String name;
            @XmlAttribute(required = true)
            protected String value;

            public String getName() {
                return name;
            }

            public void setName(String value) {
                this.name = value;
            }

            public String getValue() {
                return value;
            }

            public void setValue(String value) {
                this.value = value;
            }

        }
    }
}
