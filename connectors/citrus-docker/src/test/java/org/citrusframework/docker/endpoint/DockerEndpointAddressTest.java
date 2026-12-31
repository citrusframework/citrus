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

package org.citrusframework.docker.endpoint;

import org.citrusframework.docker.client.DockerClient;
import com.github.dockerjava.core.DefaultDockerClientConfig;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

class DockerEndpointAddressTest {

    @Test
    void knowsDockerHost() {
        DockerClient client = new DockerClient();
        client.getEndpointConfiguration().setDockerClientConfig(DefaultDockerClientConfig.createDefaultConfigBuilder()
                .withDockerHost("tcp://localhost:2375").withDockerTlsVerify(false).build());

        assertThat(client.getEndpointAddress()).isEqualTo("tcp://localhost:2375");
    }

    @Test
    void doesNotKnowHostOfCustomClient() {
        com.github.dockerjava.api.DockerClient dockerClient = mock(com.github.dockerjava.api.DockerClient.class);
        DockerClient client = new DockerClient();
        client.getEndpointConfiguration().setDockerClient(dockerClient);

        assertThat(client.getEndpointAddress()).isNull();
        verifyNoInteractions(dockerClient);
    }
}
