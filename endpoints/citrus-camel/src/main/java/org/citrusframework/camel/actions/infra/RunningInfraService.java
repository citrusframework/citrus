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
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Camel infra service that has been started outside the test with {@code camel infra run}.
 * The Camel CLI saves the connection data of each running service to a file {@code infra-<service>-<pid>.json} in the
 * Camel directory. The file does not tell which implementation of the service is running.
 *
 * @param serviceName the service name without implementation.
 * @param pid the id of the Camel CLI process that runs the service.
 * @param properties the service properties, named after the methods of the service interface.
 */
public record RunningInfraService(String serviceName, long pid, Map<String, Object> properties) {

    private static final Logger logger = LoggerFactory.getLogger(RunningInfraService.class);

    private static final ObjectMapper jsonMapper = new ObjectMapper();

    /** Properties added by the Camel CLI that are not part of the service interface */
    private static final List<String> CLI_PROPERTIES = List.of("description", "serviceVersion");

    /**
     * Default directory where the Camel CLI saves the state of running services.
     */
    static Path getDefaultCamelDir() {
        return Path.of(resolveHomeDir(System.getProperty("user.home"), System.getenv("HOME")), ".camel");
    }

    /**
     * Resolves the user home directory like Camel CLI does, including the fallback to the HOME environment
     * variable when the user.home system property is missing, blank or unresolved.
     * Uses the current directory when none of them is set.
     */
    static String resolveHomeDir(String userHome, String homeEnv) {
        if (userHome == null || userHome.isBlank() || userHome.startsWith("?")) {
            return homeEnv != null ? homeEnv : "";
        }
        return userHome;
    }

    /**
     * Finds a running service with the exact given name. When the service runs multiple times the one with the lowest
     * process id is used.
     */
    static Optional<RunningInfraService> find(Path camelDir, String serviceName) {
        if (!Files.isDirectory(camelDir)) {
            return Optional.empty();
        }

        Pattern fileName = Pattern.compile("infra-%s-(\\d{1,18})\\.json".formatted(Pattern.quote(serviceName)));
        try (Stream<Path> files = Files.list(camelDir)) {
            return files.map(file -> {
                        Matcher matcher = fileName.matcher(file.getFileName().toString());
                        return matcher.matches() ? read(file, serviceName, Long.parseLong(matcher.group(1))) : null;
                    })
                    .filter(Objects::nonNull)
                    .min(Comparator.comparingLong(RunningInfraService::pid));
        } catch (IOException e) {
            logger.warn("Failed to look up running Camel infra services in '{}'", camelDir, e);
            return Optional.empty();
        }
    }

    private static RunningInfraService read(Path file, String serviceName, long pid) {
        if (!isAlive(pid)) {
            // left behind by a process that has been killed
            return null;
        }

        try {
            Map<String, Object> connectionData = jsonMapper.readValue(Files.readString(file), new TypeReference<Map<String, Object>>() {});
            if (connectionData == null) {
                logger.warn("Ignoring running Camel infra service '{}' (PID: {}), because its connection data is not readable", serviceName, pid);
                return null;
            }
            Map<String, Object> properties = new HashMap<>(connectionData);
            CLI_PROPERTIES.forEach(properties::remove);
            return new RunningInfraService(serviceName, pid, properties);
        } catch (IOException e) {
            // do not log the exception as it may include parts of the connection data
            logger.warn("Ignoring running Camel infra service '{}' (PID: {}), because its connection data is not readable", serviceName, pid);
            return null;
        }
    }

    private static boolean isAlive(long pid) {
        return ProcessHandle.of(pid).map(ProcessHandle::isAlive).orElse(false);
    }

    /**
     * Also used to provide the service status in the test report.
     */
    public boolean isRunning() {
        return isAlive(pid);
    }

    /**
     * Leaves out the properties because these may include credentials.
     */
    @Override
    public String toString() {
        return "RunningInfraService[serviceName=%s, pid=%d]".formatted(serviceName, pid);
    }
}
