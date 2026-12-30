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

import java.nio.file.Path;

import org.citrusframework.config.CitrusConfigProperties;
import org.citrusframework.config.CitrusConfigProperty;
import org.citrusframework.util.StringUtils;

@CitrusConfigProperties(prefix = "citrus.camel.infra", description = "Camel infrastructure service settings")
public final class CamelInfraSettings {

    static final String CAMEL_INFRA_PROPERTY_PREFIX = "citrus.camel.infra.";
    static final String CAMEL_INFRA_ENV_PREFIX = "CITRUS_CAMEL_INFRA_";

    @CitrusConfigProperty(description = "When set to true test will automatically stop and remove Camel infra services.", type = "java.lang.Boolean", defaultValue = "true")
    private static final String AUTO_REMOVE_SERVICES_PROPERTY = CAMEL_INFRA_PROPERTY_PREFIX + "auto.remove.services";
    private static final String AUTO_REMOVE_SERVICES_ENV = CAMEL_INFRA_ENV_PREFIX + "AUTO_REMOVE_SERVICES";
    private static final String AUTO_REMOVE_SERVICES_DEFAULT = "true";

    @CitrusConfigProperty(description = "When set to true infra service output will be redirected to a file.", type = "java.lang.Boolean", defaultValue = "false")
    private static final String CAMEL_DUMP_SERVICE_OUTPUT_PROPERTY = CAMEL_INFRA_PROPERTY_PREFIX + "dump.service.output";
    private static final String CAMEL_DUMP_SERVICE_OUTPUT_ENV = CAMEL_INFRA_ENV_PREFIX + "DUMP_SERVICE_OUTPUT";
    private static final String CAMEL_DUMP_SERVICE_OUTPUT_DEFAULT = "false";

    @CitrusConfigProperty(description = "Fixed port for infra services.", type = "java.lang.Integer", defaultValue = "-1")
    private static final String PORT_PROPERTY = CAMEL_INFRA_PROPERTY_PREFIX + "port";
    private static final String PORT_ENV = CAMEL_INFRA_ENV_PREFIX + "PORT";
    private static final String PORT_DEFAULT = "-1";

    @CitrusConfigProperty(description = "Service-specific port template for a named infra service.", type = "java.lang.Integer", defaultValue = "-1")
    private static final String SERVICE_PORT_PROPERTY = CAMEL_INFRA_PROPERTY_PREFIX + "%s.port";
    private static final String SERVICE_PORT_ENV = CAMEL_INFRA_ENV_PREFIX + "%s_PORT";

    @CitrusConfigProperty(description = "When set to true infra services use fixed ports instead of random ports.", type = "java.lang.Boolean", defaultValue = "false")
    private static final String FIXED_PORT_PROPERTY = CAMEL_INFRA_PROPERTY_PREFIX + "fixedPort";
    private static final String FIXED_PORT_ENV = CAMEL_INFRA_ENV_PREFIX + "FIXED_PORT";
    private static final String FIXED_PORT_DEFAULT = "false";

    @CitrusConfigProperty(description = "When set to true test uses infra services that have been started with the Camel CLI before the test.", type = "java.lang.Boolean", defaultValue = "false")
    private static final String REUSE_PROPERTY = CAMEL_INFRA_PROPERTY_PREFIX + "reuse";
    private static final String REUSE_ENV = CAMEL_INFRA_ENV_PREFIX + "REUSE";
    private static final String REUSE_DEFAULT = "false";

    @CitrusConfigProperty(description = "Directory where the Camel CLI saves the state of running infra services. Uses the directory .camel in the user home by default.")
    private static final String WORKING_DIR_PROPERTY = CAMEL_INFRA_PROPERTY_PREFIX + "working.dir";
    private static final String WORKING_DIR_ENV = CAMEL_INFRA_ENV_PREFIX + "WORKING_DIR";

    @CitrusConfigProperty(description = "Camel runtime infra port property.", type = "java.lang.Integer")
    public static final String CAMEL_INFRA_PORT_PROPERTY = "camel.infra.port";
    @CitrusConfigProperty(description = "Camel runtime infra fixed port property.", type = "java.lang.Boolean")
    public static final String CAMEL_INFRA_FIXED_PORT_PROPERTY = "camel.infra.fixedPort";

    private CamelInfraSettings() {
        //prevent instantiation of utility class
    }

    /**
     * When set to true test will automatically stop and remove Camel infra services that have been started.
     */
    public static boolean isAutoRemoveServices() {
        return Boolean.parseBoolean(System.getProperty(AUTO_REMOVE_SERVICES_PROPERTY,
                System.getenv(AUTO_REMOVE_SERVICES_ENV) != null ? System.getenv(AUTO_REMOVE_SERVICES_ENV) : AUTO_REMOVE_SERVICES_DEFAULT));
    }

    /**
     * When set to true infra service output will be redirected to a file in the current working directory.
     */
    public static boolean isDumpServiceOutput() {
        return Boolean.parseBoolean(System.getProperty(CAMEL_DUMP_SERVICE_OUTPUT_PROPERTY,
                System.getenv(CAMEL_DUMP_SERVICE_OUTPUT_ENV) != null ? System.getenv(CAMEL_DUMP_SERVICE_OUTPUT_ENV) : CAMEL_DUMP_SERVICE_OUTPUT_DEFAULT));
    }

    /**
     * When set infra services use this port as a fixed port.
     */
    public static int port() {
        return Integer.parseInt(System.getProperty(PORT_PROPERTY,
                System.getenv(PORT_ENV) != null ? System.getenv(PORT_ENV) : PORT_DEFAULT));
    }

    /**
     * When set to true infra service uses fixed ports. Otherwise, services use random ports for better isolation.
     */
    public static boolean isFixedPort() {
        return Boolean.parseBoolean(System.getProperty(FIXED_PORT_PROPERTY,
                System.getenv(FIXED_PORT_ENV) != null ? System.getenv(FIXED_PORT_ENV) : FIXED_PORT_DEFAULT));
    }

    /**
     * When set to true test uses infra services that have been started with the Camel CLI before the test.
     * The test starts the service when it is not running, and does not stop a service that it has not started.
     */
    public static boolean isReuse() {
        return Boolean.parseBoolean(System.getProperty(REUSE_PROPERTY,
                System.getenv(REUSE_ENV) != null ? System.getenv(REUSE_ENV) : REUSE_DEFAULT));
    }

    /**
     * Directory where the Camel CLI saves the state of running infra services.
     * Uses the directory .camel in the user home by default.
     */
    public static Path getWorkingDir() {
        String workingDir = System.getProperty(WORKING_DIR_PROPERTY, System.getenv(WORKING_DIR_ENV));
        return StringUtils.hasText(workingDir) ? Path.of(workingDir) : RunningInfraService.getDefaultCamelDir();
    }

    /**
     * Retrieve the service port from environment settings for given full service name.
     * Full service name must be specified as system property or environment variable.
     */
    public static int getServicePort(String fullServiceName) {
        String serviceEnvVarName = SERVICE_PORT_ENV.formatted(
                fullServiceName.replaceAll("[^a-zA-Z0-9]", "_").toUpperCase());
        return Integer.parseInt(System.getProperty(SERVICE_PORT_PROPERTY.formatted(fullServiceName),
                System.getenv(serviceEnvVarName) != null ? System.getenv(serviceEnvVarName) : PORT_DEFAULT));
    }
}
