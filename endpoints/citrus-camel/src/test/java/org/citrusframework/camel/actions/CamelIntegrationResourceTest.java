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
import java.util.concurrent.TimeUnit;

import org.citrusframework.TestResource;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.jbang.ProcessAndOutput;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CamelIntegrationResourceTest {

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
    void reportsExitCodeAndLastErrorOfCrashedIntegration() throws Exception {
        CamelIntegrationResource resource = new CamelIntegrationResource("broken",
                exitedProcess("echo 'Caused by: java.lang.IllegalArgumentException: Unknown component: bogus'; exit 1"));

        assertThat(resource.getStatus()).isEqualTo("exited with code 1");
        assertThat(resource.getError()).isEqualTo("java.lang.IllegalArgumentException: Unknown component: bogus");
        assertThat(resource.getOutputTail(20)).contains("Unknown component: bogus");
        assertThat(resource.getKind()).isEqualTo(TestResource.Kind.INTEGRATION);
        assertThat(resource.getId()).isNotBlank();
        assertThat(resource.getName()).isEqualTo("broken");
        assertThat(resource.getOutput()).contains("Unknown component: bogus");
    }

    @Test
    void crashedIntegrationKeepsExitCodeAfterStopAction() throws Exception {
        CamelIntegrationResource resource = new CamelIntegrationResource("broken",
                exitedProcess("echo 'Caused by: java.lang.IllegalArgumentException: Unknown component: bogus'; exit 1"));

        resource.markStoppedByTest();

        assertThat(resource.getStatus()).isEqualTo("exited with code 1");
    }

    @Test
    void stoppedIntegrationReportsStoppedByTest() throws Exception {
        CamelIntegrationResource resource = new CamelIntegrationResource("stopped", exitedProcess("exit 0"));

        resource.markStoppedByTest();

        assertThat(resource.getStatus()).isEqualTo("stopped by the test");
    }

    @Test
    void stoppedIntegrationWithSigtermExitCodeReportsStoppedByTest() throws Exception {
        CamelIntegrationResource resource = new CamelIntegrationResource("stopped", exitedProcess("exit 143"));

        resource.markStoppedByTest();

        assertThat(resource.getStatus()).isEqualTo("stopped by the test");
    }

    @Test
    void readsStatusAgainAfterProcessExit() throws Exception {
        ProcessAndOutput process = runningProcess("sleep 30");
        CamelIntegrationResource resource = new CamelIntegrationResource("running", process);
        assertThat(resource.getStatus()).isEqualTo("running");

        process.getProcess().destroyForcibly();
        process.getProcess().waitFor();

        assertThat(resource.getStatus()).startsWith("exited with code ");
    }

    @Test
    void missingProcessOutputReturnsEmptyInsteadOfThrowing() {
        assertThat(new CamelIntegrationResource("missing", null).getOutput()).isEmpty();
    }

    @Test
    void runningIntegrationReportsRunning() throws Exception {
        CamelIntegrationResource resource = new CamelIntegrationResource("running", runningProcess("sleep 30"));

        assertThat(resource.getStatus()).isEqualTo("running");
        assertThat(resource.getError()).isNull();
    }

    @Test
    void outputWithoutCausedByHasNoError() throws Exception {
        CamelIntegrationResource resource = new CamelIntegrationResource("broken", exitedProcess("echo hello; exit 1"));

        assertThat(resource.getError()).isNull();
        assertThat(resource.getOutputTail(20)).isEqualTo("hello");
    }

    @Test
    void outputTailReturnsTheRequestedLinesSeparatedByLineBreaks() throws Exception {
        CamelIntegrationResource resource = new CamelIntegrationResource("chatty",
                exitedProcess("for i in 1 2 3 4 5; do echo line$i; done; exit 0"));

        assertThat(resource.getOutputTail(2)).isEqualTo("line4\nline5");
        assertThat(resource.getOutputTail(2).lines()).containsExactly("line4", "line5");
        assertThat(resource.getOutputTail(2).lines().count()).isLessThanOrEqualTo(2);
        assertThat(resource.getOutputTail(20)).isEqualTo("line1\nline2\nline3\nline4\nline5");
    }

    @Test
    void neverThrowsWhenTheProcessCannotBeRead() throws Exception {
        Process process = startProcess("exit 0");
        ProcessAndOutput unreadable = new ProcessAndOutput(process) {
            @Override
            public Process getProcess() {
                throw new CitrusRuntimeException("process not available");
            }

            @Override
            public Long getProcessId() {
                throw new CitrusRuntimeException("process id not available");
            }

            @Override
            public String getOutput() {
                throw new CitrusRuntimeException("output not available");
            }
        };

        CamelIntegrationResource resource = new CamelIntegrationResource("unreadable", unreadable);

        assertThat(resource.getStatus()).isEqualTo("unknown");
        assertThat(resource.getId()).isNull();
        assertThat(resource.getError()).isNull();
        assertThat(resource.getOutput()).isEmpty();
        assertThat(resource.getOutputTail(20)).isEmpty();
        assertThat(resource.getKind()).isEqualTo(TestResource.Kind.INTEGRATION);
        assertThat(resource.getName()).isEqualTo("unreadable");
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
}
