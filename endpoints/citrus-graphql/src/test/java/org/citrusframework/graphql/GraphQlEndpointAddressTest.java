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

package org.citrusframework.graphql;

import org.citrusframework.graphql.client.GraphQlClient;
import org.citrusframework.graphql.client.GraphQlEndpointConfiguration;
import org.citrusframework.graphql.server.GraphQlServer;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class GraphQlEndpointAddressTest {

    @Test
    void knowsUrlOfClientWithPath() {
        GraphQlClient client = new GraphQlClient();
        assertThat(client.getEndpointAddress()).isNull();

        client.getEndpointConfiguration().setRequestUrl("http://localhost:8080/");
        assertThat(client.getEndpointAddress()).isEqualTo("http://localhost:8080/graphql");

        client.getEndpointConfiguration().setRequestUrl("http://localhost:8080/api");
        assertThat(client.getEndpointAddress()).isEqualTo("http://localhost:8080/api");

        client.getEndpointConfiguration().setPath("library");
        assertThat(client.getEndpointAddress()).isEqualTo("http://localhost:8080/api/library");
    }

    @Test
    void knowsUrlOfServerWithPath() {
        GraphQlServer server = new GraphQlServer();
        assertThat(server.getEndpointAddress()).isEqualTo("http://localhost:8080/graphql");

        server.setContextPath("/api");
        server.setPath("library");
        assertThat(server.getEndpointAddress()).isEqualTo("http://localhost:8080/api/library");

        server.setPort(0);
        assertThat(server.getEndpointAddress()).isNull();
    }

    @Test
    void keepsPublicAppendPathMethod() {
        assertThat(GraphQlEndpointConfiguration.appendPath("http://localhost:8080/", "/api"))
                .isEqualTo("http://localhost:8080/api");
    }
}
