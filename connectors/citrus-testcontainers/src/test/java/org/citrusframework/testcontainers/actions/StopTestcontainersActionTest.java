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
import org.citrusframework.context.TestContext;
import org.citrusframework.spi.SimpleReferenceResolver;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.testcontainers.containers.GenericContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StopTestcontainersActionTest {

    private static final String CONTAINER_ID = "0123456789abcdef";

    @Test
    void capturesTheOutputBeforeTheContainerIsStopped() {
        GenericContainer<?> container = container();
        when(container.getLogs()).thenReturn("boot log");

        TestcontainersResource resource = new TestcontainersResource("my-container", container);
        TestContext context = new TestContext();
        context.setVariable(TestcontainersResource.CONTEXT_VARIABLE_PREFIX + CONTAINER_ID, resource);

        new StopTestcontainersAction.Builder().container(container).build().doExecute(context);

        InOrder inOrder = inOrder(container);
        inOrder.verify(container).getLogs();
        inOrder.verify(container).stop();

        when(container.isRunning()).thenReturn(false);
        when(container.getLogs()).thenThrow(new IllegalStateException("container removed"));

        assertThat(resource.getOutput()).isEqualTo("boot log");
        assertThat(resource.getStatus()).isEqualTo("stopped by the test");
    }

    @Test
    void capturesAndStopsContainerResolvedByName() {
        GenericContainer<?> container = container();
        when(container.getLogs()).thenReturn("resolved log");
        TestcontainersResource resource = new TestcontainersResource("my-container", container);
        TestContext context = new TestContext();
        context.setVariable(TestcontainersResource.CONTEXT_VARIABLE_PREFIX + CONTAINER_ID, resource);
        context.setReferenceResolver(new SimpleReferenceResolver());
        context.getReferenceResolver().bind("my-container", container);

        new StopTestcontainersAction.Builder().containerName("my-container").build().doExecute(context);

        verify(container).stop();
        when(container.isRunning()).thenReturn(false);
        assertThat(resource.getOutput()).isEqualTo("resolved log");
        assertThat(resource.getStatus()).isEqualTo("stopped by the test");
    }

    @Test
    void stopsAContainerWithoutRegisteredResource() {
        GenericContainer<?> container = container();

        StopTestcontainersAction action = new StopTestcontainersAction.Builder().container(container).build();

        assertThatCode(() -> action.doExecute(new TestContext())).doesNotThrowAnyException();
        verify(container).stop();
    }

    @SuppressWarnings("unchecked")
    private static GenericContainer<?> container() {
        GenericContainer<?> container = mock(GenericContainer.class);
        when(container.isRunning()).thenReturn(true);
        when(container.getDockerImageName()).thenReturn("test-image:latest");
        when(container.getContainerId()).thenReturn(CONTAINER_ID);

        InspectContainerResponse containerInfo = mock(InspectContainerResponse.class);
        when(containerInfo.getName()).thenReturn("/citrus-container");
        when(container.getContainerInfo()).thenReturn(containerInfo);
        return container;
    }
}
