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

package org.citrusframework.testcontainers.actions;

import com.github.dockerjava.api.command.InspectContainerResponse;
import org.citrusframework.TestResource;
import org.citrusframework.report.TestResourceResult;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.ContainerState;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TestcontainersResourceTest {

    @Test
    void runningContainerReportsRunning() {
        ContainerState container = mock(ContainerState.class);
        when(container.isRunning()).thenReturn(true);
        when(container.getContainerId()).thenReturn("abc");
        when(container.getLogs()).thenReturn("started\nready\n");

        TestcontainersResource resource = new TestcontainersResource("my-container", container);

        assertThat(resource.getKind()).isEqualTo(TestResource.Kind.CONTAINER);
        assertThat(resource.getName()).isEqualTo("my-container");
        assertThat(resource.getId()).isEqualTo("abc");
        assertThat(resource.getStatus()).isEqualTo("running");
        assertThat(resource.getOutputTail(20)).isEqualTo("started\nready");
    }

    @Test
    void crashedContainerReportsExitCode() {
        ContainerState container = mock(ContainerState.class);
        InspectContainerResponse containerInfo = containerInfo(3);
        when(container.isRunning()).thenReturn(false);
        when(container.getContainerInfo()).thenReturn(containerInfo);

        TestcontainersResource resource = new TestcontainersResource("crashed", container);

        assertThat(resource.getStatus()).isEqualTo("exited with code 3");
    }

    @Test
    void stoppedContainerReportsStoppedByTest() {
        ContainerState container = mock(ContainerState.class);
        when(container.isRunning()).thenReturn(false);

        TestcontainersResource resource = new TestcontainersResource("stopped", container);
        resource.markStoppedByTest();

        assertThat(resource.getStatus()).isEqualTo("stopped by the test");
    }

    @Test
    void stoppedContainerWithoutExitCodeReportsStopped() {
        ContainerState container = mock(ContainerState.class);
        InspectContainerResponse containerInfo = containerInfo(null);
        when(container.isRunning()).thenReturn(false);
        when(container.getContainerInfo()).thenReturn(containerInfo);

        TestcontainersResource resource = new TestcontainersResource("stopped", container);

        assertThat(resource.getStatus()).isEqualTo("stopped");
    }

    @Test
    void statusIsReadOnEveryCall() {
        ContainerState container = mock(ContainerState.class);
        when(container.isRunning()).thenReturn(true, false);

        TestcontainersResource resource = new TestcontainersResource("my-container", container);

        assertThat(resource.getStatus()).isEqualTo("running");
        assertThat(resource.getStatus()).isEqualTo("stopped");
    }

    @Test
    void outputIsCapturedBeforeStop() {
        ContainerState container = mock(ContainerState.class);
        when(container.getLogs()).thenReturn("boot log");

        TestcontainersResource resource = new TestcontainersResource("stopped", container);
        resource.captureBeforeStop();

        when(container.getLogs()).thenThrow(new IllegalStateException("container removed"));

        assertThat(resource.getOutput()).isEqualTo("boot log");
        assertThat(resource.getOutputTail(20)).isEqualTo("boot log");
    }

    @Test
    void errorIsTheLastCausedByLineOfTheOutput() {
        ContainerState container = mock(ContainerState.class);
        when(container.getLogs()).thenReturn("""
                java.lang.RuntimeException: start failed
                Caused by: java.lang.IllegalStateException: first
                Caused by: java.lang.IllegalArgumentException: second
                """);

        TestcontainersResource resource = new TestcontainersResource("crashed", container);

        assertThat(resource.getError()).isEqualTo("java.lang.IllegalArgumentException: second");
    }

    @Test
    void outputWithoutCausedByHasNoError() {
        ContainerState container = mock(ContainerState.class);
        when(container.getLogs()).thenReturn("hello");

        TestcontainersResource resource = new TestcontainersResource("stopped", container);

        assertThat(resource.getError()).isNull();
    }

    @Test
    void missingContainerIdReturnsNullInsteadOfThrowing() {
        assertThat(new TestcontainersResource("missing", null).getId()).isNull();
    }

    @Test
    void nullNameFallsBackToStableContainerName() {
        ContainerState container = mock(ContainerState.class);
        when(container.getContainerId()).thenReturn(null, "abc");
        TestcontainersResource resource = new TestcontainersResource(null, container);

        assertThat(resource.getName()).isEqualTo("container");
        assertThat(resource.getName()).isEqualTo("abc");
    }

    @Test
    void failingIdLookupWithNullNameDoesNotRecurse() {
        ContainerState container = mock(ContainerState.class);
        when(container.getContainerId()).thenThrow(new IllegalStateException("not available"));
        TestcontainersResource resource = new TestcontainersResource(null, container);

        assertThatCode(() -> {
            assertThat(resource.getName()).isEqualTo("container");
            assertThat(resource.getStatus()).isEqualTo("stopped");
            assertThat(new TestResourceResult(resource, "given.1.start").toJson()).contains("\"name\": \"container\"");
        }).doesNotThrowAnyException();
    }

    @Test
    void failingReadsReportUnknown() {
        ContainerState container = mock(ContainerState.class);
        when(container.isRunning()).thenThrow(new IllegalStateException("not available"));
        when(container.getContainerId()).thenThrow(new IllegalStateException("not available"));
        when(container.getContainerInfo()).thenThrow(new IllegalStateException("not available"));
        when(container.getLogs()).thenThrow(new IllegalStateException("not available"));

        TestcontainersResource resource = new TestcontainersResource("unreadable", container);

        assertThatCode(resource::captureBeforeStop).doesNotThrowAnyException();
        assertThat(resource.getStatus()).isEqualTo("unknown");
        assertThat(resource.getOutput()).isEmpty();
        assertThat(resource.getOutputTail(20)).isEmpty();
        assertThat(resource.getError()).isNull();
        assertThat(resource.getId()).isNull();
        assertThat(resource.getKind()).isEqualTo(TestResource.Kind.CONTAINER);
        assertThat(resource.getName()).isEqualTo("unreadable");
    }

    private static InspectContainerResponse containerInfo(Integer exitCode) {
        InspectContainerResponse.ContainerState state = mock(InspectContainerResponse.ContainerState.class);
        when(state.getExitCode()).thenReturn(exitCode);

        InspectContainerResponse containerInfo = mock(InspectContainerResponse.class);
        when(containerInfo.getState()).thenReturn(state);
        return containerInfo;
    }
}
