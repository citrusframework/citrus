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

package org.citrusframework.camel.integration;

import java.util.Map;

import org.apache.camel.CamelContext;
import org.apache.camel.builder.RouteBuilder;
import org.citrusframework.TestCaseRunner;
import org.citrusframework.annotations.CitrusResource;
import org.citrusframework.annotations.CitrusTest;
import org.citrusframework.camel.dsl.CamelSupport;
import org.citrusframework.camel.endpoint.CamelEndpoint;
import org.citrusframework.camel.endpoint.KameletEndpointBuilder;
import org.citrusframework.dsl.TestActionSupport;
import org.citrusframework.junit.jupiter.spring.CitrusSpringSupport;
import org.citrusframework.message.MessageType;
import org.citrusframework.spring.config.CitrusSpringConfig;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.ContextConfiguration;

import static org.apache.camel.builder.endpoint.StaticEndpointBuilders.seda;

@CitrusSpringSupport
@ContextConfiguration(classes = CitrusSpringConfig.class)
@Isolated("Adds route templates and routes to the cached Spring CamelContext concurrent with sibling Camel ITs")
public class KameletEndpointIT implements TestActionSupport {

    @Autowired
    private CamelContext camelContext;

    private final CamelSupport camel = new CamelSupport();

    @BeforeEach
    public void registerKameletTemplates() throws Exception {
        camelContext.addRoutes(new RouteBuilder() {
            @Override
            public void configure() {
                routeTemplate("seda-forwarder")
                        .templateParameter("destinationName", "kamelet-default")
                        .from("kamelet:source")
                        .toD("seda:{{destinationName}}");

                from("seda:kamelet-endpoint-in")
                        .routeId("kamelet-forwarder-route")
                        .kamelet("seda-forwarder?destinationName=kamelet-endpoint-out");
            }
        });
    }

    @Test
    @CitrusTest
    public void shouldSendAndReceiveThroughKameletRoute(@CitrusResource TestCaseRunner runner) {
        runner.when(send(camel.camelContext(camelContext).endpoint("seda:kamelet-endpoint-in"))
                .message()
                .body("Hello via Kamelet route")
        );

        runner.then(receive("camel:" + camel.endpoints().seda("kamelet-endpoint-out").getRawUri())
                .message()
                .type(MessageType.PLAINTEXT)
                .body("Hello via Kamelet route"));
    }

    @Test
    @CitrusTest
    public void shouldSendWithKameletAndParameters(@CitrusResource TestCaseRunner runner) {
        runner.when(
            camel.send()
                .kamelet("seda-forwarder", Map.of("destinationName", "kamelet-send-params"))
                .message()
                .body("Hello via kamelet with params")
        );

        runner.then(receive("camel:" + camel.endpoints().seda("kamelet-send-params").getRawUri())
                .message()
                .type(MessageType.PLAINTEXT)
                .body("Hello via kamelet with params"));
    }

    @Test
    @CitrusTest
    public void shouldSendWithKameletNoParameters(@CitrusResource TestCaseRunner runner) {
        runner.when(
            camel.send()
                .kamelet("seda-forwarder")
                .message()
                .body("Hello via kamelet no params")
        );

        runner.then(receive("camel:" + camel.endpoints().seda("kamelet-default").getRawUri())
                .message()
                .type(MessageType.PLAINTEXT)
                .body("Hello via kamelet no params"));
    }

    @Test
    @CitrusTest
    public void shouldBuildKameletEndpointUri(@CitrusResource TestCaseRunner runner) {
        KameletEndpointBuilder builder = camel.camelContext(camelContext)
                .kamelet("my-kamelet")
                .parameter("topic", "orders")
                .parameter("bootstrapServers", "localhost:9092");

        Assertions.assertEquals("kamelet:my-kamelet?topic=orders&bootstrapServers=localhost:9092",
                builder.buildKameletUri());
    }

    @Test
    @CitrusTest
    public void shouldCreateStandaloneKameletEndpoint(@CitrusResource TestCaseRunner runner) {
        CamelEndpoint endpoint = camel.camelContext(camelContext)
                .kamelet("my-kamelet")
                .parameter("topic", "orders")
                .asEndpoint();

        Assertions.assertNotNull(endpoint);
        Assertions.assertEquals("kamelet:my-kamelet?topic=orders",
                endpoint.getEndpointConfiguration().getEndpointUri());
    }
}
