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

package org.citrusframework.kubernetes.actions;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.fabric8.kubernetes.api.model.GenericKubernetesResource;
import io.fabric8.kubernetes.api.model.GenericKubernetesResourceBuilder;
import io.fabric8.kubernetes.client.dsl.MixedOperation;
import io.fabric8.kubernetes.client.dsl.Resource;
import io.fabric8.kubernetes.client.dsl.base.ResourceDefinitionContext;
import org.citrusframework.junit.jupiter.AbstractUnitTest;
import org.citrusframework.kubernetes.client.KubernetesClient;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * Verifies parsing of the apiVersion setting on the custom resource test actions. Core Kubernetes
 * resources use an apiVersion without a group (e.g. {@code v1}) and must not fail the action builder.
 */
@ExtendWith(MockitoExtension.class)
public class CustomResourceApiVersionTest extends AbstractUnitTest {

    @Mock
    private io.fabric8.kubernetes.client.KubernetesClient kubernetesClient;

    private final KubernetesClient client = new KubernetesClient();

    @BeforeEach
    public void setup() {
        client.getEndpointConfiguration().setKubernetesClient(kubernetesClient);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    public void shouldVerifyResourceWithCoreApiVersion() {
        ArgumentCaptor<ResourceDefinitionContext> crdContextCaptor = ArgumentCaptor.forClass(ResourceDefinitionContext.class);
        MixedOperation mixedOperation = Mockito.mock(MixedOperation.class);
        Resource resource = Mockito.mock(Resource.class);

        when(kubernetesClient.genericKubernetesResources(crdContextCaptor.capture())).thenReturn(mixedOperation);
        when(mixedOperation.inNamespace("test")).thenReturn(mixedOperation);
        when(mixedOperation.withName("my-configmap")).thenReturn(resource);
        when(resource.get()).thenReturn(configMap("my-configmap"));

        VerifyCustomResourceAction action = new VerifyCustomResourceAction.Builder()
                .client(client)
                .apiVersion("v1")
                .kind("ConfigMap")
                .type("configmaps")
                .resourceName("my-configmap")
                .condition("Ready")
                .inNamespace("test")
                .maxAttempts(1)
                .delayBetweenAttempts(0L)
                .build();

        action.execute(context);

        ResourceDefinitionContext crdContext = crdContextCaptor.getValue();
        Assertions.assertEquals("", crdContext.getGroup());
        Assertions.assertEquals("v1", crdContext.getVersion());
        Assertions.assertEquals("configmaps", crdContext.getPlural());
        Assertions.assertEquals("ConfigMap", crdContext.getKind());
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    public void shouldVerifyResourceWithGroupedApiVersion() {
        ArgumentCaptor<ResourceDefinitionContext> crdContextCaptor = ArgumentCaptor.forClass(ResourceDefinitionContext.class);
        MixedOperation mixedOperation = Mockito.mock(MixedOperation.class);
        Resource resource = Mockito.mock(Resource.class);

        when(kubernetesClient.genericKubernetesResources(crdContextCaptor.capture())).thenReturn(mixedOperation);
        when(mixedOperation.inNamespace("test")).thenReturn(mixedOperation);
        when(mixedOperation.withName("my-resource")).thenReturn(resource);
        when(resource.get()).thenReturn(configMap("my-resource"));

        VerifyCustomResourceAction action = new VerifyCustomResourceAction.Builder()
                .client(client)
                .apiVersion("apps.example.com/v1")
                .kind("MyResource")
                .type("myresources")
                .resourceName("my-resource")
                .condition("Ready")
                .inNamespace("test")
                .maxAttempts(1)
                .delayBetweenAttempts(0L)
                .build();

        action.execute(context);

        ResourceDefinitionContext crdContext = crdContextCaptor.getValue();
        Assertions.assertEquals("apps.example.com", crdContext.getGroup());
        Assertions.assertEquals("v1", crdContext.getVersion());
        Assertions.assertEquals("myresources", crdContext.getPlural());
    }

    @Test
    public void shouldBuildVerifyActionWithCoreApiVersion() {
        Assertions.assertDoesNotThrow(() -> new VerifyCustomResourceAction.Builder()
                .apiVersion("v1")
                .kind("ConfigMap")
                .type("configmaps")
                .build());
    }

    @Test
    public void shouldBuildCreateActionWithCoreApiVersion() {
        Assertions.assertDoesNotThrow(() -> new CreateCustomResourceAction.Builder()
                .apiVersion("v1")
                .kind("ConfigMap")
                .type("configmaps")
                .content("apiVersion: v1\nkind: ConfigMap")
                .build());
    }

    @Test
    public void shouldBuildDeleteActionWithCoreApiVersion() {
        Assertions.assertDoesNotThrow(() -> new DeleteCustomResourceAction.Builder()
                .apiVersion("v1")
                .kind("ConfigMap")
                .type("configmaps")
                .build());
    }

    private GenericKubernetesResource configMap(String name) {
        Map<String, Object> status = new LinkedHashMap<>();
        status.put("conditions", List.of(Map.of("type", "Ready", "status", "true")));

        return new GenericKubernetesResourceBuilder()
                .withApiVersion("v1")
                .withKind("ConfigMap")
                .withNewMetadata()
                    .withName(name)
                .endMetadata()
                .withAdditionalProperties(Map.of("status", status))
                .build();
    }
}
