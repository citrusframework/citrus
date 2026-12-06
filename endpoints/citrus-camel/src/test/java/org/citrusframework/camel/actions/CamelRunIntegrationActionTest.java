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

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.citrusframework.camel.cli.CamelCli;
import org.citrusframework.context.TestContext;
import org.citrusframework.context.TestContextFactory;
import org.citrusframework.spi.ReferenceResolver;
import org.citrusframework.spi.Resources;
import org.citrusframework.spi.SimpleReferenceResolver;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.springframework.test.util.ReflectionTestUtils.getField;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class CamelRunIntegrationActionTest {

    private final ReferenceResolver referenceResolver = referenceResolverWithMockedCli();

    private final List<Path> tempDirectories = new ArrayList<>();

    @AfterEach
    public void cleanup() throws IOException {
        for (Path tempDirectory : tempDirectories) {
            if (Files.exists(tempDirectory)) {
                try (var paths = Files.walk(tempDirectory)) {
                    paths.sorted(Comparator.reverseOrder()).forEach(path -> {
                        try {
                            Files.deleteIfExists(path);
                        } catch (IOException e) {
                            // ignore - cleanup is best effort
                        }
                    });
                }
            }
        }
    }

    private Path createTempDirectory(String prefix) throws IOException {
        Path tempDirectory = Files.createTempDirectory(prefix);
        tempDirectories.add(tempDirectory);
        return tempDirectory;
    }

    @Test
    @SuppressWarnings("unchecked")
    public void shouldLetInlineSystemPropertiesOverrideFile() {
        CamelRunIntegrationAction action = builder()
                .integration("test", "from('timer:tick').log('hello')")
                .withSystemProperties(Resources.create(
                        "classpath:org/citrusframework/camel/actions/system.properties"))
                .withSystemProperty("server.port", "9090")
                .withSystemProperty("greeting", "Hello inline")
                .build();

        Map<String, String> props = (Map<String, String>) getField(action, "systemProperties");

        assertEquals("9090", props.get("server.port"));
        assertEquals("Hello inline", props.get("greeting"));
        assertEquals("localhost", props.get("server.host"));
    }

    @Test
    @SuppressWarnings("unchecked")
    public void shouldLetInlineSystemPropertiesOverrideFileRegardlessOfOrder() {
        CamelRunIntegrationAction action = builder()
                .integration("test", "from('timer:tick').log('hello')")
                .withSystemProperty("server.port", "9090")
                .withSystemProperty("greeting", "Hello inline")
                .withSystemProperties(Resources.create(
                        "classpath:org/citrusframework/camel/actions/system.properties"))
                .build();

        Map<String, String> props = (Map<String, String>) getField(action, "systemProperties");

        assertEquals("9090", props.get("server.port"));
        assertEquals("Hello inline", props.get("greeting"));
        assertEquals("localhost", props.get("server.host"));
    }

    @Test
    public void shouldAutoSetPropertiesByDefault() {
        CamelRunIntegrationAction action = builder()
                .integration("test", "from('timer:tick').log('hello')")
                .build();

        assertEquals(true, getField(action, "autoSetProperties"));
    }

    @Test
    public void shouldDisableAutoSetProperties() {
        CamelRunIntegrationAction action = builder()
                .integration("test", "from('timer:tick').log('hello')")
                .autoSetProperties(false)
                .build();

        assertEquals(false, getField(action, "autoSetProperties"));
    }

    @Test
    public void shouldNotOverwriteUserDefinedSystemProperties() {
        Map<String, String> systemProperties = new HashMap<>();
        systemProperties.put("camel.component.kafka.brokers", "user-defined:9092");

        CamelRunIntegrationAction.applyAutoSetComponentProperties(
                systemProperties,
                Map.of(),
                Map.of("camel.component.kafka.brokers", "auto-set:9092"));

        assertEquals("user-defined:9092", systemProperties.get("camel.component.kafka.brokers"));
    }

    @Test
    public void shouldNotOverwriteUserDefinedApplicationProperties() {
        Map<String, String> systemProperties = new HashMap<>();

        CamelRunIntegrationAction.applyAutoSetComponentProperties(
                systemProperties,
                Map.of("camel.component.kafka.brokers", "application.properties:9092"),
                Map.of("camel.component.kafka.brokers", "auto-set:9092"));

        assertFalse(systemProperties.containsKey("camel.component.kafka.brokers"));
    }

    @Test
    public void shouldAddAutoSetProperties() {
        Map<String, String> systemProperties = new HashMap<>();

        CamelRunIntegrationAction.applyAutoSetComponentProperties(
                systemProperties,
                Map.of(),
                Map.of("camel.component.kafka.brokers", "auto-set:9092"));

        assertEquals("auto-set:9092", systemProperties.get("camel.component.kafka.brokers"));
    }

    @Test
    public void shouldReadApplicationPropertiesOfIntegration() throws IOException {
        Path workingDir = createTempDirectory("citrus-camel-run");
        Files.writeString(workingDir.resolve("application.properties"),
                "camel.component.kafka.brokers=application.properties:9092\ncamel.main.name=test\n");

        Map<String, String> userDefinedProperties = CamelRunIntegrationAction.loadApplicationProperties(workingDir);

        assertEquals("application.properties:9092", userDefinedProperties.get("camel.component.kafka.brokers"));
        assertEquals("test", userDefinedProperties.get("camel.main.name"));
    }

    @Test
    public void shouldReadNoApplicationPropertiesIfMissing() throws IOException {
        Path workingDir = createTempDirectory("citrus-camel-run");

        assertTrue(CamelRunIntegrationAction.loadApplicationProperties(workingDir).isEmpty());
    }

    @Test
    public void shouldNotSkipPluginsByDefault() {
        CamelRunIntegrationAction action = builder()
                .integration("test", "from('timer:tick').log('hello')")
                .build();

        assertEquals(false, getField(action, "skipPlugins"));
    }

    @Test
    public void shouldEnableSkipPlugins() {
        CamelRunIntegrationAction action = builder()
                .integration("test", "from('timer:tick').log('hello')")
                .skipPlugins(true)
                .build();

        assertEquals(true, getField(action, "skipPlugins"));
    }

    @Test
    public void shouldAutoSetComponentPropertiesFromInfraServiceVariables() throws IOException {
        CamelRunIntegrationAction action = builder()
                .integration("test", "from(\"kafka:topic\").to(\"log:info\")")
                .build();

        TestContext context = TestContextFactory.newInstance().getObject();
        context.setVariable("CITRUS_CAMEL_INFRA_KAFKA_BOOTSTRAP_SERVERS", "localhost:9092");

        Map<String, String> systemProperties = new HashMap<>();
        action.autoSetComponentProperties(context, systemProperties, createTempDirectory("citrus-camel-run"));

        assertEquals("localhost:9092", systemProperties.get("camel.component.kafka.brokers"));
    }

    private CamelRunIntegrationAction.Builder builder() {
        return new CamelRunIntegrationAction.Builder().withReferenceResolver(referenceResolver);
    }

    /**
     * The builder under test must not create a real Camel CLI, which would start JBang.
     */
    private static ReferenceResolver referenceResolverWithMockedCli() {
        ReferenceResolver referenceResolver = new SimpleReferenceResolver();
        referenceResolver.bind("camelCli", mock(CamelCli.class));
        return referenceResolver;
    }
}
