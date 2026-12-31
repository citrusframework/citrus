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

package org.citrusframework.docker.client;

import java.util.Objects;

import com.github.dockerjava.core.DefaultDockerClientConfig;
import com.github.dockerjava.core.DockerClientConfig;
import com.github.dockerjava.core.DockerClientImpl;
import com.github.dockerjava.httpclient5.ApacheDockerHttpClient;
import org.citrusframework.endpoint.AbstractPollableEndpointConfiguration;
import org.citrusframework.message.DefaultMessageCorrelator;
import org.citrusframework.message.MessageCorrelator;

/**
 * @since 2.5
 */
public class DockerEndpointConfiguration extends AbstractPollableEndpointConfiguration {

    /** Docker client configuration */
    private DockerClientConfig dockerClientConfig;

    /** Java docker client */
    private com.github.dockerjava.api.DockerClient dockerClient;

    /** The Docker client is not created from the client configuration, so its host is not known */
    private boolean customClient;

    /** Reply message correlator */
    private MessageCorrelator correlator = new DefaultMessageCorrelator();

    /**
     * Creates new Docker client instance with configuration.
     * @return
     */
    private com.github.dockerjava.api.DockerClient createDockerClient() {
        return DockerClientImpl.getInstance(getDockerClientConfig(), new ApacheDockerHttpClient.Builder()
                        .dockerHost(getDockerClientConfig().getDockerHost())
                .build());
    }

    /**
     * Constructs or gets the docker client implementation.
     * @return
     */
    public com.github.dockerjava.api.DockerClient getDockerClient() {
        if (dockerClient == null) {
            dockerClient = createDockerClient();
        }

        return dockerClient;
    }

    /**
     * Sets the dockerClient property.
     *
     * @param dockerClient
     */
    public void setDockerClient(com.github.dockerjava.api.DockerClient dockerClient) {
        this.dockerClient = dockerClient;
        this.customClient = dockerClient != null;
    }

    /**
     * Gets the docker client configuration.
     * @return
     */
    public DockerClientConfig getDockerClientConfig() {
        if (dockerClientConfig == null) {
            dockerClientConfig = DefaultDockerClientConfig.createDefaultConfigBuilder().build();
        }

        return dockerClientConfig;
    }

    /**
     * Sets the docker client configuration.
     * @param dockerClientConfig
     */
    public void setDockerClientConfig(DockerClientConfig dockerClientConfig) {
        this.dockerClientConfig = dockerClientConfig;
    }

    /**
     * Set the reply message correlator.
     * @param correlator the correlator to set
     */
    public void setCorrelator(MessageCorrelator correlator) {
        this.correlator = correlator;
    }

    /**
     * Gets the correlator.
     * @return the correlator
     */
    public MessageCorrelator getCorrelator() {
        return correlator;
    }

    /**
     * Gets the host of the Docker daemon, without creating the Docker client.
     * @return the host, or null when the Docker client was set as an object
     */
    String getDockerHost() {
        return customClient ? null : Objects.toString(getDockerClientConfig().getDockerHost(), null);
    }
}
