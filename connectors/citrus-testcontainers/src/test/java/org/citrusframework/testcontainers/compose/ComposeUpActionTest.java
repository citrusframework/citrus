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

import java.lang.reflect.Field;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import com.github.dockerjava.api.command.InspectContainerResponse;
import org.citrusframework.TestAction;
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

    private static ContainerState service(String name) {
        ContainerState service = mock(ContainerState.class);
        when(service.getContainerId()).thenReturn(name + "-0123456789ab");
        when(service.getHost()).thenReturn("localhost");
        InspectContainerResponse containerInfo = mock(InspectContainerResponse.class);
        when(containerInfo.getName()).thenReturn("/" + name);
        when(service.getContainerInfo()).thenReturn(containerInfo);
        return service;
    }

    private static void setField(Object target, String name, Object value) throws ReflectiveOperationException {
        Class<?> type = target.getClass();
        while (type != null) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                field.set(target, value);
                return;
            } catch (NoSuchFieldException e) {
                type = type.getSuperclass();
            }
        }
        throw new NoSuchFieldException(name);
    }

    @Test
    void exposesNonExposedServicesDiscoveredFromComposeDelegate() throws Exception {
        ComposeContainer container = mock(ComposeContainer.class);
        Object delegate = mock(Class.forName("org.testcontainers.containers.ComposeDelegate"));
        ContainerState kafka = service("kafka");
        ContainerState database = service("database");
        Map<String, ContainerState> services = new LinkedHashMap<>();
        services.put("kafka-1", kafka);
        services.put("database-1", database);
        setField(container, "composeDelegate", delegate);
        setField(delegate, "serviceInstanceMap", services);

        when(container.getContainerByServiceName("kafka")).thenReturn(Optional.of(kafka));
        when(container.getServiceHost("kafka", 9092)).thenReturn("localhost");
        when(container.getServicePort("kafka", 9092)).thenReturn(9092);

        TestContext context = new TestContext();
        context.setReferenceResolver(new SimpleReferenceResolver());
        ComposeUpAction action = new ComposeUpAction.Builder()
                .container(container)
                .containerName("compose")
                .withExposedService("kafka", 9092)
                .autoRemove(false)
                .build();

        action.doExecute(context);

        assertThat(action.getTestResources())
                .extracting(TestResource::getName)
                .containsExactly("kafka", "database");
        assertThat(action.getTestResources().get(1).getId()).isEqualTo("database-0123456789ab");
    }

    @Test
    void exposesAndCapturesEveryReplicaOfTheSameService() throws Exception {
        ComposeContainer container = mock(ComposeContainer.class);
        Object delegate = mock(Class.forName("org.testcontainers.containers.ComposeDelegate"));
        ContainerState first = service("kafka-one");
        ContainerState second = service("kafka-two");
        when(first.getLogs()).thenReturn("first replica");
        when(second.getLogs()).thenReturn("second replica");
        Map<String, ContainerState> services = new LinkedHashMap<>();
        services.put("kafka-1", first);
        services.put("kafka-2", second);
        setField(container, "composeDelegate", delegate);
        setField(delegate, "serviceInstanceMap", services);

        when(container.getContainerByServiceName("kafka")).thenReturn(Optional.of(first));
        when(container.getServiceHost("kafka", 9092)).thenReturn("localhost");
        when(container.getServicePort("kafka", 9092)).thenReturn(9092);

        TestContext context = new TestContext();
        context.setReferenceResolver(new SimpleReferenceResolver());
        ComposeUpAction action = new ComposeUpAction.Builder()
                .container(container)
                .containerName("compose")
                .withExposedService("kafka", 9092)
                .autoRemove(true)
                .build();
        action.doExecute(context);

        assertThat(action.getTestResources()).hasSize(2);
        assertThat(action.getTestResources()).extracting(TestResource::getName)
                .containsExactly("kafka", "kafka");
        assertThat(action.getTestResources()).extracting(TestResource::getId)
                .containsExactly("kafka-one-0123456789ab", "kafka-two-0123456789ab");

        TestAction automaticDown = context.getFinalActions().get(0).build();
        automaticDown.execute(context);

        assertThat(action.getTestResources().get(0).getOutput()).isEqualTo("first replica");
        assertThat(action.getTestResources().get(1).getOutput()).isEqualTo("second replica");
        when(first.isRunning()).thenReturn(false);
        when(second.isRunning()).thenReturn(false);
        assertThat(action.getTestResources()).allSatisfy(resource ->
                assertThat(resource.getStatus()).isEqualTo("stopped by the test"));
    }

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
