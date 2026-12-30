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

import org.apache.camel.Endpoint;
import org.apache.camel.impl.DefaultCamelContext;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CamelEndpointAddressTest {

    @Test
    void knowsCamelUri() {
        CamelEndpoint endpoint = new CamelEndpoint();
        assertThat(endpoint.getEndpointAddress()).isNull();

        endpoint.getEndpointConfiguration().setEndpointUri("seda:orders");
        assertThat(endpoint.getEndpointAddress()).isEqualTo("seda:orders");
    }

    @Test
    void knowsUriOfCamelEndpointObject() {
        Endpoint camelEndpoint = new DefaultCamelContext().getEndpoint("direct:invoices");
        CamelSyncEndpoint endpoint = new CamelSyncEndpoint();
        endpoint.getEndpointConfiguration().setEndpoint(camelEndpoint);

        assertThat(endpoint.getEndpointAddress()).isEqualTo("direct://invoices");
    }

    @Test
    void knowsUriWhenEndpointAndUriMatch() {
        Endpoint camelEndpoint = new DefaultCamelContext().getEndpoint("direct:invoices");
        CamelSyncEndpoint endpoint = new CamelSyncEndpoint();
        endpoint.getEndpointConfiguration().setEndpoint(camelEndpoint);
        endpoint.getEndpointConfiguration().setEndpointUri("direct://invoices");

        assertThat(endpoint.getEndpointAddress()).isEqualTo("direct://invoices");
    }

    @Test
    void leavesOutAddressWhenEndpointAndUriDiffer() {
        Endpoint camelEndpoint = new DefaultCamelContext().getEndpoint("direct:invoices");
        CamelSyncEndpoint endpoint = new CamelSyncEndpoint();
        endpoint.getEndpointConfiguration().setEndpoint(camelEndpoint);
        endpoint.getEndpointConfiguration().setEndpointUri("seda:orders");

        assertThat(endpoint.getEndpointAddress()).isNull();
    }
}
