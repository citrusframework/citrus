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

import java.util.Map;

import org.citrusframework.camel.cli.CamelCli;
import org.citrusframework.spi.ReferenceResolver;
import org.citrusframework.spi.Resources;
import org.citrusframework.spi.SimpleReferenceResolver;
import org.junit.jupiter.api.Test;

import static org.springframework.test.util.ReflectionTestUtils.getField;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

public class CamelCustomizedRunIntegrationActionTest {
    private final ReferenceResolver referenceResolver = referenceResolverWithMockedCli();

    @Test
    @SuppressWarnings("unchecked")
    public void shouldLetInlineSystemPropertiesOverrideFile() {
        CamelCustomizedRunIntegrationAction action = builder()
                .commands("run")
                .addResource("/tmp/test-route.yaml")
                .workDir("/tmp")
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
        CamelCustomizedRunIntegrationAction action = builder()
                .commands("run")
                .addResource("/tmp/test-route.yaml")
                .workDir("/tmp")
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

    private CamelCustomizedRunIntegrationAction.Builder builder() {
        return new CamelCustomizedRunIntegrationAction.Builder().withReferenceResolver(referenceResolver);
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
