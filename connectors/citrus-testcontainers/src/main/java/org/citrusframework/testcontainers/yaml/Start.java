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
import java.util.Map;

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
import org.citrusframework.api.yaml.SchemaProperty;
import org.citrusframework.api.yaml.SchemaType;
import org.citrusframework.testcontainers.TestcontainersTestVariables;
import org.citrusframework.testcontainers.aws2.FlociTestVariables;
import org.citrusframework.testcontainers.aws2.LocalStackTestVariables;
import org.citrusframework.testcontainers.kafka.KafkaTestVariables;
import org.citrusframework.testcontainers.mongodb.MongoDBTestVariables;
import org.citrusframework.testcontainers.postgresql.PostgreSQLTestVariables;
import org.citrusframework.testcontainers.redpanda.RedpandaTestVariables;


import static org.citrusframework.api.yaml.SchemaProperty.Kind.ACTION;

public class Start extends AbstractTestcontainersAction.Builder<StartTestcontainersAction<?>, Start> implements ReferenceResolverAware {

    private StartTestcontainersAction.AbstractBuilder<?, ?, ?> delegate;

    @SchemaProperty(kind = ACTION, group = "testcontainers:start", description = "Starts a generic Testcontainers container. " +
            "Sets test variables CITRUS_TESTCONTAINERS_{name}_{property} where name represents the container and property is one of HOST, PORT, CONTAINER_IP, CONTAINER_ID, CONTAINER_NAME.")
    public void setContainer(Container container) {
        StartTestcontainersAction.Builder<?> builder = new StartTestcontainersAction.Builder<>();
        configureStartActionBuilder(builder, container);
        delegate = builder;
    }

    @SchemaProperty(kind = ACTION, group = "testcontainers:start", description = "Starts a LocalStack Testcontainers container. " +
            "Sets test variables CITRUS_TESTCONTAINERS_LOCALSTACK_{property} where property is one of " +
            "HOST, PORT, CONTAINER_IP, CONTAINER_ID, CONTAINER_NAME, REGION, ACCESS_KEY, SECRET_KEY, " +
            "SERVICE_PORT, SERVICE_LOCAL_URL, SERVICE_NAME, SERVICE_URL, KUBE_DOCK_SERVICE_URL, KUBE_DOCK_HOST.")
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
            builder.withOptions(container.getOptions());
        }

        configureStartActionBuilder(builder, container);

        if (container.getServices() != null) {
            container.getServices().forEach(service -> builder.withService(AwsService.valueOf(service)));
        }

        delegate = builder;
    }

    @SchemaProperty(kind = ACTION, group = "testcontainers:start", description = "Starts a Floci Testcontainers container. " +
            "Sets test variables CITRUS_TESTCONTAINERS_FLOCI_{property} where property is one of " +
            "HOST, PORT, CONTAINER_IP, CONTAINER_ID, CONTAINER_NAME, REGION, ACCESS_KEY, SECRET_KEY, " +
            "SERVICE_PORT, SERVICE_LOCAL_URL, SERVICE_NAME, SERVICE_URL, KUBE_DOCK_SERVICE_URL, KUBE_DOCK_HOST.")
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
            builder.withOptions(container.getOptions());
        }

        configureStartActionBuilder(builder, container);

        if (container.getServices() != null) {
            container.getServices().forEach(service -> builder.withService(AwsService.valueOf(service)));
        }

        delegate = builder;
    }

    @SchemaProperty(kind = ACTION, group = "testcontainers:start", description = "Starts a MongoDB Testcontainers container. " +
            "Sets test variables CITRUS_TESTCONTAINERS_MONGODB_{property} where property is one of " +
            "HOST, PORT, CONTAINER_IP, CONTAINER_ID, CONTAINER_NAME, LOCAL_URL, SERVICE_PORT, SERVICE_LOCAL_URL, " +
            "SERVICE_NAME, SERVICE_URL, URL, CONNECTION_STRING, KUBE_DOCK_SERVICE_URL, KUBE_DOCK_HOST.")
    public void setMongodb(MongoDB container) {
        StartMongoDBAction.Builder builder = new StartMongoDBAction.Builder();
        if (container.getVersion() != null) {
            builder.version(container.getVersion());
        }

        configureStartActionBuilder(builder, container);

        delegate = builder;
    }

    @SchemaProperty(kind = ACTION, group = "testcontainers:start", description = "Starts a Kafka Testcontainers container. " +
            "Sets test variables CITRUS_TESTCONTAINERS_KAFKA_{property} where property is one of " +
            "HOST, PORT, CONTAINER_IP, CONTAINER_ID, CONTAINER_NAME, SERVICE_PORT, LOCAL_BOOTSTRAP_SERVERS, " +
            "SERVICE_LOCAL_BOOTSTRAP_SERVERS, SERVICE_NAME, SERVICE_BOOTSTRAP_SERVERS, BOOTSTRAP_SERVERS, " +
            "KUBE_DOCK_SERVICE_BOOTSTRAP_SERVERS, KUBE_DOCK_HOST.")
    public void setKafka(Kafka container) {
        StartKafkaAction.Builder builder = new StartKafkaAction.Builder();
        if (container.getVersion() != null) {
            builder.version(container.getVersion());
        }

        if (container.getPort() > 0) {
            builder.port(container.getPort());
        }

        if (container.getImplementation() != null) {
            builder.implementation(container.getImplementation());
        }

        if (container.getTopics() != null && !container.getTopics().isEmpty()) {
            builder.topics(container.getTopics().toArray(String[]::new));
        }

        configureStartActionBuilder(builder, container);

        delegate = builder;
    }

    @SchemaProperty(kind = ACTION, group = "testcontainers:start", description = "Starts a Redpanda Testcontainers container. " +
            "Sets test variables CITRUS_TESTCONTAINERS_REDPANDA_{property} where property is one of " +
            "HOST, PORT, CONTAINER_IP, CONTAINER_ID, CONTAINER_NAME, LOCAL_BOOTSTRAP_SERVERS, SERVICE_PORT, " +
            "SERVICE_LOCAL_BOOTSTRAP_SERVERS, ADMIN_ADDRESS, SCHEMA_REGISTRY_ADDRESS, SERVICE_NAME, " +
            "SERVICE_BOOTSTRAP_SERVERS, BOOTSTRAP_SERVERS, KUBE_DOCK_SERVICE_BOOTSTRAP_SERVERS, KUBE_DOCK_HOST.")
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

    @SchemaProperty(kind = ACTION, group = "testcontainers:start", description = "Starts a PostgreSQL Testcontainers container. " +
            "Sets test variables CITRUS_TESTCONTAINERS_POSTGRESQL_{property} where property is one of " +
            "HOST, PORT, CONTAINER_IP, CONTAINER_ID, CONTAINER_NAME, SERVICE_PORT, LOCAL_URL, SERVICE_LOCAL_URL, " +
            "SERVICE_NAME, SERVICE_URL, URL, DRIVER, DB_NAME, USERNAME, PASSWORD, KUBE_DOCK_SERVICE_URL, KUBE_DOCK_HOST.")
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

        container.getEnv().forEach(variable -> builder.withEnv(variable.getName(), variable.getValue()));

        container.getLabels().forEach(label -> builder.withLabel(label.getName(), label.getValue()));

        if (container.getWaitFor() != null) {
            if (container.getWaitFor().isDisabled()) {
                builder.waitStrategyDisabled();
            } else if (container.getWaitFor().getHttp() != null) {
                HttpWait http = container.getWaitFor().getHttp();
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

        container.getExposedPorts().forEach(builder::addExposedPort);

        container.getPortBindings().forEach(builder::addPortBinding);

        container.getVolumeMounts().forEach(mount ->
                builder.withVolumeMount(mount.getFile(), mount.getMountPath()));
    }

    @SchemaType(testVariables = TestcontainersTestVariables.class)
    public static class Container {

        private String name;

        private String serviceName;

        private String image;

        private int startUpTimeout;

        protected String command;

        protected boolean autoRemove = TestContainersSettings.isAutoRemoveResources();

        protected List<Variable> env;

        protected List<Label> labels;

        protected WaitFor waitFor;

        protected List<Integer> exposedPorts;

        protected List<String> portBindings;

        protected List<VolumeMount> volumeMounts;

        public String getName() {
            return name;
        }

        @SchemaProperty(description = "Container name.")
        public void setName(String name) {
            this.name = name;
        }

        public String getServiceName() {
            return serviceName;
        }

        @SchemaProperty(description = "Service name exposed to the test context.")
        public void setServiceName(String serviceName) {
            this.serviceName = serviceName;
        }

        public String getImage() {
            return image;
        }

        @SchemaProperty(description = "Container image to start.")
        public void setImage(String image) {
            this.image = image;
        }

        public String getCommand() {
            return command;
        }

        @SchemaProperty(description = "Command passed to the container.")
        public void setCommand(String command) {
            this.command = command;
        }

        public boolean isAutoRemove() {
            return autoRemove;
        }

        @SchemaProperty(description = "Automatically remove the container after it stops.")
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

        @SchemaProperty(description = "Environment variables for the container.")
        public void setEnv(List<Variable> variables) {
            this.env = variables;
        }

        public List<Variable> getEnv() {
            if (env == null) {
                env = new ArrayList<>();
            }
            return env;
        }

        public List<Label> getLabels() {
            if (labels == null) {
                labels = new ArrayList<>();
            }
            return labels;
        }

        @SchemaProperty(description = "Container labels.")
        public void setLabels(List<Label> labels) {
            this.labels = labels;
        }

        @SchemaProperty(description = "Wait strategy used before continuing.")
        public void setWaitFor(WaitFor waitFor) {
            this.waitFor = waitFor;
        }

        public WaitFor getWaitFor() {
            return waitFor;
        }

        public List<Integer> getExposedPorts() {
            if (exposedPorts == null) {
                exposedPorts = new ArrayList<>();
            }
            return exposedPorts;
        }

        @SchemaProperty(description = "Container ports to expose.")
        public void setExposedPorts(List<Integer> exposedPorts) {
            this.exposedPorts = exposedPorts;
        }

        public List<String> getPortBindings() {
            if (portBindings == null) {
                portBindings = new ArrayList<>();
            }
            return portBindings;
        }

        @SchemaProperty(description = "Host-to-container port bindings.")
        public void setPortBindings(List<String> portBindings) {
            this.portBindings = portBindings;
        }

        public List<VolumeMount> getVolumeMounts() {
            if (volumeMounts == null) {
                volumeMounts = new ArrayList<>();
            }
            return volumeMounts;
        }

        @SchemaProperty(description = "Volume mounts for the container.")
        public void setVolumeMounts(List<VolumeMount> volumeMounts) {
            this.volumeMounts = volumeMounts;
        }
    }

    @SchemaType(testVariables = LocalStackTestVariables.class)
    public static class LocalStack extends Container {

        protected boolean autoCreateClients = LocalStackSettings.isAutoCreateClients();

        protected String version;

        protected String authToken;
        protected String secretKey;
        protected String accessKey;
        protected String region;

        protected List<String> services;

        protected Map<String, String> options;

        public boolean isAutoCreateClients() {
            return autoCreateClients;
        }

        @SchemaProperty(description = "Automatically create AWS clients for enabled services.")
        public void setAutoCreateClients(boolean autoCreateClients) {
            this.autoCreateClients = autoCreateClients;
        }

        public Map<String, String> getOptions() {
            return options;
        }

        @SchemaProperty(description = "Additional LocalStack container options.")
        public void setOptions(Map<String, String> options) {
            this.options = options;
        }

        public String getVersion() {
            return version;
        }

        @SchemaProperty(description = "LocalStack container image version.")
        public void setVersion(String version) {
            this.version = version;
        }

        public String getAuthToken() {
            return authToken;
        }

        @SchemaProperty(
            metadata = { @SchemaProperty.MetaData(key = "$comment", value = "group:security") },
            description = "Newer versions of Localstack container require an auth token.")
        public void setAuthToken(String authToken) {
            this.authToken = authToken;
        }

        public String getSecretKey() {
            return secretKey;
        }

        @SchemaProperty(
            metadata = { @SchemaProperty.MetaData(key = "$comment", value = "group:security") },
            description = "AWS secret key"
        )
        public void setSecretKey(String secretKey) {
            this.secretKey = secretKey;
        }

        public String getAccessKey() {
            return accessKey;
        }

        @SchemaProperty(
                metadata = { @SchemaProperty.MetaData(key = "$comment", value = "group:security") },
                description = "AWS access key"
        )
        public void setAccessKey(String accessKey) {
            this.accessKey = accessKey;
        }

        public String getRegion() {
            return region;
        }

        @SchemaProperty(
                metadata = { @SchemaProperty.MetaData(key = "$comment", value = "group:security") },
                description = "AWS region"
        )
        public void setRegion(String region) {
            this.region = region;
        }

        public List<String> getServices() {
            if (services == null) {
                services = new ArrayList<>();
            }
            return services;
        }

        @SchemaProperty(description = "LocalStack AWS services to enable.")
        public void setServices(List<String> services) {
            this.services = services;
        }

    }

    @SchemaType(testVariables = FlociTestVariables.class)
    public static class Floci extends Container {

        protected boolean autoCreateClients = FlociSettings.isAutoCreateClients();

        protected String version;

        protected String accountId;
        protected String availabilityZone;
        protected String region;

        protected List<String> services;

        protected Map<String, String> options;

        public boolean isAutoCreateClients() {
            return autoCreateClients;
        }

        @SchemaProperty(description = "Automatically create AWS clients for enabled services.")
        public void setAutoCreateClients(boolean autoCreateClients) {
            this.autoCreateClients = autoCreateClients;
        }

        public Map<String, String> getOptions() {
            return options;
        }

        @SchemaProperty(description = "Additional Floci container options.")
        public void setOptions(Map<String, String> options) {
            this.options = options;
        }

        public String getVersion() {
            return version;
        }

        @SchemaProperty(description = "Floci container image version.")
        public void setVersion(String version) {
            this.version = version;
        }

        public String getAccountId() {
            return accountId;
        }

        @SchemaProperty(
            metadata = { @SchemaProperty.MetaData(key = "$comment", value = "group:security") },
            description = "AWS account id"
        )
        public void setAccountId(String accountId) {
            this.accountId = accountId;
        }

        public String getAvailabilityZone() {
            return availabilityZone;
        }

        @SchemaProperty(
                metadata = { @SchemaProperty.MetaData(key = "$comment", value = "group:security") },
                description = "AWS availability zone"
        )
        public void setAvailabilityZone(String availabilityZone) {
            this.availabilityZone = availabilityZone;
        }

        public String getRegion() {
            return region;
        }

        @SchemaProperty(
                metadata = { @SchemaProperty.MetaData(key = "$comment", value = "group:security") },
                description = "AWS region"
        )
        public void setRegion(String region) {
            this.region = region;
        }

        public List<String> getServices() {
            if (services == null) {
                services = new ArrayList<>();
            }
            return services;
        }

        @SchemaProperty(description = "Floci AWS services to enable.")
        public void setServices(List<String> services) {
            this.services = services;
        }

    }

    @SchemaType(testVariables = MongoDBTestVariables.class)
    public static class MongoDB extends Container {

        protected String version;

        public String getVersion() {
            return version;
        }

        @SchemaProperty(description = "MongoDB container image version.")
        public void setVersion(String version) {
            this.version = version;
        }
    }

    @SchemaType(testVariables = KafkaTestVariables.class)
    public static class Kafka extends Container {

        protected String version;
        protected String implementation;
        protected int port;
        protected List<String> topics;

        public String getVersion() {
            return version;
        }

        @SchemaProperty(description = "Kafka container image version.")
        public void setVersion(String version) {
            this.version = version;
        }

        public String getImplementation() {
            return implementation;
        }

        @SchemaProperty(description = "Kafka container implementation to use.")
        public void setImplementation(String implementation) {
            this.implementation = implementation;
        }

        public int getPort() {
            return port;
        }

        @SchemaProperty(description = "Kafka listener port.")
        public void setPort(int port) {
            this.port = port;
        }

        public List<String> getTopics() {
            return topics;
        }

        @SchemaProperty(description = "Topics to create on startup.")
        public void setTopics(List<String> topics) {
            this.topics = topics;
        }
    }

    @SchemaType(testVariables = RedpandaTestVariables.class)
    public static class Redpanda extends Container {

        protected String version;
        protected boolean enableSasl;
        protected boolean enableAuthorization;
        protected boolean securedSchemaRegistry;
        protected String superuser;

        public String getVersion() {
            return version;
        }

        @SchemaProperty(description = "Redpanda container image version.")
        public void setVersion(String version) {
            this.version = version;
        }

        public boolean isEnableSasl() {
            return enableSasl;
        }

        @SchemaProperty(description = "Enables Sasl for the Redpanda container.")
        public void setEnableSasl(boolean enabled) {
            this.enableSasl = enabled;
        }

        public boolean isEnableAuthorization() {
            return enableAuthorization;
        }

        @SchemaProperty(description = "Enables authorization for the Redpanda container.")
        public void setEnableAuthorization(boolean enabled) {
            this.enableAuthorization = enabled;
        }

        public boolean isSecuredSchemaRegistry() {
            return securedSchemaRegistry;
        }

        @SchemaProperty(description = "Enables a secured schema registry for the Redpanda container. Usually through Http basic auth.")
        public void setSecuredSchemaRegistry(boolean enabled) {
            this.securedSchemaRegistry = enabled;
        }

        public String getSuperuser() {
            return superuser;
        }

        @SchemaProperty(description = "Sets a super user for the Redpanda container.")
        public void setSuperuser(String username) {
            this.superuser = username;
        }
    }

    @SchemaType(testVariables = PostgreSQLTestVariables.class)
    public static class PostgreSQL extends Container {

        protected String version;

        protected String dataSourceName;

        protected String database;

        protected String username;

        protected String password;

        protected InitScript initScript;

        public String getVersion() {
            return version;
        }

        @SchemaProperty(description = "PostgreSQL container image version.")
        public void setVersion(String version) {
            this.version = version;
        }

        public String getDataSourceName() {
            return dataSourceName;
        }

        @SchemaProperty(description = "Name of the test data source to register.")
        public void setDataSourceName(String dataSourceName) {
            this.dataSourceName = dataSourceName;
        }

        public String getDatabase() {
            return database;
        }

        @SchemaProperty(description = "Database name to create.")
        public void setDatabase(String database) {
            this.database = database;
        }

        public String getUsername() {
            return username;
        }

        @SchemaProperty(description = "Database username.")
        public void setUsername(String username) {
            this.username = username;
        }

        public String getPassword() {
            return password;
        }

        @SchemaProperty(description = "Database password.")
        public void setPassword(String password) {
            this.password = password;
        }

        public InitScript getInitScript() {
            return initScript;
        }

        @SchemaProperty(description = "Initialization script configuration.")
        public void setInitScript(InitScript initScript) {
            this.initScript = initScript;
        }

        public static class InitScript {

            protected String file;
            protected String value;

            public String getFile() {
                return file;
            }

            @SchemaProperty(description = "Path to an initialization script file.")
            public void setFile(String file) {
                this.file = file;
            }

            public String getValue() {
                return value;
            }

            @SchemaProperty(description = "Inline initialization script content.")
            public void setValue(String value) {
                this.value = value;
            }

        }
    }

    @SchemaType(description = "Testcontainers wait strategy configuration.")
    public static class WaitFor {

        private String logMessage;

        private int times = 1;

        private String url;

        private HttpWait http;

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

        public HttpWait getHttp() {
            return http;
        }

        @SchemaProperty(description = "Wait for an HTTP endpoint to become available with configurable port, status code, TLS, basic auth and response matching.")
        public void setHttp(HttpWait http) {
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

    @SchemaType(description = "HTTP-based wait strategy for Testcontainers.")
    public static class HttpWait {

        private String path = "/";

        private int port;

        private int statusCode;

        private boolean tls;

        private boolean allowInsecure;

        private BasicAuth basicAuth;

        private String responseContains;

        public String getPath() {
            return path;
        }

        @SchemaProperty(description = "HTTP path to check.")
        public void setPath(String path) {
            this.path = path;
        }

        public int getPort() {
            return port;
        }

        @SchemaProperty(description = "Container port to connect to. Defaults to the first exposed port.")
        public void setPort(int port) {
            this.port = port;
        }

        public int getStatusCode() {
            return statusCode;
        }

        @SchemaProperty(description = "Expected HTTP status code.")
        public void setStatusCode(int statusCode) {
            this.statusCode = statusCode;
        }

        public boolean isTls() {
            return tls;
        }

        @SchemaProperty(description = "Use HTTPS instead of HTTP.")
        public void setTls(boolean tls) {
            this.tls = tls;
        }

        public boolean isAllowInsecure() {
            return allowInsecure;
        }

        @SchemaProperty(description = "Allow insecure HTTPS connections (self-signed certificates).")
        public void setAllowInsecure(boolean allowInsecure) {
            this.allowInsecure = allowInsecure;
        }

        public BasicAuth getBasicAuth() {
            return basicAuth;
        }

        @SchemaProperty(description = "HTTP basic authentication credentials.")
        public void setBasicAuth(BasicAuth basicAuth) {
            this.basicAuth = basicAuth;
        }

        public String getResponseContains() {
            return responseContains;
        }

        @SchemaProperty(description = "Required substring in the HTTP response body.")
        public void setResponseContains(String responseContains) {
            this.responseContains = responseContains;
        }
    }

    public static class BasicAuth {

        private String username;

        private String password;

        public String getUsername() {
            return username;
        }

        @SchemaProperty(description = "Basic auth username.")
        public void setUsername(String username) {
            this.username = username;
        }

        public String getPassword() {
            return password;
        }

        @SchemaProperty(description = "Basic auth password.")
        public void setPassword(String password) {
            this.password = password;
        }
    }

    @SchemaType(description = "Container volume mount specification.")
    public static class VolumeMount {

        protected String file;
        protected String mountPath;

        public String getFile() {
            return file;
        }

        @SchemaProperty(description = "Host file or directory to mount.")
        public void setFile(String file) {
            this.file = file;
        }

        public String getMountPath() {
            return mountPath;
        }

        @SchemaProperty(description = "Target path inside the container.")
        public void setMountPath(String mountPath) {
            this.mountPath = mountPath;
        }
    }

    @SchemaType(name = "EnvironmentVariable", description = "Container environment variable with name and value.")
    public static class Variable {

        protected String name;
        protected String value;

        public String getName() {
            return name;
        }

        @SchemaProperty(description = "Environment variable name.")
        public void setName(String value) {
            this.name = value;
        }

        public String getValue() {
            return value;
        }

        @SchemaProperty(description = "Environment variable value.")
        public void setValue(String value) {
            this.value = value;
        }

    }

    @SchemaType(name = "ContainerLabel", description = "Container label with name and value.")
    public static class Label {

        protected String name;
        protected String value;

        public String getName() {
            return name;
        }

        @SchemaProperty(description = "Label name.")
        public void setName(String value) {
            this.name = value;
        }

        public String getValue() {
            return value;
        }

        @SchemaProperty(description = "Label value.")
        public void setValue(String value) {
            this.value = value;
        }

    }
}
