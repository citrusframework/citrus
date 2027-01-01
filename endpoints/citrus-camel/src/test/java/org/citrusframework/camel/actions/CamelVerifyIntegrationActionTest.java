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

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.citrusframework.camel.UnitTestSupport;
import org.citrusframework.camel.cli.CamelCli;
import org.citrusframework.exceptions.ActionTimeoutException;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.jbang.ProcessAndOutput;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class CamelVerifyIntegrationActionTest extends UnitTestSupport {

    @Mock
    private ProcessAndOutput pao;

    @Mock
    private Process process;

    @BeforeEach
    public void setUp() {
        lenient().when(pao.getProcess()).thenReturn(process);
    }

    /**
     * Stubs the "ps" command of the Camel CLI. The Json output is disabled when empty so the
     * CLI falls back to the ascii table output. No real Camel CLI is started.
     */
    private static CamelCli camelCli(String jsonOutput, String tableOutput) {
        CamelCli camelCli = mock(CamelCli.class, CALLS_REAL_METHODS);
        lenient().doReturn(jsonOutput).when(camelCli).ps("--json");
        lenient().doReturn(tableOutput).when(camelCli).ps();
        return camelCli;
    }

    static Stream<String> commandOutputProvider() {
        return Stream.of(
            """
             PID   NAME      READY  STATUS   AGE  TOTAL  FAIL  INFLIGHT
            12345  my-route   1/1   Running  10s      0     0         0
            """,
            """
            some unexpected log output
             PID   NAME      READY  STATUS   AGE  TOTAL  FAIL  INFLIGHT
            12345  my-route   1/1   Running  10s      0     0         0
            """,
            """
             PID   NAME         READY  STATUS   AGE  TOTAL  FAIL  INFLIGHT
            11111  other-route   1/1   Running  10s      0     0         0
            12345  my-route      1/1   Running  10s      0     0         0
            """,
            """
             PID   NAME         READY  STATUS   AGE  TOTAL  FAIL  INFLIGHT
            11111  other-route   1/1   Running  10s      0     0         0
            99999  my-route      1/1   Running  10s      0     0         0
            """
        );
    }

    @ParameterizedTest
    @MethodSource("commandOutputProvider")
    public void shouldParseOutputAndVerifyRunningStatus(String output) {
        lenient().when(process.isAlive()).thenReturn(true);
        lenient().when(process.exitValue()).thenReturn(0);

        lenient().when(pao.getOutput()).thenReturn(output);

        context.getReferenceResolver().bind("camelCli", camelCli("", output));

        context.setVariable("my-route:pid", 12345);

        CamelVerifyIntegrationAction action = new CamelVerifyIntegrationAction.Builder()
                .integration("my-route")
                .maxAttempts(5)
                .delayBetweenAttempts(100)
                .withReferenceResolver(context.getReferenceResolver())
                .build();

        action.execute(context);
    }

    static Stream<String> commandJsonOutputProvider() {
        return Stream.of(
            """
            [{"pid":12345,"name":"my-route","ready":"1/1","status":"Running","age":"25s","total":0,"fail":0,"inflight":0}]
            """,
            """
            some unexpected log output
            [{"pid":12345,"name":"my-route","ready":"1/1","status":"Running","age":"25s","total":0,"fail":0,"inflight":0}]
            """,
            """
            [{"pid":11111,"name":"other-route","ready":"1/1","status":"Running","age":"25s","total":0,"fail":0,"inflight":0},{"pid":12345,"name":"my-route","ready":"1/1","status":"Running","age":"25s","total":0,"fail":0,"inflight":0}]
            """,
            """
            [{"pid":11111,"name":"other-route","ready":"1/1","status":"Running","age":"25s","total":0,"fail":0,"inflight":0},{"pid":99999,"name":"my-route","ready":"1/1","status":"Running","age":"25s","total":0,"fail":0,"inflight":0}]
            """
        );
    }

    @ParameterizedTest
    @MethodSource("commandJsonOutputProvider")
    public void shouldVerifyRunningStatus(String output) {
        lenient().when(process.isAlive()).thenReturn(true);
        lenient().when(process.exitValue()).thenReturn(0);

        lenient().when(pao.getOutput()).thenReturn(output);

        context.getReferenceResolver().bind("camelCli", camelCli(output, ""));

        context.setVariable("my-route:pid", 12345);

        CamelVerifyIntegrationAction action = new CamelVerifyIntegrationAction.Builder()
                .integration("my-route")
                .maxAttempts(5)
                .delayBetweenAttempts(100)
                .withReferenceResolver(context.getReferenceResolver())
                .build();

        action.execute(context);
    }

    @ParameterizedTest
    @MethodSource("commandOutputProvider")
    public void shouldVerifyExternallyStartedIntegrationFromAsciiTable(String output) {
        context.getReferenceResolver().bind("camelCli", camelCli("", output));

        CamelVerifyIntegrationAction action = new CamelVerifyIntegrationAction.Builder()
                .integration("my-route")
                .maxAttempts(5)
                .delayBetweenAttempts(100)
                .withReferenceResolver(context.getReferenceResolver())
                .build();

        action.execute(context);
    }

    @ParameterizedTest
    @MethodSource("commandJsonOutputProvider")
    public void shouldVerifyExternallyStartedIntegrationFromJson(String output) {
        context.getReferenceResolver().bind("camelCli", camelCli(output, ""));

        CamelVerifyIntegrationAction action = new CamelVerifyIntegrationAction.Builder()
                .integration("my-route")
                .maxAttempts(5)
                .delayBetweenAttempts(100)
                .withReferenceResolver(context.getReferenceResolver())
                .build();

        action.execute(context);
    }

    static Stream<String> notFoundOutputProvider() {
        return Stream.of(
            "",
            "Something completely different",
            """
             PID   NAME   READY  STATUS   AGE  TOTAL  FAIL  INFLIGHT
            """,
            """
             PID   NAME         READY  STATUS   AGE  TOTAL  FAIL  INFLIGHT
            11111  other-route   1/1   Running  10s      0     0         0
            """
        );
    }

    @ParameterizedTest
    @MethodSource("notFoundOutputProvider")
    public void shouldFailWhenExternalIntegrationNotFound(String output) {
        context.getReferenceResolver().bind("camelCli", camelCli("", output));

        CamelVerifyIntegrationAction action = new CamelVerifyIntegrationAction.Builder()
                .integration("my-route")
                .maxAttempts(5)
                .delayBetweenAttempts(100)
                .withReferenceResolver(context.getReferenceResolver())
                .build();

        assertThrows(CitrusRuntimeException.class, () -> action.execute(context));
    }

    static Stream<String> wrongStatusOutputProvider() {
        return Stream.of(
            """
             PID   NAME      READY  STATUS   AGE  TOTAL  FAIL  INFLIGHT
            12345  my-route   0/1   Pending  10s      0     0         0
            """
        );
    }

    @ParameterizedTest
    @MethodSource("wrongStatusOutputProvider")
    public void shouldTimeoutWhenExternalIntegrationInWrongStatus(String output) {
        context.getReferenceResolver().bind("camelCli", camelCli("", output));

        CamelVerifyIntegrationAction action = new CamelVerifyIntegrationAction.Builder()
                .integration("my-route")
                .maxAttempts(5)
                .delayBetweenAttempts(100)
                .withReferenceResolver(context.getReferenceResolver())
                .build();

        ActionTimeoutException timeout = assertThrows(ActionTimeoutException.class, () -> action.execute(context));
        assertEquals("Action timeout after 500 milliseconds. Failed to verify Camel integration 'my-route' - " +
                "is not in state 'Running' after 5 attempts", timeout.getMessage());
    }

    static Stream<String> notFoundJsonOutputProvider() {
        return Stream.of(
            "",
            "Something completely different",
            """
            []
            """,
            """
            [{"pid":11111,"name":"other-route","ready":"1/1","status":"Running","age":"25s","total":0,"fail":0,"inflight":0}]
            """
        );
    }

    @ParameterizedTest
    @MethodSource("notFoundJsonOutputProvider")
    public void shouldFailWhenExternalIntegrationNotFoundJson(String output) {
        context.getReferenceResolver().bind("camelCli", camelCli(output, ""));

        CamelVerifyIntegrationAction action = new CamelVerifyIntegrationAction.Builder()
                .integration("my-route")
                .maxAttempts(5)
                .delayBetweenAttempts(100)
                .withReferenceResolver(context.getReferenceResolver())
                .build();

        assertThrows(CitrusRuntimeException.class, () -> action.execute(context));
    }

    static Stream<String> wrongStatusJsonOutputProvider() {
        return Stream.of(
            """
            [{"pid":12345,"name":"my-route","ready":"0/1","status":"Pending","age":"25s","total":0,"fail":0,"inflight":0}]
            """
        );
    }

    @ParameterizedTest
    @MethodSource("wrongStatusJsonOutputProvider")
    public void shouldTimeoutWhenExternalIntegrationInWrongStatusJson(String output) {
        context.getReferenceResolver().bind("camelCli", camelCli(output, ""));

        CamelVerifyIntegrationAction action = new CamelVerifyIntegrationAction.Builder()
                .integration("my-route")
                .maxAttempts(5)
                .delayBetweenAttempts(100)
                .withReferenceResolver(context.getReferenceResolver())
                .build();

        assertThrows(ActionTimeoutException.class, () -> action.execute(context));
    }

    static Stream<String> failedOutputProvider() {
        return Stream.of(
            "",
            "Something completely different",
            """
             PID   NAME   READY  STATUS   AGE  TOTAL  FAIL  INFLIGHT
            """,
            """
             PID   NAME         READY  STATUS   AGE  TOTAL  FAIL  INFLIGHT
            11111  other-route   1/1   Running  10s      0     0         0
            """,
            """
             PID   NAME      READY  STATUS   AGE  TOTAL  FAIL  INFLIGHT
            12345  my-route   0/1   Pending  10s      0     0         0
            """
        );
    }

    @ParameterizedTest
    @MethodSource("failedOutputProvider")
    public void shouldParseOutputAndFailVerification(String output) {
        lenient().when(process.isAlive()).thenReturn(true);
        lenient().when(process.exitValue()).thenReturn(0);

        lenient().when(pao.getOutput()).thenReturn(output);

        context.getReferenceResolver().bind("camelCli", camelCli("", output));

        context.setVariable("my-route:pid", 12345);

        CamelVerifyIntegrationAction action = new CamelVerifyIntegrationAction.Builder()
                .integration("my-route")
                .maxAttempts(5)
                .delayBetweenAttempts(100)
                .withReferenceResolver(context.getReferenceResolver())
                .build();

        assertThrows(ActionTimeoutException.class, () -> action.execute(context));
    }

    static Stream<String> failedJsonOutputProvider() {
        return Stream.of(
            "",
            "Something completely different",
            """
            []
            """,
            """
            [{"pid":11111,"name":"other-route","ready":"1/1","status":"Running","age":"25s","total":0,"fail":0,"inflight":0}]
            """,
            """
            [{"pid":12345,"name":"my-route","ready":"0/1","status":"Pending","age":"25s","total":0,"fail":0,"inflight":0}]
            """
        );
    }

    @ParameterizedTest
    @MethodSource("failedJsonOutputProvider")
    public void shouldFailVerification(String output) {
        lenient().when(process.isAlive()).thenReturn(true);
        lenient().when(process.exitValue()).thenReturn(0);

        lenient().when(pao.getOutput()).thenReturn(output);

        context.getReferenceResolver().bind("camelCli", camelCli(output, ""));

        context.setVariable("my-route:pid", 12345);

        CamelVerifyIntegrationAction action = new CamelVerifyIntegrationAction.Builder()
                .integration("my-route")
                .maxAttempts(5)
                .delayBetweenAttempts(100)
                .withReferenceResolver(context.getReferenceResolver())
                .build();

        assertThrows(ActionTimeoutException.class, () -> action.execute(context));
    }

    @Test
    public void shouldListRunningIntegrationsInNotFoundMessage() {
        context.getReferenceResolver().bind("camelCli", camelCli(
                """
                [{"pid":11111,"name":"kafka-orders","ready":"1/1","status":"Running","age":"25s","total":0,"fail":0,"inflight":0},{"pid":22222,"name":"other-route","ready":"1/1","status":"Running","age":"25s","total":0,"fail":0,"inflight":0}]
                """, ""));

        CamelVerifyIntegrationAction action = new CamelVerifyIntegrationAction.Builder()
                .integration("wrong-name")
                .maxAttempts(1)
                .delayBetweenAttempts(10)
                .withReferenceResolver(context.getReferenceResolver())
                .build();

        CitrusRuntimeException exception = assertThrows(CitrusRuntimeException.class, () -> action.execute(context));
        assertEquals("Camel integration 'wrong-name' not found - running integrations: kafka-orders, other-route",
                exception.getMessage());
    }

    @Test
    public void shouldReportNoRunningIntegrationsInNotFoundMessage() {
        context.getReferenceResolver().bind("camelCli", camelCli("[]", ""));

        CamelVerifyIntegrationAction action = new CamelVerifyIntegrationAction.Builder()
                .integration("kafka-orders")
                .maxAttempts(1)
                .delayBetweenAttempts(10)
                .withReferenceResolver(context.getReferenceResolver())
                .build();

        CitrusRuntimeException exception = assertThrows(CitrusRuntimeException.class, () -> action.execute(context));
        assertEquals("Camel integration 'kafka-orders' not found - no running integrations",
                exception.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"kafka-orders.camel", "kafka-orders.camel.yaml"})
    public void shouldVerifyLegacyIntegrationName(String legacyName) {
        lenient().when(process.isAlive()).thenReturn(true);
        lenient().when(process.exitValue()).thenReturn(0);
        lenient().when(pao.getOutput()).thenReturn("");
        context.getReferenceResolver().bind("camelCli", camelCli(
                """
                [{"pid":12345,"name":"kafka-orders","ready":"1/1","status":"Running","age":"25s","total":0,"fail":0,"inflight":0}]
                """, ""));

        CamelVerifyIntegrationAction action = new CamelVerifyIntegrationAction.Builder()
                .integration(legacyName)
                .maxAttempts(1)
                .delayBetweenAttempts(10)
                .withReferenceResolver(context.getReferenceResolver())
                .build();

        action.execute(context);
    }

    @Test
    public void shouldPreferExactNameMatchOverNormalizedMatch() {
        lenient().when(process.isAlive()).thenReturn(true);
        lenient().when(process.exitValue()).thenReturn(0);
        lenient().when(pao.getOutput()).thenReturn("");
        CamelCli camelCli = camelCli(
                """
                [{"pid":11111,"name":"kafka-orders","ready":"0/1","status":"Pending","age":"25s","total":0,"fail":0,"inflight":0},{"pid":22222,"name":"kafka-orders.camel","ready":"1/1","status":"Running","age":"25s","total":0,"fail":0,"inflight":0}]
                """, "");
        context.getReferenceResolver().bind("camelCli", camelCli);

        CamelVerifyIntegrationAction action = new CamelVerifyIntegrationAction.Builder()
                .integration("kafka-orders.camel")
                .maxAttempts(1)
                .delayBetweenAttempts(10)
                .withReferenceResolver(context.getReferenceResolver())
                .build();

        action.execute(context);
    }

    @ParameterizedTest
    @ValueSource(strings = {"kafka-orders.camel", "kafka-orders.camel.yaml"})
    public void shouldVerifyLegacyNameWithLogMessageFromRunContext(String name) {
        lenient().when(process.isAlive()).thenReturn(true);
        lenient().when(pao.getOutput()).thenReturn("Hello from Camel");
        CamelCli camelCli = mock(CamelCli.class);
        lenient().when(camelCli.get(12345L)).thenReturn(Map.of("status", "Running"));
        lenient().when(camelCli.log("kafka-orders")).thenReturn(pao);

        context.getReferenceResolver().bind("camelCli", camelCli);
        context.setVariable("kafka-orders:pid", 12345L);

        new CamelVerifyIntegrationAction.Builder()
                .integration(name)
                .waitForLogMessage("Hello from Camel")
                .maxAttempts(1)
                .delayBetweenAttempts(10)
                .withReferenceResolver(context.getReferenceResolver())
                .build()
                .execute(context);

        verify(camelCli).log("kafka-orders");
    }

    @Test
    public void shouldNotPassIsStoppedVerificationWhenExactNameIsRunning() {
        CamelCli camelCli = mock(CamelCli.class);
        lenient().when(camelCli.getAll()).thenReturn(List.of(Map.of("name", "orders.camel", "pid", "12345")));
        lenient().when(camelCli.get(12345L)).thenReturn(Map.of("status", "Starting"));
        lenient().when(camelCli.get("orders.camel")).thenReturn(Map.of("status", "Running"));
        lenient().when(camelCli.get("orders")).thenReturn(Map.of());
        lenient().when(camelCli.ps()).thenReturn("");

        context.getReferenceResolver().bind("camelCli", camelCli);

        CamelVerifyIntegrationAction action = new CamelVerifyIntegrationAction.Builder()
                .integration("orders.camel")
                .isStopped()
                .maxAttempts(1)
                .delayBetweenAttempts(10)
                .withReferenceResolver(context.getReferenceResolver())
                .build();

        assertThrows(ActionTimeoutException.class, () -> action.execute(context));
    }

    @Test
    public void shouldNotMatchDifferentIntegrationWithCamelInMiddle() {
        CamelCli camelCli = mock(CamelCli.class);
        when(camelCli.getAll()).thenReturn(List.of(Map.of("name", "com.camel.billing", "pid", "22222")));

        context.getReferenceResolver().bind("camelCli", camelCli);

        CamelVerifyIntegrationAction action = new CamelVerifyIntegrationAction.Builder()
                .integration("com.camel.orders")
                .maxAttempts(1)
                .delayBetweenAttempts(10)
                .withReferenceResolver(context.getReferenceResolver())
                .build();

        CitrusRuntimeException exception = assertThrows(CitrusRuntimeException.class, () -> action.execute(context));
        assertTrue(exception.getMessage().contains("not found"), exception.getMessage());
    }

    @Test
    public void shouldKeepCanonicalMatchedNameOnRetryForLegacyIntegrationName() {
        CamelCli camelCli = mock(CamelCli.class);
        lenient().when(camelCli.getAll()).thenReturn(List.of(Map.of("name", "kafka-orders", "pid", "12345")));
        lenient().when(camelCli.get(12345L)).thenReturn(Map.of("status", "Pending"));
        lenient().when(camelCli.get("kafka-orders"))
                .thenReturn(Map.of("status", "Pending"), Map.of("status", "Running"));
        lenient().when(camelCli.get("kafka-orders.camel")).thenReturn(Map.of());
        lenient().when(camelCli.ps()).thenReturn("");

        context.getReferenceResolver().bind("camelCli", camelCli);

        new CamelVerifyIntegrationAction.Builder()
                .integration("kafka-orders.camel")
                .maxAttempts(2)
                .delayBetweenAttempts(1)
                .withReferenceResolver(context.getReferenceResolver())
                .build()
                .execute(context);
    }

    @Test
    public void shouldStoreCanonicalPidKeyWhenLegacyNameMatchesRunningIntegration() {
        CamelCli camelCli = mock(CamelCli.class);
        lenient().when(camelCli.getAll()).thenReturn(List.of(Map.of("name", "kafka-orders", "pid", "12345")));
        lenient().when(camelCli.get(12345L)).thenReturn(Map.of("status", "Running"));

        context.getReferenceResolver().bind("camelCli", camelCli);

        new CamelVerifyIntegrationAction.Builder()
                .integration("kafka-orders.camel")
                .maxAttempts(1)
                .delayBetweenAttempts(10)
                .withReferenceResolver(context.getReferenceResolver())
                .build()
                .execute(context);

        assertEquals(12345L, context.getVariable("kafka-orders:pid", Long.class));
    }

}
