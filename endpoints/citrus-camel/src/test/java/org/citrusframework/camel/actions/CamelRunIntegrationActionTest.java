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
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import org.citrusframework.TestResource;
import org.citrusframework.camel.cli.CamelCli;
import org.citrusframework.context.TestContext;
import org.citrusframework.context.TestContextFactory;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.jbang.ProcessAndOutput;
import org.citrusframework.spi.ReferenceResolver;
import org.citrusframework.spi.Resources;
import org.citrusframework.spi.SimpleReferenceResolver;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.springframework.test.util.ReflectionTestUtils.getField;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class CamelRunIntegrationActionTest {

    /**
     * The Camel unit tests run with concurrent test classes. Holding the lock that serialises
     * {@link CamelCli#version()} keeps a real Camel CLI start of another test class out of the way
     * while this test inspects the state of a started integration process.
     */
    private static final Object CAMEL_CLI_VERSION_LOCK = getField(CamelCli.class, "VERSION_LOCK");

    private final CamelCli camelCli = mock(CamelCli.class);

    private final ReferenceResolver referenceResolver = referenceResolverWithMockedCli();

    private final List<Path> tempDirectories = new ArrayList<>();

    private final List<Process> processes = new ArrayList<>();

    @AfterEach
    public void cleanup() throws IOException {
        for (Process process : processes) {
            process.destroy();
            try {
                if (!process.waitFor(10, TimeUnit.SECONDS)) {
                    process.destroyForcibly();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        processes.clear();

        for (Path tempDirectory : tempDirectories) {
            if (Files.exists(tempDirectory)) {
                try (var paths = Files.walk(tempDirectory)) {
                    paths.sorted(Comparator.reverseOrder()).forEach(path -> {
                        try {
                            Files.deleteIfExists(path);
                        } catch (IOException e) {
                            // ignore - cleanup is best effort
                        }
                    });
                }
            }
        }
    }

    private Path createTempDirectory(String prefix) throws IOException {
        Path tempDirectory = Files.createTempDirectory(prefix);
        tempDirectories.add(tempDirectory);
        return tempDirectory;
    }

    @Test
    public void shouldExposeStartedIntegrationAsResource() throws Exception {
        ProcessAndOutput pao = runningProcess("sleep 30");
        whenCamelCliRuns(pao);

        TestContext context = TestContextFactory.newInstance().getObject();
        CamelRunIntegrationAction action = builder()
                .integration("started", "from('timer:tick').log('hello')")
                .autoRemove(false)
                .waitForRunningState(false)
                .build();

        synchronized (CAMEL_CLI_VERSION_LOCK) {
            action.execute(context);

            List<TestResource> resources = action.getTestResources();
            assertEquals(1, resources.size());
            assertEquals("started", resources.get(0).getName());
            assertEquals("running", resources.get(0).getStatus());
            assertEquals(TestResource.Kind.INTEGRATION, resources.get(0).getKind());
            assertNotNull(context.getVariable("started" + CamelIntegrationResource.CONTEXT_VARIABLE_SUFFIX,
                    CamelIntegrationResource.class));
        }
    }

    @Test
    public void shouldExposeIntegrationThatExitsAtOnce() throws Exception {
        ProcessAndOutput pao = exitedProcess("echo 'Caused by: java.lang.IllegalArgumentException: Unknown component: bogus'; exit 1");
        whenCamelCliRuns(pao);

        TestContext context = TestContextFactory.newInstance().getObject();
        CamelRunIntegrationAction action = builder()
                .integration("broken", "from('timer:tick').log('hello')")
                .autoRemove(false)
                .waitForRunningState(false)
                .build();

        synchronized (CAMEL_CLI_VERSION_LOCK) {
            assertThrows(CitrusRuntimeException.class, () -> action.execute(context));

            List<TestResource> resources = action.getTestResources();
            assertEquals(1, resources.size());
            assertEquals("broken", resources.get(0).getName());
            assertEquals("exited with code 1", resources.get(0).getStatus());
            assertEquals("java.lang.IllegalArgumentException: Unknown component: bogus", resources.get(0).getError());
            assertNull(context.getVariables().get("broken" + CamelIntegrationResource.CONTEXT_VARIABLE_SUFFIX));
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    public void shouldLetInlineSystemPropertiesOverrideFile() {
        CamelRunIntegrationAction action = builder()
                .integration("test", "from('timer:tick').log('hello')")
                .withSystemProperties(Resources.create(
                        "classpath:org/citrusframework/camel/actions/system.properties"))
                .withSystemProperty("server.port", "9090")
                .withSystemProperty("greeting", "Hello inline")
                .build();

        Map<String, String> props = (Map<String, String>) getField(action, "systemProperties");

        assertEquals("9090", props.get("server.port"));
        assertEquals("Hello inline", props.get("greeting"));
        assertEquals("localhost", props.get("server.host"));
    }

    @Test
    @SuppressWarnings("unchecked")
    public void shouldLetInlineSystemPropertiesOverrideFileRegardlessOfOrder() {
        CamelRunIntegrationAction action = builder()
                .integration("test", "from('timer:tick').log('hello')")
                .withSystemProperty("server.port", "9090")
                .withSystemProperty("greeting", "Hello inline")
                .withSystemProperties(Resources.create(
                        "classpath:org/citrusframework/camel/actions/system.properties"))
                .build();

        Map<String, String> props = (Map<String, String>) getField(action, "systemProperties");

        assertEquals("9090", props.get("server.port"));
        assertEquals("Hello inline", props.get("greeting"));
        assertEquals("localhost", props.get("server.host"));
    }

    @Test
    public void shouldAutoSetPropertiesByDefault() {
        CamelRunIntegrationAction action = builder()
                .integration("test", "from('timer:tick').log('hello')")
                .build();

        assertEquals(true, getField(action, "autoSetProperties"));
    }

    @Test
    public void shouldDisableAutoSetProperties() {
        CamelRunIntegrationAction action = builder()
                .integration("test", "from('timer:tick').log('hello')")
                .autoSetProperties(false)
                .build();

        assertEquals(false, getField(action, "autoSetProperties"));
    }

    @Test
    public void shouldNotOverwriteUserDefinedSystemProperties() {
        Map<String, String> systemProperties = new HashMap<>();
        systemProperties.put("camel.component.kafka.brokers", "user-defined:9092");

        CamelRunIntegrationAction.applyAutoSetComponentProperties(
                systemProperties,
                Map.of(),
                Map.of("camel.component.kafka.brokers", "auto-set:9092"));

        assertEquals("user-defined:9092", systemProperties.get("camel.component.kafka.brokers"));
    }

    @Test
    public void shouldNotOverwriteUserDefinedApplicationProperties() {
        Map<String, String> systemProperties = new HashMap<>();

        CamelRunIntegrationAction.applyAutoSetComponentProperties(
                systemProperties,
                Map.of("camel.component.kafka.brokers", "application.properties:9092"),
                Map.of("camel.component.kafka.brokers", "auto-set:9092"));

        assertFalse(systemProperties.containsKey("camel.component.kafka.brokers"));
    }

    @Test
    public void shouldAddAutoSetProperties() {
        Map<String, String> systemProperties = new HashMap<>();

        CamelRunIntegrationAction.applyAutoSetComponentProperties(
                systemProperties,
                Map.of(),
                Map.of("camel.component.kafka.brokers", "auto-set:9092"));

        assertEquals("auto-set:9092", systemProperties.get("camel.component.kafka.brokers"));
    }

    @Test
    public void shouldReadApplicationPropertiesOfIntegration() throws IOException {
        Path workingDir = createTempDirectory("citrus-camel-run");
        Files.writeString(workingDir.resolve("application.properties"),
                "camel.component.kafka.brokers=application.properties:9092\ncamel.main.name=test\n");

        Map<String, String> userDefinedProperties = CamelRunIntegrationAction.loadApplicationProperties(workingDir);

        assertEquals("application.properties:9092", userDefinedProperties.get("camel.component.kafka.brokers"));
        assertEquals("test", userDefinedProperties.get("camel.main.name"));
    }

    @Test
    public void shouldReadNoApplicationPropertiesIfMissing() throws IOException {
        Path workingDir = createTempDirectory("citrus-camel-run");

        assertTrue(CamelRunIntegrationAction.loadApplicationProperties(workingDir).isEmpty());
    }

    @Test
    public void shouldNotSetPortByDefault() {
        CamelRunIntegrationAction action = builder()
                .integration("test", "from('timer:tick').log('hello')")
                .build();

        assertNull(getField(action, "port"));
    }

    @Test
    public void shouldSetPortToZero() {
        CamelRunIntegrationAction action = builder()
                .integration("test", "from('timer:tick').log('hello')")
                .port(0)
                .build();

        assertEquals(0, getField(action, "port"));
    }

    @Test
    public void shouldSetExplicitPort() {
        CamelRunIntegrationAction action = builder()
                .integration("test", "from('timer:tick').log('hello')")
                .port(9090)
                .build();

        assertEquals(9090, getField(action, "port"));
    }

    @Test
    public void shouldPassPortArgToCamelCli() throws Exception {
        ProcessAndOutput pao = runningProcess("sleep 30");

        List<String> capturedArgs = new ArrayList<>();
        when(camelCli.run(anyString(), anyString(), anyList(), anyBoolean(), any(String[].class)))
                .thenAnswer(invocation -> {
                    Object[] allArgs = invocation.getArguments();
                    for (int i = 4; i < allArgs.length; i++) {
                        capturedArgs.add((String) allArgs[i]);
                    }
                    return pao;
                });
        when(camelCli.getPlatformHttpServer(anyString())).thenReturn("");

        TestContext context = TestContextFactory.newInstance().getObject();
        CamelRunIntegrationAction action = builder()
                .integration("test-port", "from('timer:tick').log('hello')")
                .port(0)
                .autoRemove(false)
                .waitForRunningState(false)
                .build();

        synchronized (CAMEL_CLI_VERSION_LOCK) {
            action.execute(context);
            assertTrue(capturedArgs.contains("--port=0"), "Expected --port=0 in args: " + capturedArgs);
        }
    }

    @Test
    public void shouldPassExplicitPortArgToCamelCli() throws Exception {
        ProcessAndOutput pao = runningProcess("sleep 30");

        List<String> capturedArgs = new ArrayList<>();
        when(camelCli.run(anyString(), anyString(), anyList(), anyBoolean(), any(String[].class)))
                .thenAnswer(invocation -> {
                    Object[] allArgs = invocation.getArguments();
                    for (int i = 4; i < allArgs.length; i++) {
                        capturedArgs.add((String) allArgs[i]);
                    }
                    return pao;
                });

        TestContext context = TestContextFactory.newInstance().getObject();
        CamelRunIntegrationAction action = builder()
                .integration("test-port", "from('timer:tick').log('hello')")
                .port(9090)
                .autoRemove(false)
                .waitForRunningState(false)
                .build();

        synchronized (CAMEL_CLI_VERSION_LOCK) {
            action.execute(context);
            assertTrue(capturedArgs.contains("--port=9090"), "Expected --port=9090 in args: " + capturedArgs);
        }
    }

    @Test
    public void shouldNotPassPortArgWhenNotSet() throws Exception {
        ProcessAndOutput pao = runningProcess("sleep 30");

        List<String> capturedArgs = new ArrayList<>();
        when(camelCli.run(anyString(), anyString(), anyList(), anyBoolean(), any(String[].class)))
                .thenAnswer(invocation -> {
                    Object[] allArgs = invocation.getArguments();
                    for (int i = 4; i < allArgs.length; i++) {
                        capturedArgs.add((String) allArgs[i]);
                    }
                    return pao;
                });

        TestContext context = TestContextFactory.newInstance().getObject();
        CamelRunIntegrationAction action = builder()
                .integration("test-no-port", "from('timer:tick').log('hello')")
                .autoRemove(false)
                .waitForRunningState(false)
                .build();

        synchronized (CAMEL_CLI_VERSION_LOCK) {
            action.execute(context);
            assertTrue(capturedArgs.stream().noneMatch(a -> a.startsWith("--port")),
                    "Expected no --port arg: " + capturedArgs);
        }
    }

    @Test
    public void shouldSetPortVariablesForExplicitPort() throws Exception {
        ProcessAndOutput pao = runningProcess("sleep 30");
        whenCamelCliRuns(pao);

        TestContext context = TestContextFactory.newInstance().getObject();
        CamelRunIntegrationAction action = builder()
                .integration("test-port", "from('timer:tick').log('hello')")
                .port(9090)
                .autoRemove(false)
                .waitForRunningState(false)
                .build();

        synchronized (CAMEL_CLI_VERSION_LOCK) {
            action.execute(context);
            assertEquals("9090", context.getVariable("test-port.port"));
            assertEquals("http://localhost:9090", context.getVariable("test-port.url"));
        }
    }

    @Test
    public void shouldSetPortVariablesFromArgs() throws Exception {
        ProcessAndOutput pao = runningProcess("sleep 30");
        whenCamelCliRuns(pao);

        TestContext context = TestContextFactory.newInstance().getObject();
        CamelRunIntegrationAction action = builder()
                .integration("test-port", "from('timer:tick').log('hello')")
                .withArg("--port=8080")
                .autoRemove(false)
                .waitForRunningState(false)
                .build();

        synchronized (CAMEL_CLI_VERSION_LOCK) {
            action.execute(context);
            assertEquals("8080", context.getVariable("test-port.port"));
            assertEquals("http://localhost:8080", context.getVariable("test-port.url"));
        }
    }

    @Test
    public void shouldResolvePortFromArgsWithPortZero() throws Exception {
        ProcessAndOutput pao = runningProcess("sleep 30");
        whenCamelCliRuns(pao);
        when(camelCli.getPlatformHttpServer("test-port")).thenReturn("http://0.0.0.0:57381");

        TestContext context = TestContextFactory.newInstance().getObject();
        CamelRunIntegrationAction action = builder()
                .integration("test-port", "from('timer:tick').log('hello')")
                .withArg("--port=0")
                .autoRemove(false)
                .waitForRunningState(false)
                .build();

        synchronized (CAMEL_CLI_VERSION_LOCK) {
            action.execute(context);
            assertEquals("57381", context.getVariable("test-port.port"));
            assertEquals("http://localhost:57381", context.getVariable("test-port.url"));
        }
    }

    @Test
    public void shouldResolveDslPortZeroViaPlatformHttpServer() throws Exception {
        ProcessAndOutput pao = runningProcess("sleep 30");
        whenCamelCliRuns(pao);
        when(camelCli.getPlatformHttpServer("test-port")).thenReturn("http://0.0.0.0:43210");

        TestContext context = TestContextFactory.newInstance().getObject();
        CamelRunIntegrationAction action = builder()
                .integration("test-port", "from('timer:tick').log('hello')")
                .port(0)
                .autoRemove(false)
                .waitForRunningState(false)
                .build();

        synchronized (CAMEL_CLI_VERSION_LOCK) {
            action.execute(context);
            assertEquals("43210", context.getVariable("test-port.port"));
            assertEquals("http://localhost:43210", context.getVariable("test-port.url"));
        }
    }

    @Test
    public void shouldNotSetPortVariablesWhenPortNotConfigured() throws Exception {
        ProcessAndOutput pao = runningProcess("sleep 30");
        whenCamelCliRuns(pao);

        TestContext context = TestContextFactory.newInstance().getObject();
        CamelRunIntegrationAction action = builder()
                .integration("test-no-port", "from('timer:tick').log('hello')")
                .autoRemove(false)
                .waitForRunningState(false)
                .build();

        synchronized (CAMEL_CLI_VERSION_LOCK) {
            action.execute(context);
            assertFalse(context.getVariables().containsKey("test-no-port.port"));
            assertFalse(context.getVariables().containsKey("test-no-port.url"));
        }
    }

    @Test
    public void shouldExtractPortFromArgs() {
        assertEquals(8080, CamelRunIntegrationAction.extractPortFromArgs(List.of("--name=test", "--port=8080")));
        assertEquals(0, CamelRunIntegrationAction.extractPortFromArgs(List.of("--port=0")));
        assertNull(CamelRunIntegrationAction.extractPortFromArgs(List.of("--name=test")));
        assertNull(CamelRunIntegrationAction.extractPortFromArgs(List.of()));
    }

    @Test
    public void shouldNotSkipPluginsByDefault() {
        CamelRunIntegrationAction action = builder()
                .integration("test", "from('timer:tick').log('hello')")
                .build();

        assertEquals(false, getField(action, "skipPlugins"));
    }

    @Test
    public void shouldEnableSkipPlugins() {
        CamelRunIntegrationAction action = builder()
                .integration("test", "from('timer:tick').log('hello')")
                .skipPlugins(true)
                .build();

        assertEquals(true, getField(action, "skipPlugins"));
    }

    @Test
    public void shouldAutoSetComponentPropertiesFromInfraServiceVariables() throws IOException {
        CamelRunIntegrationAction action = builder()
                .integration("test", "from(\"kafka:topic\").to(\"log:info\")")
                .build();

        TestContext context = TestContextFactory.newInstance().getObject();
        context.setVariable("CITRUS_CAMEL_INFRA_KAFKA_BOOTSTRAP_SERVERS", "localhost:9092");

        Map<String, String> systemProperties = new HashMap<>();
        action.autoSetComponentProperties(context, systemProperties, createTempDirectory("citrus-camel-run"));

        assertEquals("localhost:9092", systemProperties.get("camel.component.kafka.brokers"));
    }

    @Test
    public void shouldDeriveNameWithoutCamelSuffixForCamelYamlFile() throws Exception {
        CamelCli camelCli = mock(CamelCli.class);
        ProcessAndOutput pao = mock(ProcessAndOutput.class);
        Process process = mock(Process.class);
        when(process.isAlive()).thenReturn(true);
        when(pao.getProcess()).thenReturn(process);
        when(pao.getProcessId()).thenReturn(12345L);
        when(camelCli.run(eq("kafka-orders"), eq("kafka-orders.camel.yaml"), anyList(), anyBoolean(), any(String[].class)))
                .thenReturn(pao);

        TestContext context = TestContextFactory.newInstance().getObject();
        context.getReferenceResolver().bind("camelCli", camelCli);

        builder().withReferenceResolver(context.getReferenceResolver())
                .integration(Resources.fromClasspath("org/citrusframework/camel/actions/kafka-orders.camel.yaml"))
                .autoSetProperties(false)
                .waitForRunningState(false)
                .build()
                .execute(context);

        assertEquals(12345L, context.getVariable("kafka-orders:pid", Long.class));
        assertEquals("kafka-orders", getField(builder().withReferenceResolver(referenceResolver)
                .integration(Resources.fromClasspath("org/citrusframework/camel/actions/kafka-orders.camel.yaml"))
                .build(), "integrationName"));
    }

    @Test
    public void shouldKeepExplicitIntegrationNameForCamelYamlFile() {
        CamelRunIntegrationAction action = builder()
                .integrationName("my-orders")
                .integration(Resources.fromClasspath("org/citrusframework/camel/actions/kafka-orders.camel.yaml"))
                .build();

        assertEquals("my-orders", action.getIntegrationName());
    }

    private void whenCamelCliRuns(ProcessAndOutput pao) {
        when(camelCli.run(anyString(), anyString(), anyList(), anyBoolean(), any(String[].class))).thenReturn(pao);
    }

    private ProcessAndOutput exitedProcess(String script) throws Exception {
        ProcessAndOutput pao = new ProcessAndOutput(startProcess(script));
        pao.waitFor();
        return pao;
    }

    private ProcessAndOutput runningProcess(String script) throws Exception {
        return new ProcessAndOutput(startProcess(script));
    }

    private Process startProcess(String script) throws Exception {
        Process process = new ProcessBuilder("sh", "-c", script).start();
        processes.add(process);
        return process;
    }

    private CamelRunIntegrationAction.Builder builder() {
        return new CamelRunIntegrationAction.Builder().withReferenceResolver(referenceResolver);
    }

    /**
     * The builder under test must not create a real Camel CLI, which would start JBang.
     */
    private ReferenceResolver referenceResolverWithMockedCli() {
        ReferenceResolver referenceResolver = new SimpleReferenceResolver();
        referenceResolver.bind("camelCli", camelCli);
        return referenceResolver;
    }
}
