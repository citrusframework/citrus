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

package org.citrusframework.camel.endpoint;

import org.apache.camel.CamelContext;
import org.apache.camel.impl.DefaultCamelContext;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class KameletEndpointBuilderTest {

    private final CamelContext camelContext = new DefaultCamelContext();

    @Test
    void shouldBuildKameletUriWithoutParameters() {
        KameletEndpointBuilder builder = new KameletEndpointBuilder("timer-source")
                .camelContext(camelContext);

        Assertions.assertEquals("kamelet:timer-source", builder.buildKameletUri());
    }

    @Test
    void shouldBuildKameletUriWithParameters() {
        KameletEndpointBuilder builder = new KameletEndpointBuilder("timer-source")
                .camelContext(camelContext)
                .parameter("message", "Hello")
                .parameter("period", 1000);

        Assertions.assertEquals("kamelet:timer-source?message=Hello&period=1000", builder.buildKameletUri());
    }

    @Test
    void shouldCreateAsyncEndpoint() {
        KameletEndpointBuilder builder = new KameletEndpointBuilder("timer-source")
                .camelContext(camelContext)
                .parameter("message", "Hello");

        CamelEndpoint endpoint = builder.asEndpoint();
        Assertions.assertNotNull(endpoint);
        Assertions.assertInstanceOf(CamelEndpoint.class, endpoint);
        Assertions.assertFalse(endpoint instanceof CamelSyncEndpoint);
        Assertions.assertEquals("kamelet:timer-source?message=Hello",
                endpoint.getEndpointConfiguration().getEndpointUri());
    }

    @Test
    void shouldCreateSyncEndpoint() {
        KameletEndpointBuilder builder = new KameletEndpointBuilder("timer-source")
                .camelContext(camelContext)
                .parameter("message", "Hello");

        CamelEndpoint endpoint = builder.asEndpoint(true);
        Assertions.assertInstanceOf(CamelSyncEndpoint.class, endpoint);
        Assertions.assertEquals("kamelet:timer-source?message=Hello",
                endpoint.getEndpointConfiguration().getEndpointUri());
    }

    @Test
    void shouldCreateProcessorBuilder() {
        KameletEndpointBuilder builder = new KameletEndpointBuilder("insert-field-action")
                .camelContext(camelContext)
                .parameter("field", "myField")
                .parameter("value", "myValue");

        Assertions.assertNotNull(builder.asProcessor());
    }
}
