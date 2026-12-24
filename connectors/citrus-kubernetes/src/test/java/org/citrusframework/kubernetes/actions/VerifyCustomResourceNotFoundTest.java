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

import java.util.Map;

import io.fabric8.kubernetes.client.CustomResource;
import io.fabric8.kubernetes.client.dsl.MixedOperation;
import io.fabric8.kubernetes.client.dsl.Resource;
import io.fabric8.kubernetes.model.annotation.Group;
import io.fabric8.kubernetes.model.annotation.Version;
import org.citrusframework.exceptions.ActionTimeoutException;
import org.citrusframework.junit.jupiter.AbstractUnitTest;
import org.citrusframework.kubernetes.client.KubernetesClient;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * Verifies that a custom resource that is missing in the cluster is retried until the attempt
 * limit is reached and then reported as an {@link ActionTimeoutException}, instead of failing
 * with a {@link NullPointerException} on the first lookup.
 */
@ExtendWith(MockitoExtension.class)
public class VerifyCustomResourceNotFoundTest extends AbstractUnitTest {

    @Mock
    private io.fabric8.kubernetes.client.KubernetesClient kubernetesClient;

    private final KubernetesClient client = new KubernetesClient();

    @BeforeEach
    public void setup() {
        client.getEndpointConfiguration().setKubernetesClient(kubernetesClient);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    public void shouldTimeOutWhenGenericResourceIsMissing() {
        MixedOperation mixedOperation = Mockito.mock(MixedOperation.class);
        Resource resource = Mockito.mock(Resource.class);

        when(kubernetesClient.genericKubernetesResources(any(io.fabric8.kubernetes.client.dsl.base.ResourceDefinitionContext.class))).thenReturn(mixedOperation);
        when(mixedOperation.inNamespace("test")).thenReturn(mixedOperation);
        when(mixedOperation.withName("my-resource")).thenReturn(resource);
        when(resource.get()).thenReturn(null);

        VerifyCustomResourceAction action = new VerifyCustomResourceAction.Builder()
                .client(client)
                .apiVersion("apps.example.com/v1")
                .kind("MyResource")
                .type("myresources")
                .resourceName("my-resource")
                .condition("Ready")
                .inNamespace("test")
                .maxAttempts(3)
                .delayBetweenAttempts(0L)
                .build();

        ActionTimeoutException timeout = Assertions.assertThrows(ActionTimeoutException.class, () -> action.execute(context));
        Assertions.assertTrue(timeout.getCause().getMessage().contains("my-resource"));
        Assertions.assertTrue(timeout.getCause().getMessage().contains("3 attempts"));
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    public void shouldTimeOutWhenTypedResourceIsMissing() {
        MixedOperation mixedOperation = Mockito.mock(MixedOperation.class);
        Resource resource = Mockito.mock(Resource.class);

        when(kubernetesClient.resources(MyResource.class)).thenReturn(mixedOperation);
        when(mixedOperation.inNamespace("test")).thenReturn(mixedOperation);
        when(mixedOperation.withName("my-resource")).thenReturn(resource);
        when(resource.get()).thenReturn(null);

        VerifyCustomResourceAction action = new VerifyCustomResourceAction.Builder()
                .client(client)
                .resourceType(MyResource.class)
                .resourceName("my-resource")
                .condition("Ready")
                .inNamespace("test")
                .maxAttempts(3)
                .delayBetweenAttempts(0L)
                .build();

        Assertions.assertThrows(ActionTimeoutException.class, () -> action.execute(context));
    }

    @Group("apps.example.com")
    @Version("v1")
    private static class MyResource extends CustomResource<Map<String, Object>, Map<String, Object>> {
    }
}
