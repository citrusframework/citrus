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
import org.citrusframework.TestResource;
import org.citrusframework.context.TestContext;
import org.citrusframework.spi.SimpleReferenceResolver;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.ComposeContainer;
import org.testcontainers.containers.ContainerState;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ComposeUpActionTest {

    private static final String CONTAINER_ID = "0123456789abcdef";

    @Test
    void exposesTheStartedServiceContainersAsTestResources() {
        ComposeContainer container = mock(ComposeContainer.class);
        ContainerState kafka = mock(ContainerState.class);
        when(kafka.getContainerId()).thenReturn(CONTAINER_ID);
        when(kafka.getHost()).thenReturn("localhost");

        InspectContainerResponse containerInfo = mock(InspectContainerResponse.class);
        when(containerInfo.getName()).thenReturn("/kafka");
        when(kafka.getContainerInfo()).thenReturn(containerInfo);

        when(container.getContainerByServiceName("kafka")).thenReturn(Optional.of(kafka));
        when(container.getContainerByServiceName("zookeeper")).thenReturn(Optional.empty());
        when(container.getServiceHost("kafka", 9092)).thenReturn("localhost");
        when(container.getServicePort("kafka", 9092)).thenReturn(9092);

        TestContext context = new TestContext();
        context.setReferenceResolver(new SimpleReferenceResolver());

        ComposeUpAction action = new ComposeUpAction.Builder()
                .container(container)
                .containerName("compose")
                .withExposedService("kafka", 9092)
                .withExposedService("zookeeper", 2181)
                .autoRemove(false)
                .build();

        assertThat(action.getTestResources()).isEmpty();

        action.doExecute(context);

        assertThat(action.getTestResources()).hasSize(1);
        TestResource resource = action.getTestResources().get(0);
        assertThat(resource.getName()).isEqualTo("kafka");
        assertThat(resource.getKind()).isEqualTo(TestResource.Kind.CONTAINER);
        assertThat(resource.getId()).isEqualTo(CONTAINER_ID);
    }
}
