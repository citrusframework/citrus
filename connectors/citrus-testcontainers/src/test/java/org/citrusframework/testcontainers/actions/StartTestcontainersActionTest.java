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

import java.util.List;

import com.github.dockerjava.api.command.InspectContainerResponse;
import org.citrusframework.TestResource;
import org.citrusframework.context.TestContext;
import org.citrusframework.spi.SimpleReferenceResolver;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StartTestcontainersActionTest {

    private static final String CONTAINER_ID = "0123456789abcdef";

    private final TestContext context = testContext();

    @Test
    void exposesTheContainerAsTestResourceBeforeItIsStarted() {
        GenericContainer<?> container = container();
        StartTestcontainersAction<GenericContainer<?>> action = startAction(container);

        List<TestResource> resources = action.getTestResources();

        assertThat(resources).hasSize(1);
        assertThat(resources.get(0).getName()).isEqualTo("my-container (citrus-container)");
        assertThat(resources.get(0).getKind()).isEqualTo(TestResource.Kind.CONTAINER);
    }

    @Test
    void refreshesTheResourceNameAfterTheContainerNameChanges() {
        GenericContainer<?> container = container();
        StartTestcontainersAction<GenericContainer<?>> action = startAction(container);
        TestResource resource = action.getTestResources().get(0);
        assertThat(resource.getName()).isEqualTo("my-container (citrus-container)");

        when(container.getContainerInfo().getName()).thenReturn("/started-container");

        assertThat(resource.getName()).isEqualTo("my-container (started-container)");
    }

    @Test
    void bindsTheResourceToTheTestContextWhenTheContainerIsStarted() {
        GenericContainer<?> container = container();
        StartTestcontainersAction<GenericContainer<?>> action = startAction(container);

        action.doExecute(context);

        verify(container).start();
        assertThat(context.getVariables())
                .containsEntry(TestcontainersResource.CONTEXT_VARIABLE_PREFIX + CONTAINER_ID, action.getTestResources().get(0));
    }

    @Test
    void exposesTheResourceWithoutContextVariableWhenTheContainerHasNoId() {
        GenericContainer<?> container = container();
        when(container.getContainerId()).thenReturn(null);
        StartTestcontainersAction<GenericContainer<?>> action = startAction(container);

        action.doExecute(context);

        assertThat(action.getTestResources()).hasSize(1);
        assertThat(context.getVariables()).doesNotContainKey(TestcontainersResource.CONTEXT_VARIABLE_PREFIX + "null");
    }

    private static StartTestcontainersAction<GenericContainer<?>> startAction(GenericContainer<?> container) {
        return new StartTestcontainersAction.Builder<GenericContainer<?>>()
                .container(container)
                .containerName("my-container")
                .autoRemove(false)
                .build();
    }

    @SuppressWarnings("unchecked")
    private static GenericContainer<?> container() {
        GenericContainer<?> container = mock(GenericContainer.class);
        when(container.getDockerImageName()).thenReturn("test-image:latest");
        when(container.getContainerId()).thenReturn(CONTAINER_ID);
        when(container.getContainerName()).thenReturn("/citrus-container");
        when(container.getHost()).thenReturn("localhost");

        InspectContainerResponse containerInfo = mock(InspectContainerResponse.class);
        when(containerInfo.getName()).thenReturn("/citrus-container");
        when(container.getContainerInfo()).thenReturn(containerInfo);
        return container;
    }

    private static TestContext testContext() {
        TestContext context = new TestContext();
        context.setReferenceResolver(new SimpleReferenceResolver());
        return context;
    }
}
