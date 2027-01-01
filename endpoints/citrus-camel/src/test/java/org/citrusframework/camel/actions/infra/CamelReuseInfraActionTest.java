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

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.apache.camel.catalog.CamelCatalog;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;
import org.apache.logging.log4j.core.layout.PatternLayout;
import org.citrusframework.TestResource;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class CamelReuseInfraActionTest extends org.citrusframework.junit.jupiter.AbstractUnitTest {

    private static final long ALIVE_PID = ProcessHandle.current().pid();
    /** Exceeds the maximum process id of the supported operating systems */
    private static final long DEAD_PID = 999_999_999L;

    private static final String SERVICE_DATA = """
            {
              "getServerUrl": "tcp://running-host:9999",
              "host": "running-host",
              "port": 9999,
              "password": "running-secret",
              "isFaultTolerant": true,
              "getConnectionProperties": { "foo": "running-bar" },
              "description": "Sample service",
              "serviceVersion": "1.0"
            }
            """;

    private final String infraServices = """
    [
      {
        "service": "%1$s",
        "implementation": "%2$s",
        "alias": [ "my-service" ],
        "aliasImplementation": [],
        "version": "1.0"
      },
      {
        "service": "%1$s",
        "implementation": "%2$s",
        "alias": [ "service" ],
        "aliasImplementation": [ "one", "two" ],
        "version": "1.0"
      },
      {
        "service": "%1$s",
        "implementation": "%3$s",
        "alias": [ "conflict" ],
        "aliasImplementation": [],
        "version": "1.0"
      },
      {
        "service": "%1$s",
        "implementation": "%4$s",
        "alias": [ "broken" ],
        "aliasImplementation": [],
        "version": "1.0"
      }
    ]
    """.formatted(MyService.class.getName(), MyServiceImpl.class.getName(),
            ConflictServiceImpl.class.getName(), BrokenServiceImpl.class.getName());

    @TempDir
    private Path camelDir;

    @Mock
    private CamelCatalog catalog;

    @BeforeEach
    public void init() {
        when(catalog.loadResource("test-infra", "metadata.json"))
                .thenReturn(new ByteArrayInputStream(infraServices.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    public void shouldReuseRunningService() throws IOException {
        serviceFile("my-service", ALIVE_PID, SERVICE_DATA);

        CamelRunInfraAction action = run("my-service").reuse(true).build();
        action.execute(context);

        Assertions.assertEquals("tcp://running-host:9999", context.getVariable("CITRUS_CAMEL_INFRA_MY_SERVICE_SERVER_URL"));
        Assertions.assertEquals("running-host", context.getVariable("CITRUS_CAMEL_INFRA_MY_SERVICE_HOST"));
        Assertions.assertEquals(9999, context.getVariable("CITRUS_CAMEL_INFRA_MY_SERVICE_PORT", Integer.class));
        Assertions.assertTrue(context.getVariable("CITRUS_CAMEL_INFRA_MY_SERVICE_FAULT_TOLERANT", Boolean.class));
        Assertions.assertEquals(Map.of("foo", "running-bar"), context.getVariable("CITRUS_CAMEL_INFRA_MY_SERVICE_CONNECTION_PROPERTIES", Map.class));
        Assertions.assertEquals("running-bar", context.getVariable("CITRUS_CAMEL_INFRA_MY_SERVICE_FOO"));
        Assertions.assertFalse(context.getVariables().containsKey("CITRUS_CAMEL_INFRA_MY_SERVICE_DESCRIPTION"));
        Assertions.assertFalse(context.getVariables().containsKey("CITRUS_CAMEL_INFRA_MY_SERVICE_SERVICE_VERSION"));

        Assertions.assertEquals("1.0", context.getVariable("citrus.camel.infra.my-service:meta", InfraService.class).version());
        Assertions.assertFalse(context.getVariableObject("citrus.camel.infra.my-service").toString().contains("running-secret"));

        // the test did not start the service, so it must not stop it
        Assertions.assertEquals(0, context.getFinalActions().size());

        TestResource resource = action.getTestResources().get(0);
        Assertions.assertEquals("my-service", resource.getName());
        Assertions.assertEquals("running", resource.getStatus());
        Assertions.assertTrue(resource.getOutput().contains("host=running-host"));
        Assertions.assertFalse(resource.getOutput().contains("running-secret"));
    }

    @Test
    public void shouldNotStopReusedServiceExplicitly() throws IOException {
        Path file = serviceFile("my-service", ALIVE_PID, SERVICE_DATA);

        CamelRunInfraAction action = run("my-service").reuse(true).build();
        action.execute(context);

        new CamelStopInfraAction.Builder().service("my-service").build().execute(context);

        Assertions.assertTrue(Files.exists(file));
        Assertions.assertEquals("running", action.getTestResources().get(0).getStatus());
    }

    @Test
    public void shouldReuseRunningServiceWithImplementation() throws IOException {
        // the Camel CLI does not record the implementation
        serviceFile("service", ALIVE_PID, SERVICE_DATA);

        run("service.two").reuse(true).build().execute(context);

        Assertions.assertEquals("running-host", context.getVariable("CITRUS_CAMEL_INFRA_SERVICE_TWO_HOST"));
    }

    @Test
    public void shouldStartServiceWhenNoneIsRunning() {
        run("my-service").reuse(true).build().execute(context);
        assertServiceStarted();
    }

    @Test
    public void shouldStartServiceWhenCamelDirDoesNotExist() {
        run("my-service").camelDir(camelDir.resolve("missing")).reuse(true).build().execute(context);
        assertServiceStarted();
    }

    @Test
    public void shouldIgnoreStaleOtherAndUnreadableServices() throws IOException {
        Path stale = serviceFile("my-service", DEAD_PID, SERVICE_DATA);
        serviceFile("my-service-other", ALIVE_PID, SERVICE_DATA);
        serviceFile("my", ALIVE_PID, SERVICE_DATA);
        serviceFile("my-service", ALIVE_PID, "");
        Files.writeString(camelDir.resolve("infra-my-service-abc.json"), SERVICE_DATA);

        run("my-service").reuse(true).build().execute(context);

        assertServiceStarted();
        Assertions.assertTrue(Files.exists(stale));
    }

    @Test
    public void shouldNotReuseByDefault() throws IOException {
        serviceFile("my-service", ALIVE_PID, SERVICE_DATA);
        run("my-service").build().execute(context);
        assertServiceStarted();
    }

    @Test
    public void shouldIgnoreRunningServiceWithNullConnectionData() throws IOException {
        serviceFile("my-service", ALIVE_PID, "null");

        run("my-service").reuse(true).build().execute(context);

        assertServiceStarted();
    }

    @Test
    public void shouldLogNullServiceProperty() throws IOException {
        serviceFile("my-service", ALIVE_PID, "{\"host\": null}");

        List<String> logs = captureLogs(() -> run("my-service").reuse(true).build().execute(context));

        Assertions.assertEquals("", context.getVariable("CITRUS_CAMEL_INFRA_MY_SERVICE_HOST"));
        Assertions.assertTrue(logs.stream().anyMatch(log -> log.contains("host='null'")), "Unexpected logs: " + logs);
    }

    @Test
    public void shouldExplainConflictWithRunningService() throws IOException {
        serviceFile("conflict", ALIVE_PID, SERVICE_DATA);

        CamelRunInfraAction action = run("conflict").fixedPort(true).build();
        CitrusRuntimeException thrown = Assertions.assertThrows(CitrusRuntimeException.class, () -> action.execute(context));

        Assertions.assertEquals("Camel infra service 'conflict' is already running on this machine (container camel-conflict). " +
                "Stop it with 'camel infra stop conflict', or enable the 'reuse' option to use the running service", thrown.getMessage());
        Assertions.assertNotNull(thrown.getCause());
    }

    @Test
    public void shouldExplainConflictWithUnmanagedContainer() {
        CamelRunInfraAction action = run("conflict").fixedPort(true).reuse(true).build();
        CitrusRuntimeException thrown = Assertions.assertThrows(CitrusRuntimeException.class, () -> action.execute(context));

        Assertions.assertEquals("Failed to run Camel infra service 'conflict' because the container camel-conflict already exists on this machine. " +
                "The container does not belong to a service started with 'camel infra run', so it can not be reused. " +
                "Remove the container, or do not use a fixed port", thrown.getMessage());
    }

    @Test
    public void shouldKeepMessageOfOtherFailures() throws IOException {
        serviceFile("broken", ALIVE_PID, SERVICE_DATA);

        CamelRunInfraAction action = run("broken").build();
        CitrusRuntimeException thrown = Assertions.assertThrows(CitrusRuntimeException.class, () -> action.execute(context));

        Assertions.assertEquals("Failed to run Camel infra service 'broken'", thrown.getMessage());
    }

    private CamelRunInfraAction.Builder run(String service) {
        return new CamelRunInfraAction.Builder()
                .service(service)
                .catalog(catalog)
                .camelDir(camelDir);
    }

    private void assertServiceStarted() {
        Assertions.assertEquals("my-host", context.getVariable("CITRUS_CAMEL_INFRA_MY_SERVICE_HOST"));
        Assertions.assertTrue(context.getVariable("citrus.camel.infra.my-service", MyServiceImpl.class).initialized.get());
        Assertions.assertEquals(1, context.getFinalActions().size());
    }

    private Path serviceFile(String service, long pid, String content) throws IOException {
        return Files.writeString(camelDir.resolve("infra-%s-%d.json".formatted(service, pid)), content);
    }

    private List<String> captureLogs(Runnable action) {
        TestAppender appender = new TestAppender();
        Logger logger = (Logger) LogManager.getLogger(CamelRunInfraAction.class);
        Level previousLevel = logger.getLevel();
        appender.start();
        logger.addAppender(appender);
        logger.setLevel(Level.DEBUG);

        try {
            action.run();
            return appender.messages;
        } finally {
            logger.removeAppender(appender);
            logger.setLevel(previousLevel);
            appender.stop();
        }
    }

    private static class TestAppender extends AbstractAppender {

        private final long threadId = Thread.currentThread().threadId();
        private final List<String> messages = new ArrayList<>();

        TestAppender() {
            super("camel-reuse-test", null, PatternLayout.createDefaultLayout(), false, Property.EMPTY_ARRAY);
        }

        @Override
        public void append(LogEvent event) {
            // only record logs from the test thread - the logger is shared with parallel test classes
            if (event.getThreadId() == threadId) {
                messages.add(event.getLevel() + ": " + event.getMessage().getFormattedMessage());
            }
        }
    }

    /** Fails like a container service whose fixed container name is in use */
    public static class ConflictServiceImpl extends MyServiceImpl {
        @Override
        public void initialize() {
            throw new IllegalStateException("Container startup failed", new IllegalStateException(
                    "Status 409: {\"message\":\"Conflict. The container name \\\"/camel-conflict\\\" is already in use by container \\\"00d8b6\\\". " +
                            "You have to remove (or rename) that container to be able to reuse that name.\"}"));
        }
    }

    public static class BrokenServiceImpl extends MyServiceImpl {
        @Override
        public void initialize() {
            throw new IllegalStateException("Something else");
        }
    }
}
