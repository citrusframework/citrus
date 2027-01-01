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

package org.citrusframework.kubernetes.endpoint;

import java.net.URI;

import org.citrusframework.kubernetes.client.KubernetesClient;
import io.fabric8.kubernetes.client.ConfigBuilder;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class KubernetesEndpointAddressTest {

    @Test
    void knowsMasterUrl() {
        KubernetesClient client = new KubernetesClient();
        client.getEndpointConfiguration().setKubernetesClientConfig(
                new ConfigBuilder().withAutoConfigure(false).withMasterUrl("https://localhost:6443").build());

        assertThat(client.getEndpointAddress()).startsWith("https://localhost:6443");
    }

    @Test
    void knowsMasterUrlOfCustomClient() throws Exception {
        io.fabric8.kubernetes.client.KubernetesClient custom = mock(io.fabric8.kubernetes.client.KubernetesClient.class);
        KubernetesClient client = new KubernetesClient();
        client.getEndpointConfiguration().setKubernetesClient(custom);
        assertThat(client.getEndpointAddress()).isNull();

        when(custom.getMasterUrl()).thenReturn(URI.create("https://example.org:6443/").toURL());
        assertThat(client.getEndpointAddress()).isEqualTo("https://example.org:6443/");
    }
}
