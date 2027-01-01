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

package org.citrusframework.ws;

import org.citrusframework.ws.client.WebServiceClient;
import org.citrusframework.ws.server.WebServiceServer;
import org.eclipse.jetty.server.Connector;
import org.eclipse.jetty.server.Server;
import org.eclipse.jetty.server.ServerConnector;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class WebServiceEndpointAddressTest {

    @Test
    void knowsDefaultUriOfClient() {
        WebServiceClient client = new WebServiceClient();
        assertThat(client.getEndpointAddress()).isNull();

        client.getEndpointConfiguration().setDefaultUri("http://localhost:8080/services");
        assertThat(client.getEndpointAddress()).isEqualTo("http://localhost:8080/services");
    }

    @Test
    void knowsUrlOfServer() {
        WebServiceServer server = new WebServiceServer();
        assertThat(server.getEndpointAddress()).isEqualTo("http://localhost:8080");

        server.setPort(8081);
        server.setContextPath("/api");
        assertThat(server.getEndpointAddress()).isEqualTo("http://localhost:8081/api");

        // Jetty adds the missing slash, too
        server.setContextPath("api");
        assertThat(server.getEndpointAddress()).isEqualTo("http://localhost:8081/api");

        server.setContextPath("");
        assertThat(server.getEndpointAddress()).isEqualTo("http://localhost:8081");
    }

    @Test
    void knowsDynamicPortAfterStart() {
        WebServiceServer server = new WebServiceServer();
        server.setName("dynamicPort");
        server.setPort(0);
        assertThat(server.getEndpointAddress()).isNull();

        server.initialize();
        server.start();
        try {
            assertThat(server.getPort()).isPositive();
            assertThat(server.getEndpointAddress()).isEqualTo("http://localhost:" + server.getPort());
        } finally {
            server.stop();
        }
    }

    @Test
    void doesNotKnowUrlOfCustomConnector() {
        WebServiceServer server = new WebServiceServer();
        server.setConnector(new ServerConnector(new Server()));
        assertThat(server.getEndpointAddress()).isNull();

        server = new WebServiceServer();
        server.setConnectors(new Connector[] { new ServerConnector(new Server()) });
        assertThat(server.getEndpointAddress()).isNull();
    }
}
