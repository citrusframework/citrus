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
import java.util.concurrent.TimeUnit;

import org.citrusframework.TestResource;
import org.citrusframework.camel.cli.CamelCli;
import org.citrusframework.context.TestContext;
import org.citrusframework.context.TestContextFactory;
import org.citrusframework.jbang.ProcessAndOutput;
import org.citrusframework.spi.ReferenceResolver;
import org.citrusframework.spi.Resources;
import org.citrusframework.spi.SimpleReferenceResolver;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.springframework.test.util.ReflectionTestUtils.getField;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class CamelCustomizedRunIntegrationActionTest {
    private static final Object CAMEL_CLI_VERSION_LOCK = getField(CamelCli.class, "VERSION_LOCK");

    private final CamelCli camelCli = mock(CamelCli.class);
    private final ReferenceResolver referenceResolver = referenceResolverWithMockedCli();
    private final List<Process> processes = new ArrayList<>();

    @AfterEach
    void destroyProcesses() throws Exception {
        for (Process process : processes) {
            process.destroy();
            if (!process.waitFor(10, TimeUnit.SECONDS)) {
                process.destroyForcibly();
            }
        }
        processes.clear();
    }

    @Test
    void shouldExposeStartedCustomizedIntegrationAsResource() throws Exception {
        Process process = new ProcessBuilder("sh", "-c", "sleep 30").start();
        processes.add(process);
        ProcessAndOutput pao = new ProcessAndOutput(process);
        when(camelCli.custom(anyString(), anyString(), anyList(), anyList(), any(String[].class))).thenReturn(pao);

        CamelCustomizedRunIntegrationAction action = builder()
                .commands("run")
                .addResource("/tmp/test-route.yaml")
                .workDir("/tmp")
                .processName("customized")
                .autoRemove(false)
                .waitForRunningState(false)
                .build();

        synchronized (CAMEL_CLI_VERSION_LOCK) {
            action.execute(TestContextFactory.newInstance().getObject());
        }

        List<TestResource> resources = action.getTestResources();
        assertEquals(1, resources.size());
        assertEquals("customized", resources.get(0).getName());
        assertEquals("running", resources.get(0).getStatus());
        assertEquals(TestResource.Kind.INTEGRATION, resources.get(0).getKind());
    }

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
    private ReferenceResolver referenceResolverWithMockedCli() {
        ReferenceResolver referenceResolver = new SimpleReferenceResolver();
        referenceResolver.bind("camelCli", camelCli);
        return referenceResolver;
    }
}
