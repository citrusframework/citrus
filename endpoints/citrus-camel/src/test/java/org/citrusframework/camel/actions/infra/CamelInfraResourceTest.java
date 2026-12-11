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

package org.citrusframework.camel.actions.infra;

import java.util.Map;

import org.citrusframework.TestResource;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class CamelInfraResourceTest {

    @Test
    public void plainServiceReportsIntegrationKindAndPropertiesOutput() {
        CamelInfraResource resource = new CamelInfraResource("my-service", new MyServiceImpl(),
                Map.of("host", "my-host", "port", 18088, "password", "secret", "getServerUrl", "tcp://my-host:18088"));

        assertThat(resource.getKind()).isEqualTo(TestResource.Kind.INTEGRATION);
        assertThat(resource.getName()).isEqualTo("my-service");
        assertThat(resource.getStatus()).isEqualTo("running");
        assertThat(resource.getId()).isNull();
        assertThat(resource.getError()).isNull();
        assertThat(resource.getOutput())
                .contains("getServerUrl=tcp://my-host:18088")
                .contains("host=my-host")
                .contains("port=18088")
                .doesNotContain("secret");
        assertThat(resource.getOutputTail(1)).isEqualTo("port=18088");
        assertThat(resource.getOutputTail(20)).isEqualTo(resource.getOutput());
    }

    @Test
    public void containerServiceReportsContainerKindLogsAndError() {
        MyContainerServiceImpl service = new MyContainerServiceImpl();
        service.initialize();
        service.container.setLogs("started\nCaused by: java.lang.IllegalStateException: boom\nready");

        CamelInfraResource resource = new CamelInfraResource("my-container", service, Map.of());

        assertThat(resource.getKind()).isEqualTo(TestResource.Kind.CONTAINER);
        assertThat(resource.getName()).isEqualTo("my-container");
        assertThat(resource.getId()).isEqualTo("abc123");
        assertThat(resource.getStatus()).isEqualTo("running");
        assertThat(resource.getError()).isEqualTo("java.lang.IllegalStateException: boom");
        assertThat(resource.getOutput()).contains("Caused by: java.lang.IllegalStateException: boom");
        assertThat(resource.getOutputTail(1)).isEqualTo("ready");
    }

    @Test
    public void captureBeforeStopKeepsOutputAfterContainerRemoval() {
        MyContainerServiceImpl service = new MyContainerServiceImpl();
        service.initialize();
        service.container.setLogs("started\nCaused by: java.lang.IllegalStateException: boom\nready");

        CamelInfraResource resource = new CamelInfraResource("my-container", service, Map.of());

        resource.captureBeforeStop();
        resource.markStoppedByTest();
        service.shutdown();

        assertThat(resource.getStatus()).isEqualTo("stopped by the test");
        assertThat(resource.getOutput()).contains("boom");
        assertThat(resource.getError()).isEqualTo("java.lang.IllegalStateException: boom");
    }

    @Test
    public void containerThatIsNotRunningReportsStopped() {
        MyContainerServiceImpl service = new MyContainerServiceImpl();
        service.container.setRunning(false);

        CamelInfraResource resource = new CamelInfraResource("my-container", service, Map.of());

        assertThat(resource.getStatus()).isEqualTo("stopped");
    }

    @Test
    public void plainServiceStatusFollowsIsRunningProbeWhenPresent() {
        RunningProbeService service = new RunningProbeService();
        CamelInfraResource resource = new CamelInfraResource("probe-service", service, Map.of());

        assertThat(resource.getStatus()).isEqualTo("stopped");

        service.running = true;

        assertThat(resource.getStatus()).isEqualTo("running");
    }

    @Test
    public void brokenServiceNeverThrows() {
        CamelInfraResource resource = new CamelInfraResource("broken-service", new BrokenService(),
                Map.of("host", "my-host"));

        assertThat(resource.getKind()).isEqualTo(TestResource.Kind.INTEGRATION);
        assertThat(resource.getStatus()).isEqualTo("unknown");
        assertThat(resource.getId()).isNull();
        assertThat(resource.getOutput()).contains("host=my-host");
        assertThat(resource.getOutputTail(20)).contains("host=my-host");
        assertThat(resource.getError()).isNull();
    }

    @Test
    public void missingServiceInstanceNeverThrows() {
        CamelInfraResource resource = new CamelInfraResource("nothing", null);

        assertThat(resource.getKind()).isEqualTo(TestResource.Kind.INTEGRATION);
        assertThat(resource.getName()).isEqualTo("nothing");
        assertThat(resource.getStatus()).isEqualTo("unknown");
        assertThat(resource.getId()).isNull();
        assertThat(resource.getOutput()).isEmpty();
        assertThat(resource.getOutputTail(20)).isEmpty();
        assertThat(resource.getError()).isNull();

        resource.captureBeforeStop();
        resource.markStoppedByTest();
        assertThat(resource.getStatus()).isEqualTo("stopped by the test");
    }

    public static class RunningProbeService {

        boolean running;

        public boolean isRunning() {
            return running;
        }
    }

    public static class BrokenService {

        public Object getContainer() {
            throw new IllegalStateException("container not available");
        }

        public boolean isRunning() {
            throw new IllegalStateException("state not available");
        }
    }
}
