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

import org.apache.camel.CamelContext;
import org.apache.camel.builder.RouteBuilder;
import org.citrusframework.TestCaseRunner;
import org.citrusframework.annotations.CitrusResource;
import org.citrusframework.annotations.CitrusTest;
import org.citrusframework.camel.dsl.CamelSupport;
import org.citrusframework.camel.message.kamelet.KameletProcessor;
import org.citrusframework.dsl.TestActionSupport;
import org.citrusframework.junit.jupiter.spring.CitrusSpringSupport;
import org.citrusframework.message.MessageType;
import org.citrusframework.spring.config.CitrusSpringConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.ContextConfiguration;

import static org.apache.camel.builder.endpoint.StaticEndpointBuilders.seda;

@CitrusSpringSupport
@ContextConfiguration(classes = CitrusSpringConfig.class)
@Isolated("Adds route templates to the cached Spring CamelContext concurrent with sibling Camel ITs")
public class KameletProcessorIT implements TestActionSupport {

    @Autowired
    private CamelContext camelContext;

    private final CamelSupport camel = new CamelSupport();

    @BeforeEach
    public void registerKameletTemplate() throws Exception {
        camelContext.addRoutes(new RouteBuilder() {
            @Override
            public void configure() {
                routeTemplate("set-header-action")
                        .templateParameter("name")
                        .templateParameter("value")
                        .from("kamelet:source")
                        .setHeader("{{name}}").constant("{{value}}");
            }
        });
    }

    @Test
    @CitrusTest
    public void shouldProcessMessageThroughKamelet(@CitrusResource TestCaseRunner runner) {
        KameletProcessor.Builder kameletProcessor = camel.camelContext(camelContext)
                .kamelet("set-header-action")
                .parameter("name", "X-Processed")
                .parameter("value", "true")
                .asProcessor();

        runner.when(send(camel.endpoint(seda("kamelet-test")::getRawUri))
                .process(kameletProcessor)
                .message()
                .body("Hello Kamelet!")
        );

        runner.then(receive("camel:" + camel.endpoints().seda("kamelet-test").getRawUri())
                .message()
                .type(MessageType.PLAINTEXT)
                .body("Hello Kamelet!")
                .header("X-Processed", "true"));
    }

    @Test
    @CitrusTest
    public void shouldProcessWithInlineKameletBuilder(@CitrusResource TestCaseRunner runner) {
        runner.when(send(camel.endpoint(seda("kamelet-inline")::getRawUri))
                .process(camel.camelContext(camelContext)
                        .kamelet("set-header-action")
                        .parameter("name", "X-Source")
                        .parameter("value", "kamelet")
                        .asProcessor())
                .message()
                .body("Inline test")
        );

        runner.then(receive("camel:" + camel.endpoints().seda("kamelet-inline").getRawUri())
                .message()
                .type(MessageType.PLAINTEXT)
                .body("Inline test")
                .header("X-Source", "kamelet"));
    }
}
