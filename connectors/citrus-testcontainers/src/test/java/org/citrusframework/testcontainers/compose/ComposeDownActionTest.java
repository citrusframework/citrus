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

package org.citrusframework.testcontainers.compose;

import java.util.Optional;

import com.github.dockerjava.api.command.InspectContainerResponse;
import org.citrusframework.TestAction;
import org.citrusframework.TestResource;
import org.citrusframework.context.TestContext;
import org.citrusframework.spi.SimpleReferenceResolver;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.testcontainers.containers.ComposeContainer;
import org.testcontainers.containers.ContainerState;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ComposeDownActionTest {

    private static final String CONTAINER_ID = "0123456789abcdef";

    @Test
    void capturesServiceOutputBeforeExplicitComposeDown() {
        Fixture fixture = new Fixture(false);

        new ComposeDownAction.Builder().container(fixture.container).build().doExecute(fixture.context);

        assertOutputWasCaptured(fixture);
    }

    @Test
    void capturesServiceOutputBeforeAutomaticComposeDown() {
        Fixture fixture = new Fixture(true);
        TestAction automaticDown = fixture.context.getFinalActions().get(0).build();

        automaticDown.execute(fixture.context);

        assertOutputWasCaptured(fixture);
    }

    private static void assertOutputWasCaptured(Fixture fixture) {
        InOrder inOrder = inOrder(fixture.service, fixture.container);
        inOrder.verify(fixture.service).getLogs();
        inOrder.verify(fixture.container).stop();

        when(fixture.service.getLogs()).thenThrow(new IllegalStateException("container removed"));
        when(fixture.service.isRunning()).thenReturn(false);

        TestResource resource = fixture.up.getTestResources().get(0);
        assertThat(resource.getOutput()).isEqualTo("boot log");
        assertThat(resource.getStatus()).isEqualTo("stopped by the test");
    }

    private static final class Fixture {
        private final ComposeContainer container = mock(ComposeContainer.class);
        private final ContainerState service = mock(ContainerState.class);
        private final TestContext context = new TestContext();
        private final ComposeUpAction up;

        private Fixture(boolean autoRemove) {
            when(service.getContainerId()).thenReturn(CONTAINER_ID);
            when(service.getHost()).thenReturn("localhost");
            when(service.getLogs()).thenReturn("boot log");

            InspectContainerResponse containerInfo = mock(InspectContainerResponse.class);
            when(containerInfo.getName()).thenReturn("/kafka");
            when(service.getContainerInfo()).thenReturn(containerInfo);

            when(container.getContainerByServiceName("kafka")).thenReturn(Optional.of(service));
            when(container.getServiceHost("kafka", 9092)).thenReturn("localhost");
            when(container.getServicePort("kafka", 9092)).thenReturn(9092);

            context.setReferenceResolver(new SimpleReferenceResolver());
            up = new ComposeUpAction.Builder()
                    .container(container)
                    .containerName("compose")
                    .withExposedService("kafka", 9092)
                    .autoRemove(autoRemove)
                    .build();
            up.doExecute(context);
        }
    }
}
