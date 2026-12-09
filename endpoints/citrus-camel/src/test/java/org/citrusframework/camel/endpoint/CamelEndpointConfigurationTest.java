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

import org.citrusframework.camel.CamelSettings;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Isolated("Mutates citrus.camel.convert.structured.body.to.json system property")
class CamelEndpointConfigurationTest {

    @Test
    void shouldDefaultConvertStructuredBodyToJsonToTrue() {
        assertTrue(CamelSettings.isConvertStructuredBodyToJson());
        assertTrue(new CamelEndpointConfiguration().isConvertStructuredBodyToJson());
    }

    @Test
    void shouldRespectSystemPropertyForConvertStructuredBodyToJson() {
        System.setProperty("citrus.camel.convert.structured.body.to.json", "false");
        try {
            assertFalse(CamelSettings.isConvertStructuredBodyToJson());
            assertFalse(new CamelEndpointConfiguration().isConvertStructuredBodyToJson());
        } finally {
            System.clearProperty("citrus.camel.convert.structured.body.to.json");
        }
    }

    @Test
    void shouldConfigureConvertStructuredBodyToJsonViaBuilder() {
        CamelSyncEndpoint endpoint = CamelEndpoints.camel().synchronous()
                .endpointUri("direct:test")
                .convertStructuredBodyToJson(false)
                .build();
        assertFalse(endpoint.getEndpointConfiguration().isConvertStructuredBodyToJson());
    }
}
