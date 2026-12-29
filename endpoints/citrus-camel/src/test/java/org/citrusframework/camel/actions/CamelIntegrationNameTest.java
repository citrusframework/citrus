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

package org.citrusframework.camel.actions;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

public class CamelIntegrationNameTest {

    @Test
    void shouldStripCamelCompoundSuffixFromFileName() {
        assertEquals("kafka-orders", CamelIntegrationName.fromFileName("kafka-orders.camel.yaml"));
        assertEquals("kafka-orders", CamelIntegrationName.fromFileName("../kafka-orders.camel.yaml"));
        assertEquals("kafka-orders", CamelIntegrationName.fromFileName("kafka-orders.camel.xml"));
        assertEquals("kafka-orders", CamelIntegrationName.fromFileName("kafka-orders.camel.java"));
    }

    @Test
    void shouldKeepSimpleFileNameBehavior() {
        assertEquals("route", CamelIntegrationName.fromFileName("route.yaml"));
        assertEquals("route", CamelIntegrationName.fromFileName("route.xml"));
        assertEquals("foo.bar", CamelIntegrationName.fromFileName("foo.bar.java"));
        assertEquals("route", CamelIntegrationName.fromFileName("route"));
        assertNull(CamelIntegrationName.fromFileName(null));
    }

    @Test
    void shouldNormalizeLegacyNames() {
        assertEquals("kafka-orders", CamelIntegrationName.normalize("kafka-orders"));
        assertEquals("kafka-orders", CamelIntegrationName.normalize("kafka-orders.camel"));
        assertEquals("kafka-orders", CamelIntegrationName.normalize("kafka-orders.camel.yaml"));
        assertEquals("kafka-orders", CamelIntegrationName.normalize("kafka-orders.camel.xml"));
        assertNull(CamelIntegrationName.normalize(null));
    }

    @Test
    void shouldFormatNotFoundMessageWithRunningNames() {
        String message = CamelIntegrationName.notFoundMessage("kafka-orders.camel.yaml", List.of(
                Map.of("name", "kafka-orders.camel", "pid", "12345"),
                Map.of("name", "other.camel", "pid", "22222"),
                Map.of("name", "kafka-orders.camel", "pid", "33333")));

        assertEquals("Camel integration 'kafka-orders.camel.yaml' not found - running integrations: kafka-orders.camel, other.camel", message);
    }

    @Test
    void shouldFormatNotFoundMessageWithNoRunningIntegrations() {
        assertEquals("Camel integration 'kafka-orders.camel.yaml' not found - no running integrations",
                CamelIntegrationName.notFoundMessage("kafka-orders.camel.yaml", List.of()));
    }
}
