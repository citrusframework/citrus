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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.citrusframework.camel.cli.CamelCli;
import org.citrusframework.context.TestContext;
import org.citrusframework.context.TestContextFactory;
import org.citrusframework.jbang.ProcessAndOutput;
import org.citrusframework.spi.ReferenceResolver;
import org.citrusframework.spi.SimpleReferenceResolver;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.springframework.test.util.ReflectionTestUtils.getField;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CamelStopIntegrationActionTest {

    private final CamelCli camelCli = mock(CamelCli.class);

    private final ReferenceResolver referenceResolver = referenceResolverWithMockedCli();

    private final List<Process> processes = new ArrayList<>();

    @AfterEach
    void destroyProcesses() throws Exception {
        for (Process process : processes) {
            process.destroy();
            if (!process.waitFor(10, TimeUnit.SECONDS)) {
                process.destroyForcibly();
            }
        }
        processes.clear();
    }

    @Test
    void shouldMarkIntegrationStoppedByTest() throws Exception {
        ProcessAndOutput pao = exitedProcess("exit 0");
        CamelIntegrationResource resource = new CamelIntegrationResource("broken", pao);

        TestContext context = contextWithResource(resource, pao);

        stopAction("broken").execute(context);

        assertThat(resource.getStatus()).isEqualTo("stopped by the test");
    }

    @Test
    void shouldNotMarkOtherIntegrationsStopped() throws Exception {
        ProcessAndOutput stoppedPao = exitedProcess("exit 0");
        ProcessAndOutput otherPao = exitedProcess("exit 0");
        CamelIntegrationResource stopped = new CamelIntegrationResource("broken", stoppedPao);
        CamelIntegrationResource other = new CamelIntegrationResource("other", otherPao);

        TestContext context = contextWithResource(stopped, stoppedPao);
        context.setVariable("other" + CamelIntegrationResource.CONTEXT_VARIABLE_SUFFIX, other);
        context.setVariable("other:" + CamelRunTestVariables.PID.suffix(), otherPao.getProcessId());

        stopAction("broken").execute(context);

        assertThat(stopped.getStatus()).isEqualTo("stopped by the test");
        assertThat(other.getStatus()).isEqualTo("exited with code 0");
    }

    @Test
    void shouldMarkAllIntegrationsStoppedByTest() throws Exception {
        ProcessAndOutput firstPao = exitedProcess("exit 0");
        ProcessAndOutput secondPao = exitedProcess("exit 0");
        CamelIntegrationResource first = new CamelIntegrationResource("first", firstPao);
        CamelIntegrationResource second = new CamelIntegrationResource("second", secondPao);

        TestContext context = contextWithResource(first, firstPao);
        context.setVariable("second" + CamelIntegrationResource.CONTEXT_VARIABLE_SUFFIX, second);
        context.setVariable("second:" + CamelRunTestVariables.PID.suffix(), secondPao.getProcessId());

        stopAction("*").execute(context);

        assertThat(first.getStatus()).isEqualTo("stopped by the test");
        assertThat(second.getStatus()).isEqualTo("stopped by the test");
    }

    @ParameterizedTest
    @ValueSource(strings = {"kafka-orders", "kafka-orders.camel", "kafka-orders.camel.yaml"})
    void shouldStopLegacyIntegrationName(String name) {
        when(camelCli.getAll()).thenReturn(List.of(
                Map.of("name", "kafka-orders", "pid", "12345")));

        TestContext context = TestContextFactory.newInstance().getObject();
        context.getReferenceResolver().bind("camelCli", camelCli);

        stopAction(name).execute(context);

        verify(camelCli).stop(12345L);
    }

    @Test
    void shouldNotFailWhenIntegrationNotFound() {
        when(camelCli.getAll()).thenReturn(List.of());

        TestContext context = TestContextFactory.newInstance().getObject();
        context.getReferenceResolver().bind("camelCli", camelCli);

        stopAction("kafka-orders.camel").execute(context);

        verify(camelCli, never()).stop(anyLong());
    }

    private TestContext contextWithResource(CamelIntegrationResource resource, ProcessAndOutput pao) {
        TestContext context = TestContextFactory.newInstance().getObject();
        context.setVariable(resource.getName() + CamelIntegrationResource.CONTEXT_VARIABLE_SUFFIX, resource);
        context.setVariable("%s:%s".formatted(resource.getName(), CamelRunTestVariables.PID.suffix()), pao.getProcessId());
        return context;
    }

    private CamelStopIntegrationAction stopAction(String name) {
        return new CamelStopIntegrationAction.Builder()
                .integration(name)
                .waitForStoppedState(false)
                .withReferenceResolver(referenceResolver)
                .build();
    }

    private ProcessAndOutput exitedProcess(String script) throws Exception {
        Process process = new ProcessBuilder("sh", "-c", script).start();
        processes.add(process);
        ProcessAndOutput pao = new ProcessAndOutput(process);
        pao.waitFor();
        return pao;
    }

    /**
     * The builder under test must not create a real Camel CLI, which would start JBang.
     */
    private ReferenceResolver referenceResolverWithMockedCli() {
        ReferenceResolver referenceResolver = new SimpleReferenceResolver();
        referenceResolver.bind("camelCli", camelCli);
        return referenceResolver;
    }

    @ParameterizedTest
    @ValueSource(strings = {"kafka-orders.camel", "kafka-orders.camel.yaml"})
    public void shouldUnwatchCanonicalNameWhenStoppingLegacyName(String name) {
        CamelCli camelCli = mock(CamelCli.class);
        CamelIntegrationExitWatcher watcher = new CamelIntegrationExitWatcher();
        Process process = mock(Process.class);
        ProcessHandle handle = mock(ProcessHandle.class);
        when(process.toHandle()).thenReturn(handle);
        when(handle.onExit()).thenReturn(new CompletableFuture<>());
        ProcessAndOutput pao = mock(ProcessAndOutput.class);
        when(pao.getProcess()).thenReturn(process);

        TestContext context = TestContextFactory.newInstance().getObject();
        context.getReferenceResolver().bind("camelCli", camelCli);
        context.setVariable(CamelIntegrationExitWatcher.CONTEXT_VARIABLE, watcher);
        context.setVariable("kafka-orders:pid", 12345L);
        watcher.watch("kafka-orders", pao, context);

        new CamelStopIntegrationAction.Builder()
                .integration(name)
                .waitForStoppedState(false)
                .withReferenceResolver(context.getReferenceResolver())
                .build()
                .execute(context);

        Map<?, ?> watched = (Map<?, ?>) getField(watcher, "watched");
        assertTrue(watched.isEmpty(), "Watcher for canonical integration name should be removed");
        verify(camelCli).stop(12345L);
    }

    @Test
    public void shouldPreferExactNameMatchOverNormalizedMatch() {
        CamelCli camelCli = mock(CamelCli.class);
        when(camelCli.getAll()).thenReturn(List.of(
                Map.of("name", "kafka-orders", "pid", "11111"),
                Map.of("name", "kafka-orders.camel", "pid", "22222")));

        TestContext context = TestContextFactory.newInstance().getObject();
        context.getReferenceResolver().bind("camelCli", camelCli);

        new CamelStopIntegrationAction.Builder()
                .integration("kafka-orders.camel")
                .waitForStoppedState(false)
                .withReferenceResolver(context.getReferenceResolver())
                .build()
                .execute(context);

        verify(camelCli).stop(22222L);
    }

    @Test
    public void shouldNotStopDifferentIntegrationWithCamelInMiddle() {
        CamelCli camelCli = mock(CamelCli.class);
        when(camelCli.getAll()).thenReturn(List.of(Map.of("name", "com.camel.billing", "pid", "22222")));

        TestContext context = TestContextFactory.newInstance().getObject();
        context.getReferenceResolver().bind("camelCli", camelCli);

        new CamelStopIntegrationAction.Builder()
                .integration("com.camel.orders")
                .waitForStoppedState(false)
                .withReferenceResolver(context.getReferenceResolver())
                .build()
                .execute(context);

        verify(camelCli, never()).stop(anyLong());
    }
}
