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

package org.citrusframework.camel.cli;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;
import org.apache.logging.log4j.core.layout.PatternLayout;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.jbang.ProcessAndOutput;
import org.citrusframework.jbang.ProcessLauncher;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class CamelCliTest {

    @Mock
    private ProcessLauncher launcher;

    @Mock
    private ProcessAndOutput pao;

    @Mock
    private Process process;

    @Test
    public void shouldSendMessage() {
        mockSendResult(0, "Reply received - Hello");

        Assertions.assertSame(pao, new CamelCli(launcher).send("my-route", "--body", "Hello"));
    }

    @Test
    public void shouldFailTransientOnSendTimeout() {
        mockSendResult(1, "Send timeout");

        CamelCliTransientException error = Assertions.assertThrows(CamelCliTransientException.class,
                () -> new CamelCli(launcher).send("my-route", "--body", "Hello"));
        Assertions.assertTrue(error.getMessage().contains("Send timeout"));
    }

    @Test
    public void shouldFailTransientWhenNoRunningIntegrationFound() {
        mockSendResult(1, "Name or pid my-route matches 0 running Camel integrations. Specify a name or PID that matches exactly one.");

        CamelCliTransientException error = Assertions.assertThrows(CamelCliTransientException.class,
                () -> new CamelCli(launcher).send("my-route", "--body", "Hello"));
        Assertions.assertTrue(error.getMessage().contains("no running Camel integration found"));
    }

    @Test
    public void shouldFailOnErrorExitCode() {
        mockSendResult(2, "Unknown option: '--foo'");

        CitrusRuntimeException error = Assertions.assertThrows(CitrusRuntimeException.class,
                () -> new CamelCli(launcher).send("my-route", "--foo"));
        Assertions.assertFalse(error instanceof CamelCliTransientException);
    }

    @Test
    public void shouldNotCacheVersionWhenCamelCliFailsToStart() {
        when(launcher.run("--version")).thenReturn(pao);
        when(pao.getProcess()).thenReturn(process);
        when(process.exitValue()).thenReturn(2, 0);
        when(pao.getOutput()).thenReturn("[jbang] [ERROR] No console and no graphical interface, we can't ask for feedback!",
                "camel version output");

        CamelCli camelCli = new CamelCli(launcher);

        Assertions.assertEquals("[jbang] [ERROR] No console and no graphical interface, we can't ask for feedback!",
                camelCli.version());
        Assertions.assertEquals("camel version output", camelCli.version());
    }

    @Test
    public void shouldRunVersionCommandSeriallyAcrossInstances() throws Exception {
        AtomicInteger running = new AtomicInteger();
        AtomicInteger maxRunning = new AtomicInteger();
        CountDownLatch bothStarted = new CountDownLatch(2);
        when(launcher.run("--version")).thenAnswer(invocation -> {
            maxRunning.accumulateAndGet(running.incrementAndGet(), Math::max);
            bothStarted.countDown();
            // gives a concurrent invocation the chance to overlap
            bothStarted.await(700, TimeUnit.MILLISECONDS);
            running.decrementAndGet();
            return pao;
        });
        when(pao.getProcess()).thenReturn(process);
        when(process.exitValue()).thenReturn(0);
        when(pao.getOutput()).thenReturn("camel version output");

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<?> first = executor.submit(() -> new CamelCli(launcher).version());
            Future<?> second = executor.submit(() -> new CamelCli(launcher).version());
            first.get(10, TimeUnit.SECONDS);
            second.get(10, TimeUnit.SECONDS);
        }

        Assertions.assertEquals(1, maxRunning.get());
    }

    @Test
    public void shouldStopIntegrationByPid() {
        mockStopResult(0);
        Assertions.assertDoesNotThrow(() -> new CamelCli(launcher).stop(42L));
    }

    @Test
    public void shouldTreatNotFoundExitCodeAsSuccess() {
        mockStopResult(3);
        Assertions.assertDoesNotThrow(() -> new CamelCli(launcher).stop(42L));
    }

    @Test
    public void shouldFailOnStopErrorExitCode() {
        mockStopResult(2);
        CitrusRuntimeException error = Assertions.assertThrows(CitrusRuntimeException.class,
                () -> new CamelCli(launcher).stop(42L));
        Assertions.assertTrue(error.getMessage().contains("exit code 2"));
    }

    @Test
    public void shouldStopAllIntegrations() {
        mockStopAllResult(0);
        Assertions.assertDoesNotThrow(() -> new CamelCli(launcher).stop());
    }

    @Test
    public void shouldTreatNotFoundExitCodeAsSuccessForStopAll() {
        mockStopAllResult(3);
        Assertions.assertDoesNotThrow(() -> new CamelCli(launcher).stop());
    }

    @Test
    public void shouldReportTimeoutExitCodeForStopByPid() {
        mockStopResult(124);
        CitrusRuntimeException error = Assertions.assertThrows(CitrusRuntimeException.class,
                () -> new CamelCli(launcher).stop(42L));
        Assertions.assertTrue(error.getMessage().contains("did not stop within the timeout"));
        Assertions.assertTrue(error.getMessage().contains("pid 42"));
    }

    @Test
    public void shouldReportTimeoutExitCodeForStopAll() {
        mockStopAllResult(124);
        CitrusRuntimeException error = Assertions.assertThrows(CitrusRuntimeException.class,
                () -> new CamelCli(launcher).stop());
        Assertions.assertTrue(error.getMessage().contains("did not stop within the timeout"));
    }

    @Test
    public void shouldReturnEmptyWithoutWarningWhenPsOutputIsBlank() {
        mockPsOutputs("", "");

        List<String> logs = captureCamelCliLogs(() ->
                Assertions.assertTrue(new CamelCli(launcher).getAll().isEmpty()));

        Assertions.assertFalse(logs.stream().anyMatch(log -> log.startsWith("WARN")),
                "Expected no warning for empty camel ps output, but got: " + logs);
    }

    @Test
    public void shouldReturnEmptyWithoutWarningWhenPsOutputIsNoRunningIntegrations() {
        mockPsOutputs("No running Camel integrations", "No running Camel integrations");

        List<String> logs = captureCamelCliLogs(() ->
                Assertions.assertTrue(new CamelCli(launcher).getAll().isEmpty()));

        Assertions.assertFalse(logs.stream().anyMatch(log -> log.startsWith("WARN")),
                "Expected no warning when no Camel integration is running, but got: " + logs);
    }

    @Test
    public void shouldReturnEmptyWithoutWarningWhenJsonOutputIsEmptyArrayWithDiagnostic() {
        mockPsOutputs("No running Camel integrations\n[]", "No running Camel integrations");

        List<String> logs = captureCamelCliLogs(() ->
                Assertions.assertTrue(new CamelCli(launcher).getAll().isEmpty()));

        Assertions.assertFalse(logs.stream().anyMatch(log -> log.startsWith("WARN")),
                "Expected no warning for empty camel ps --json output, but got: " + logs);
        verify(launcher, never()).run("ps");
    }

    @Test
    public void shouldReturnEmptyWithoutWarningWhenJsonEmptyArrayFollowsOtherOutput() {
        mockPsOutputs("Picked up JAVA_TOOL_OPTIONS: -Dfoo=bar\nNo running Camel integrations\n[]",
                "Picked up JAVA_TOOL_OPTIONS: -Dfoo=bar\nNo running Camel integrations");

        List<String> logs = captureCamelCliLogs(() ->
                Assertions.assertTrue(new CamelCli(launcher).getAll().isEmpty()));

        Assertions.assertFalse(logs.stream().anyMatch(log -> log.startsWith("WARN")),
                "Expected no warning for empty camel ps --json output after other output, but got: " + logs);
        verify(launcher, never()).run("ps");
    }

    @Test
    public void shouldParseTableWithBlankLineBeforeHeader() {
        mockPsOutputs("", "\nsome log\n\n PID NAME READY STATUS\n 12345 my-route 1/1 Running\n");

        List<Map<String, String>> integrations = new CamelCli(launcher).getAll();

        Assertions.assertEquals(1, integrations.size());
        Assertions.assertEquals("my-route", integrations.get(0).get("name"));
        Assertions.assertEquals("Running", integrations.get(0).get("status"));
    }

    @Test
    public void shouldParseTableWithBlankLineBetweenRows() {
        mockPsOutputs("", " PID NAME READY STATUS\n 11111 other-route 1/1 Running\n\n 12345 my-route 1/1 Running\n");

        List<Map<String, String>> integrations = new CamelCli(launcher).getAll();

        Assertions.assertEquals(2, integrations.size());
        Assertions.assertTrue(integrations.stream().anyMatch(properties -> "my-route".equals(properties.get("name"))));
        Assertions.assertTrue(integrations.stream().noneMatch(properties -> properties.get("name") == null || properties.get("name").isEmpty()));
    }

    @Test
    public void shouldParseJsonWithBlankLineBeforeArray() {
        mockPsOutputs("\n[{\"pid\":12345,\"name\":\"my-route\",\"ready\":\"1/1\",\"status\":\"Running\"}]", "");

        List<Map<String, String>> integrations = new CamelCli(launcher).getAll();

        Assertions.assertEquals(1, integrations.size());
        Assertions.assertEquals("my-route", integrations.get(0).get("name"));
        Assertions.assertEquals("Running", integrations.get(0).get("status"));
    }

    @Test
    public void shouldReturnEmptyWithoutWarningWhenPsOutputHasOnlyUnprintableCharacters() {
        mockPsOutputs("\u0001", "\u0001");

        List<String> logs = captureCamelCliLogs(() ->
                Assertions.assertTrue(new CamelCli(launcher).getAll().isEmpty()));

        Assertions.assertFalse(logs.stream().anyMatch(log -> log.startsWith("WARN")),
                "Expected no warning for effectively empty camel ps output, but got: " + logs);
    }

    @Test
    public void shouldWarnWhenPsOutputIsNotEmptyAndNotATable() {
        mockPsOutputs("unexpected output", "unexpected output");

        List<String> logs = captureCamelCliLogs(() ->
                Assertions.assertTrue(new CamelCli(launcher).getAll().isEmpty()));

        Assertions.assertTrue(logs.stream().anyMatch(log -> log.startsWith("WARN")
                        && log.contains("no proper Ascii table command output")),
                "Expected warning for non-table camel ps output, but got: " + logs);
    }

    private void mockPsOutputs(String jsonOutput, String plainOutput) {
        ProcessAndOutput jsonPao = mock(ProcessAndOutput.class);
        when(launcher.run("ps", "--json")).thenReturn(jsonPao);
        when(jsonPao.getOutput()).thenReturn(jsonOutput);

        ProcessAndOutput plainPao = mock(ProcessAndOutput.class);
        lenient().when(launcher.run("ps")).thenReturn(plainPao);
        lenient().when(plainPao.getOutput()).thenReturn(plainOutput);
    }

    private List<String> captureCamelCliLogs(Runnable action) {
        TestAppender appender = new TestAppender();
        Logger logger = (Logger) LogManager.getLogger(CamelCli.class);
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
            super("camel-cli-test", null, PatternLayout.createDefaultLayout(), false, Property.EMPTY_ARRAY);
        }

        @Override
        public void append(LogEvent event) {
            // only record logs from the test thread - the CamelCli logger is shared with parallel test classes
            if (event.getThreadId() == threadId) {
                messages.add(event.getLevel() + ": " + event.getMessage().getFormattedMessage());
            }
        }
    }

    private void mockStopResult(int exitCode) {
        when(launcher.run("stop", "42")).thenReturn(pao);
        when(pao.getProcess()).thenReturn(process);
        when(process.exitValue()).thenReturn(exitCode);
    }

    private void mockStopAllResult(int exitCode) {
        when(launcher.run("stop")).thenReturn(pao);
        when(pao.getProcess()).thenReturn(process);
        when(process.exitValue()).thenReturn(exitCode);
    }

    private void mockSendResult(int exitCode, String output) {
        when(launcher.run(eq("cmd"), anyList())).thenAnswer(invocation -> {
            List<String> args = invocation.getArgument(1);
            Assertions.assertEquals("send", args.get(0));
            return pao;
        });
        when(pao.getProcess()).thenReturn(process);
        when(process.exitValue()).thenReturn(exitCode);
        when(pao.getOutput()).thenReturn(output);
    }
}
