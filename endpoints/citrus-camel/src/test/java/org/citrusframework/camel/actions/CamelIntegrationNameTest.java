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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.citrusframework.context.TestContext;
import org.citrusframework.context.TestContextFactory;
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

    @Test
    void shouldOnlyStripKnownCamelSuffixes() {
        assertEquals("com.camel.orders", CamelIntegrationName.normalize("com.camel.orders"));
        assertEquals("com.camel.orders", CamelIntegrationName.normalize("com.camel.orders.camel.yaml"));
        assertEquals("orders.camel.v2", CamelIntegrationName.fromFileName("orders.camel.v2.yaml"));
        assertEquals("com.camel", CamelIntegrationName.fromFileName("com.camel.orders"));
    }

    @Test
    void shouldMatchRawRunningNameWithExactMatchPrecedence() {
        List<Map<String, String>> running = List.of(
                Map.of("name", "kafka-orders", "pid", "11111"),
                Map.of("name", "kafka-orders.camel", "pid", "22222"));

        assertEquals(new CamelIntegrationName.Match("kafka-orders.camel", 22222L),
                CamelIntegrationName.match("kafka-orders.camel", running));
        assertEquals(new CamelIntegrationName.Match("kafka-orders", 11111L),
                CamelIntegrationName.match("kafka-orders.camel.yaml", running));
        assertNull(CamelIntegrationName.match("com.camel.orders", List.of(Map.of("name", "com.camel.billing", "pid", "22222"))));
        assertNull(CamelIntegrationName.match("orders", List.of(Map.of("name", "orders", "status", "Running"))));
    }

    @Test
    void shouldExcludeEntriesWithoutPidFromNotFoundMessage() {
        assertEquals("Camel integration 'orders' not found - no running integrations",
                CamelIntegrationName.notFoundMessage("orders", List.of(Map.of("name", "orders"))));
    }

    @Test
    void shouldResolveCanonicalContextName() {
        TestContext context = TestContextFactory.newInstance().getObject();
        context.setVariable("kafka-orders:pid", 12345L);

        assertEquals("kafka-orders", CamelIntegrationName.resolveContextName("kafka-orders.camel", context));
        assertEquals("kafka-orders", CamelIntegrationName.resolveContextName("kafka-orders.camel.yaml", context));
        assertEquals("kafka-orders.camel", CamelIntegrationName.resolveContextName("kafka-orders.camel", TestContextFactory.newInstance().getObject()));
        assertEquals("*", CamelIntegrationName.resolveContextName("*", context));
    }

    @Test
    void shouldStripPathFromFileNameWithoutCamelSuffix() {
        assertEquals("route", CamelIntegrationName.fromFileName("../route.yaml"));
        assertEquals("route", CamelIntegrationName.fromFileName("some/path/route"));
    }

    @Test
    void shouldStripUppercaseCamelSuffixes() {
        assertEquals("orders", CamelIntegrationName.fromFileName("orders.camel.YAML"));
        assertEquals("orders", CamelIntegrationName.normalize("orders.camel.XML"));
        assertEquals("orders", CamelIntegrationName.normalize("orders.CAMEL.yaml"));
    }

    @Test
    void shouldMatchLegacyRunningNameForCanonicalRequest() {
        List<Map<String, String>> running = List.of(
                Map.of("name", "kafka-orders.camel", "pid", "22222"));

        assertEquals(new CamelIntegrationName.Match("kafka-orders.camel", 22222L),
                CamelIntegrationName.match("kafka-orders", running));
        assertEquals(new CamelIntegrationName.Match("kafka-orders.camel", 22222L),
                CamelIntegrationName.match("kafka-orders.camel.yaml", running));
    }

    @Test
    void shouldHandleNullInputsInMatchAndNotFoundMessage() {
        List<Map<String, String>> running = new ArrayList<>();
        running.add(null);
        running.add(Map.of("name", "kafka-orders", "pid", "12345"));

        assertNull(CamelIntegrationName.match(null, List.of()));
        assertNull(CamelIntegrationName.match("kafka-orders", null));
        assertEquals(new CamelIntegrationName.Match("kafka-orders", 12345L),
                CamelIntegrationName.match("kafka-orders", running));
        assertEquals("Camel integration 'orders' not found - no running integrations",
                CamelIntegrationName.notFoundMessage("orders", null));
        assertEquals("Camel integration 'orders' not found - running integrations: kafka-orders",
                CamelIntegrationName.notFoundMessage("orders", running));
    }
}
