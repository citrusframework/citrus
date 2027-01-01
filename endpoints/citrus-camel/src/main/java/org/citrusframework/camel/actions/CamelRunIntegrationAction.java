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

package org.citrusframework.camel.actions;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import org.citrusframework.TestResource;
import org.citrusframework.TestResourceAware;
import org.citrusframework.api.actions.camel.CamelIntegrationRunActionBuilder;
import org.citrusframework.camel.actions.infra.CamelComponentPropertyResolver;
import org.citrusframework.camel.cli.CamelCliSettings;
import org.citrusframework.context.TestContext;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.jbang.ProcessAndOutput;
import org.citrusframework.spi.Resource;
import org.citrusframework.util.FileUtils;
import org.citrusframework.util.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import static org.citrusframework.camel.dsl.CamelSupport.camel;

/**
 * Runs given Camel integration with Camel CLI tooling.
 */
public class CamelRunIntegrationAction extends AbstractCamelCliAction implements TestResourceAware {

    /** Logger */
    private static final Logger logger = LoggerFactory.getLogger(CamelRunIntegrationAction.class);

    /** Name of the Camel integration properties file */
    private static final String APPLICATION_PROPERTIES_FILE = "application.properties";

    /** Name of Camel integration */
    private final String integrationName;

    /** Camel integration resource */
    private final Resource integrationResource;

    /** Optional list of resource files to include */
    private final List<String> resourceFiles;

    /** Source code to run as a Camel integration */
    private final String sourceCode;

    /** Camel CLI command arguments */
    private final List<String> args;

    /** Environment variables set on the Camel CLI process */
    private final Map<String, String> envVars;

    /** System properties set on the Camel CLI process */
    private final Map<String, String> systemProperties;

    private final Integer port;

    private final boolean autoRemoveResources;

    private final boolean waitForRunningState;
    private final boolean dumpIntegrationOutput;
    private final boolean autoSetProperties;
    private final boolean skipPlugins;

    /** Resource of the Camel integration started by this action, exposed to the test report */
    private CamelIntegrationResource resource;

    /**
     * Default constructor.
     */
    public CamelRunIntegrationAction(Builder builder) {
        super("run", builder);

        this.integrationName = builder.integrationName;
        this.integrationResource = builder.integrationResource;
        this.resourceFiles = builder.resourceFiles;
        this.sourceCode = builder.sourceCode;
        this.args = builder.args;
        this.envVars = builder.envVars;
        this.systemProperties = builder.systemProperties;
        this.port = builder.port;
        this.autoRemoveResources = builder.autoRemoveResources;
        this.waitForRunningState = builder.waitForRunningState;
        this.dumpIntegrationOutput = builder.dumpIntegrationOutput;
        this.autoSetProperties = builder.autoSetProperties;
        this.skipPlugins = builder.skipPlugins;
    }

    @Override
    @SuppressWarnings("deprecation")
    public void doExecute(TestContext context) {
        String name;
        if (StringUtils.hasText(integrationName)) {
            name = context.replaceDynamicContentInString(integrationName);
        } else if (integrationResource != null) {
            name = CamelIntegrationName.fromFileName(integrationResource.file().getName());
        } else {
            name = "route";
        }

        try {
            logger.info("Starting Camel integration '%s' ...".formatted(name));

            Path integrationToRun;
            if (StringUtils.hasText(sourceCode)) {
                Path workDir = CamelCliSettings.getWorkDir();
                Files.createDirectories(workDir);
                integrationToRun = workDir.resolve(String.format("%s.%s", name, getFileExt(sourceCode)));
                Files.writeString(integrationToRun, sourceCode,
                        StandardOpenOption.WRITE,
                        StandardOpenOption.CREATE,
                        StandardOpenOption.TRUNCATE_EXISTING);
            } else if (integrationResource != null) {
                integrationToRun = integrationResource.file().toPath();
            } else {
                throw new CitrusRuntimeException("Missing Camel integration source code or file");
            }

            camelCli().dumpIntegrationOutput(dumpIntegrationOutput);
            camelCli().withEnvs(context.resolveDynamicValuesInMap(envVars));

            Path workingDir = integrationToRun.toAbsolutePath().getParent();

            Map<String, String> resolvedSystemProperties = new HashMap<>(context.resolveDynamicValuesInMap(systemProperties));
            if (autoSetProperties) {
                autoSetComponentProperties(context, resolvedSystemProperties, workingDir);
            }
            camelCli().withSystemProperties(resolvedSystemProperties);
            camelCli().workingDir(workingDir);

            List<String> resolvedArgs = new ArrayList<>(context.resolveDynamicValuesInList(args));

            Integer effectivePort = port;
            if (port != null) {
                resolvedArgs.add("--port=%d".formatted(port));
            } else {
                effectivePort = extractPortFromArgs(resolvedArgs);
            }

            ProcessAndOutput pao = camelCli().run(name, integrationToRun.getFileName().toString(), resourceFiles, skipPlugins,
                    resolvedArgs.toArray(String[]::new));

            resource = new CamelIntegrationResource(name, pao);

            verifyProcessIsAlive(pao, name);

            Long pid = pao.getProcessId();

            context.setVariable("%s:%s".formatted(name, CamelRunTestVariables.PID.suffix()), pid);
            context.setVariable("%s:%s:%d".formatted(name, CamelRunTestVariables.PROCESS.suffix(), pid), pao);
            context.setVariable(name + CamelIntegrationResource.CONTEXT_VARIABLE_SUFFIX, resource);

            logger.info("Started Camel integration '%s' (%s)".formatted(name, pid));

            if (autoRemoveResources) {
                context.doFinally(camel()
                        .jbang()
                        .stop()
                        .integration(name));
            }

            if (waitForRunningState) {
                logger.info("Waiting for the Camel integration '%s' (%s) to be running ...".formatted(name, pid));
                new CamelVerifyIntegrationAction.Builder()
                        .integrationName(name)
                        .isRunning()
                        .build()
                        .execute(context);
            } else {
                logger.info("Started Camel integration '%s' (%s) — not waiting for running state".formatted(name, pid));
            }

            if (effectivePort != null) {
                resolveServerEndpoint(name, effectivePort, context);
            }
        } catch (IOException e) {
            throw new CitrusRuntimeException("Failed to create temporary file from Camel integration source", e);
        }
    }

    void autoSetComponentProperties(TestContext context, Map<String, String> systemProperties, Path workingDir) {
        try {
            String routeSource = sourceCode;
            if (!StringUtils.hasText(routeSource) && integrationResource != null) {
                routeSource = FileUtils.readToString(integrationResource);
            }

            Map<String, String> userDefinedProperties = loadApplicationProperties(workingDir);
            Map<String, String> autoSetProperties = CamelComponentPropertyResolver.resolveProperties(routeSource, context);

            applyAutoSetComponentProperties(systemProperties, userDefinedProperties, autoSetProperties);
        } catch (IOException e) {
            logger.warn("Failed to auto set Camel component properties - skipping automatic property resolution: {}", e.getMessage());
            logger.debug("Failed to auto set Camel component properties", e);
        }
    }

    /**
     * Reads the application properties of the Camel integration. Camel resolves component properties with
     * system properties taking precedence over properties files. So user defined application properties
     * must never be overwritten by automatically resolved component properties.
     * @param workingDir the working directory of the Camel integration run
     * @return the user defined application properties, never {@code null}
     */
    static Map<String, String> loadApplicationProperties(Path workingDir) throws IOException {
        Map<String, String> userDefinedProperties = new HashMap<>();

        Path propertiesFile = workingDir.resolve(APPLICATION_PROPERTIES_FILE);
        if (Files.isRegularFile(propertiesFile)) {
            Properties properties = new Properties();
            try (InputStream inputStream = Files.newInputStream(propertiesFile)) {
                properties.load(inputStream);
            }

            properties.forEach((key, value) -> userDefinedProperties.put(key.toString(), value.toString()));
        }

        return userDefinedProperties;
    }

    /**
     * Adds automatically resolved component properties. User defined system properties and user defined
     * application properties are never overwritten.
     * @param systemProperties the system properties of the Camel integration run
     * @param userDefinedProperties the user defined application properties
     * @param autoSetProperties the automatically resolved component properties
     */
    static void applyAutoSetComponentProperties(Map<String, String> systemProperties, Map<String, String> userDefinedProperties,
            Map<String, String> autoSetProperties) {
        autoSetProperties.forEach((key, value) -> {
            if (!systemProperties.containsKey(key) && !userDefinedProperties.containsKey(key)) {
                systemProperties.put(key, value);
            } else {
                logger.debug("Skipping auto set Camel component property '{}' - already defined by the user", key);
            }
        });
    }

    private void resolveServerEndpoint(String name, int effectivePort, TestContext context) {
        if (effectivePort == 0) {
            String serverUrl = camelCli().getPlatformHttpServer(name);
            if (serverUrl.isBlank()) {
                logger.debug("No platform-http server found for Camel integration '{}'", name);
                return;
            }

            serverUrl = serverUrl.replace("0.0.0.0", "localhost");

            int portSeparator = serverUrl.lastIndexOf(':');
            if (portSeparator > 0) {
                String portValue = serverUrl.substring(portSeparator + 1);
                context.setVariable("%s%s%s".formatted(name, CamelRunTestVariables.PORT.separator(), CamelRunTestVariables.PORT.suffix()), portValue);
                logger.info("Camel integration '{}' platform-http port: {}", name, portValue);
            }

            context.setVariable("%s%s%s".formatted(name, CamelRunTestVariables.URL.separator(), CamelRunTestVariables.URL.suffix()), serverUrl);
            logger.info("Camel integration '{}' platform-http URL: {}", name, serverUrl);
        } else {
            String portValue = String.valueOf(effectivePort);
            String serverUrl = "http://localhost:%d".formatted(effectivePort);
            context.setVariable("%s%s%s".formatted(name, CamelRunTestVariables.PORT.separator(), CamelRunTestVariables.PORT.suffix()), portValue);
            context.setVariable("%s%s%s".formatted(name, CamelRunTestVariables.URL.separator(), CamelRunTestVariables.URL.suffix()), serverUrl);
            logger.info("Camel integration '{}' platform-http port: {}", name, portValue);
            logger.info("Camel integration '{}' platform-http URL: {}", name, serverUrl);
        }
    }

    static Integer extractPortFromArgs(List<String> args) {
        return args.stream()
                .filter(arg -> arg.startsWith("--port="))
                .map(arg -> arg.substring("--port=".length()))
                .map(Integer::parseInt)
                .findFirst()
                .orElse(null);
    }

    private static void verifyProcessIsAlive(ProcessAndOutput pao, String name) {
        if (!pao.getProcess().isAlive()) {
            logger.info("Failed to start Camel integration '%s'".formatted(name));
            logger.info(pao.getOutput());

            throw new CitrusRuntimeException(String.format("Failed to start Camel integration - exit code %s", pao.getProcess().exitValue()));
        }
    }

    @Override
    public List<TestResource> getTestResources() {
        return resource == null ? List.of() : List.of(resource);
    }

    public String getIntegrationName() {
        return integrationName;
    }

    /**
     * Action builder.
     */
    public static final class Builder extends AbstractCamelCliAction.Builder<CamelRunIntegrationAction, Builder>
            implements CamelIntegrationRunActionBuilder<CamelRunIntegrationAction, Builder> {

        private String sourceCode;
        private String integrationName;
        private Resource integrationResource;
        private final List<String> resourceFiles = new ArrayList<>();

        private final List<String> args = new ArrayList<>();
        private final Map<String, String> envVars = new HashMap<>();
        private Resource envVarsFile;
        private final Map<String, String> systemProperties = new HashMap<>();
        private Resource systemPropertiesFile;

        private Integer port;

        private String stub;

        private boolean autoRemoveResources = CamelCliSettings.isAutoRemoveResources();
        private boolean waitForRunningState = CamelCliSettings.isWaitForRunningState();
        private boolean dumpIntegrationOutput = CamelCliSettings.isDumpIntegrationOutput();
        private boolean autoSetProperties = CamelCliSettings.isAutoSetProperties();
        private boolean skipPlugins = CamelCliSettings.isSkipPlugins();

        @Override
        public Builder integration(String sourceCode) {
            this.sourceCode = sourceCode;
            return this;
        }

        @Override
        public Builder integration(Resource resource) {
            this.integrationResource = resource;
            if (integrationName == null) {
                this.integrationName = CamelIntegrationName.fromFileName(FileUtils.getFileName(resource.location()));
            }
            return this;
        }

        @Override
        public Builder addResource(Resource resource) {
            this.resourceFiles.add(resource.file().getAbsolutePath());
            return this;
        }

        @Override
        public Builder addResource(String resourcePath) {
            this.resourceFiles.add(resourcePath);
            return this;
        }

        @Override
        public Builder integration(String name, String sourceCode) {
            this.integrationName = name;
            this.sourceCode = sourceCode;
            return this;
        }

        @Override
        public Builder integrationName(String name) {
            this.integrationName = name;
            return this;
        }

        @Override
        public Builder withArg(String arg) {
            this.args.add(arg);
            return this;
        }

        @Override
        public Builder withArg(String name, String value) {
            this.args.add(name);
            this.args.add(value);
            return this;
        }

        @Override
        public Builder withArgs(String... args) {
            this.args.addAll(Arrays.asList(args));
            return this;
        }

        @Override
        public Builder withEnv(String key, String value) {
            this.envVars.put(key, value);
            return this;
        }

        @Override
        public Builder withEnvs(Map<String, String> envVars) {
            this.envVars.putAll(envVars);
            return this;
        }

        @Override
        public Builder withEnvs(Resource envVarsFile) {
            this.envVarsFile = envVarsFile;
            return this;
        }

        @Override
        public Builder withSystemProperty(String key, String value) {
            this.systemProperties.put(key, value);
            return this;
        }

        @Override
        public Builder withSystemProperties(Map<String, String> systemProperties) {
            this.systemProperties.putAll(systemProperties);
            return this;
        }

        @Override
        public Builder withSystemProperties(Resource systemPropertiesFile) {
            this.systemPropertiesFile = systemPropertiesFile;
            return this;
        }

        @Override
        public Builder dumpIntegrationOutput(boolean enabled) {
            this.dumpIntegrationOutput = enabled;
            return this;
        }

        @Override
        public Builder autoRemove(boolean enabled) {
            this.autoRemoveResources = enabled;
            return this;
        }

        @Override
        public Builder waitForRunningState(boolean enabled) {
            this.waitForRunningState = enabled;
            return this;
        }

        @Override
        public Builder autoSetProperties(boolean enabled) {
            this.autoSetProperties = enabled;
            return this;
        }

        @Override
        public Builder skipPlugins(boolean enabled) {
            this.skipPlugins = enabled;
            return this;
        }

        @Override
        public Builder port(int port) {
            this.port = port;
            return this;
        }

        @Override
        public Builder stub(String... components) {
            this.stub = String.join(",", components);
            return this;
        }

        @Override
        public CamelRunIntegrationAction doBuild() {
            if (systemPropertiesFile != null) {
                Properties props = new Properties();
                try {
                    props.load(systemPropertiesFile.getInputStream());
                    props.forEach((k, v) -> systemProperties.putIfAbsent(k.toString(), v.toString()));
                } catch (IOException e) {
                    throw new CitrusRuntimeException("Failed to read properties file", e);
                }
            }

            if (envVarsFile != null) {
                Properties props = new Properties();
                try {
                    props.load(envVarsFile.getInputStream());
                    props.forEach((k, v) -> envVars.putIfAbsent(k.toString(), v.toString()));
                } catch (IOException e) {
                    throw new CitrusRuntimeException("Failed to read properties file", e);
                }
            }

            if (StringUtils.hasText(stub)) {
                args.add("--stub=%s".formatted(stub));
            }

            return new CamelRunIntegrationAction(this);
        }

    }
}
