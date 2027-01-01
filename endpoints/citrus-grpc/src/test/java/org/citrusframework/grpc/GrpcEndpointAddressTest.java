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

package org.citrusframework.grpc;

import org.citrusframework.grpc.client.GrpcClient;
import org.citrusframework.grpc.server.GrpcServer;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class GrpcEndpointAddressTest {

    @Test
    void knowsTargetOfClient() {
        GrpcClient client = new GrpcClient();
        client.getEndpointConfiguration().setTarget("localhost:9090");

        assertThat(client.getEndpointAddress()).isEqualTo("localhost:9090");
    }

    @Test
    void knowsPortOfServer() {
        GrpcServer server = new GrpcServer();
        server.setName("grpcServer");
        server.getEndpointConfiguration().setPort(9090);
        assertThat(server.getEndpointAddress()).isEqualTo("localhost:9090");

        server.getEndpointConfiguration().setPort(0);
        assertThat(server.getEndpointAddress()).isNull();

        server.initialize();
        try {
            assertThat(server.getEndpointConfiguration().getPort()).isPositive();
            assertThat(server.getEndpointAddress()).isEqualTo("localhost:" + server.getEndpointConfiguration().getPort());
        } finally {
            server.stop();
        }
    }
}
