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

import java.util.Arrays;
import java.util.Collections;
import java.util.Map;

import org.citrusframework.TestResource;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class CamelStopInfraActionTest extends org.citrusframework.junit.jupiter.AbstractUnitTest {

    @Test
    public void testStopInfra() {
        InfraService meta = new InfraService(
                MyService.class.getName(),
                MyServiceImpl.class.getName(),
                "Sample service",
                Collections.singletonList("my-service"),
                Collections.emptyList(),
                "org.citrusframework",
                "camel-infra-service",
                "1.0",
                "1.0");
        context.setVariable("citrus.camel.infra.my-service:meta", meta);

        MyServiceImpl myService = new MyServiceImpl();
        context.setVariable("citrus.camel.infra.my-service", myService);
        Assertions.assertFalse(myService.shutdown.get());

        CamelStopInfraAction action = new CamelStopInfraAction.Builder()
                .service("my-service")
                .build();

        action.execute(context);

        Assertions.assertTrue(myService.shutdown.get());
    }

    @Test
    public void testStopInfraWithImplementation() {
        InfraService meta = new InfraService(
                MyService.class.getName(),
                MyServiceImpl.class.getName(),
                "Sample service",
                Collections.singletonList("my-service"),
                Arrays.asList("one", "two", "three"),
                "org.citrusframework",
                "camel-infra-service",
                "1.0",
                "1.0");
        context.setVariable("citrus.camel.infra.my-service.one:meta", meta);

        MyServiceImpl myService = new MyServiceImpl();
        context.setVariable("citrus.camel.infra.my-service.one", myService);
        Assertions.assertFalse(myService.shutdown.get());

        CamelStopInfraAction action = new CamelStopInfraAction.Builder()
                .service("my-service", "one")
                .build();

        action.execute(context);

        Assertions.assertTrue(myService.shutdown.get());
    }

    @Test
    public void testStopInfraNotFound() {

        CamelStopInfraAction action = new CamelStopInfraAction.Builder()
                .service("unknown")
                .build();

        CitrusRuntimeException thrown = Assertions.assertThrows(CitrusRuntimeException.class, () -> action.execute(context));

        Assertions.assertTrue(thrown.getMessage().matches("No such Camel infra service 'unknown' in current test context"), "Unexpected exception message: " + thrown.getMessage());
    }

    @Test
    public void testStopInfraImplementationNotFound() {

        CamelStopInfraAction action = new CamelStopInfraAction.Builder()
                .service("service", "unknown")
                .build();

        CitrusRuntimeException thrown = Assertions.assertThrows(CitrusRuntimeException.class, () -> action.execute(context));

        Assertions.assertTrue(thrown.getMessage().matches("No such Camel infra service 'service.unknown' in current test context"), "Unexpected exception message: " + thrown.getMessage());
    }

    @Test
    public void testStopInfraCapturesResourceBeforeShutdown() {
        MyServiceImpl myService = new MyServiceImpl();
        context.setVariable("citrus.camel.infra.my-service", myService);

        CamelInfraResource resource = new CamelInfraResource("my-service", myService, Map.of("host", "my-host"));
        context.setVariable("my-service" + CamelInfraResource.CONTEXT_VARIABLE_SUFFIX, resource);

        CamelStopInfraAction action = new CamelStopInfraAction.Builder()
                .service("my-service")
                .build();

        action.execute(context);

        Assertions.assertTrue(myService.shutdown.get());
        Assertions.assertEquals("stopped by the test", resource.getStatus());
        Assertions.assertTrue(resource.getOutput().contains("host=my-host"));
    }

    @Test
    public void testStopInfraCapturesContainerOutputBeforeShutdown() {
        MyContainerServiceImpl service = new MyContainerServiceImpl();
        service.initialize();
        service.container.setLogs("started\nCaused by: java.lang.IllegalStateException: boom\nready");
        context.setVariable("citrus.camel.infra.my-container", service);

        CamelInfraResource resource = new CamelInfraResource("my-container", service, Map.of());
        context.setVariable("my-container" + CamelInfraResource.CONTEXT_VARIABLE_SUFFIX, resource);

        CamelStopInfraAction action = new CamelStopInfraAction.Builder()
                .service("my-container")
                .build();

        action.execute(context);

        Assertions.assertTrue(service.shutdown.get());
        Assertions.assertEquals(TestResource.Kind.CONTAINER, resource.getKind());
        Assertions.assertEquals("abc123", resource.getId());
        Assertions.assertEquals("stopped by the test", resource.getStatus());
        Assertions.assertTrue(resource.getOutput().contains("boom"));
        Assertions.assertEquals("java.lang.IllegalStateException: boom", resource.getError());
    }

    @Test
    public void testStopInfraWithExplicitInstanceCapturesResource() {
        MyContainerServiceImpl service = new MyContainerServiceImpl();
        service.initialize();
        service.container.setLogs("started\nCaused by: java.lang.IllegalStateException: boom\nready");

        CamelInfraResource resource = new CamelInfraResource("my-container", service, Map.of());
        context.setVariable("my-container" + CamelInfraResource.CONTEXT_VARIABLE_SUFFIX, resource);

        InfraService meta = new InfraService(
                MyContainerService.class.getName(),
                MyContainerServiceImpl.class.getName(),
                "Sample container service",
                Collections.singletonList("my-container"),
                Collections.emptyList(),
                "org.citrusframework",
                "camel-infra-service",
                "1.0",
                "1.0");

        CamelStopInfraAction action = new CamelStopInfraAction.Builder()
                .meta(meta)
                .instance(service)
                .build();

        action.execute(context);

        Assertions.assertTrue(service.shutdown.get());
        Assertions.assertEquals("stopped by the test", resource.getStatus());
        Assertions.assertTrue(resource.getOutput().contains("boom"));
    }

    @Test
    public void testStopInfraResolvesInstanceIndependentOfServiceNameCase() {
        MyServiceImpl myService = new MyServiceImpl();
        context.setVariable("citrus.camel.infra.my-service", myService);

        CamelStopInfraAction action = new CamelStopInfraAction.Builder()
                .service("My-Service")
                .build();

        action.execute(context);

        Assertions.assertTrue(myService.shutdown.get());
    }

    @Test
    public void testStopInfraMatchesResourceByName() {
        MyServiceImpl myService = new MyServiceImpl();
        context.setVariable("citrus.camel.infra.my-service", myService);

        MyServiceImpl resourceService = new MyServiceImpl();
        CamelInfraResource resource = new CamelInfraResource("my-service", resourceService, Map.of("host", "my-host"));
        context.setVariable("my-service" + CamelInfraResource.CONTEXT_VARIABLE_SUFFIX, resource);

        CamelStopInfraAction action = new CamelStopInfraAction.Builder()
                .service("my-service")
                .build();

        action.execute(context);

        Assertions.assertTrue(myService.shutdown.get());
        Assertions.assertFalse(resourceService.shutdown.get());
        Assertions.assertEquals("stopped by the test", resource.getStatus());
    }

    @Test
    public void testStopInfraMatchesResourceByInstance() {
        MyContainerServiceImpl service = new MyContainerServiceImpl();
        service.initialize();
        service.container.setLogs("started");

        CamelInfraResource resource = new CamelInfraResource("different-name", service, Map.of());
        context.setVariable("different-name" + CamelInfraResource.CONTEXT_VARIABLE_SUFFIX, resource);

        CamelStopInfraAction action = new CamelStopInfraAction.Builder()
                .service("other-service")
                .instance(service)
                .build();

        action.execute(context);

        Assertions.assertTrue(service.shutdown.get());
        Assertions.assertEquals("stopped by the test", resource.getStatus());
        Assertions.assertTrue(resource.getOutput().contains("started"));
    }

    @Test
    public void testStopInfraKeepsRunningStatusWhenShutdownFails() {
        FailingShutdownService service = new FailingShutdownService();
        context.setVariable("citrus.camel.infra.failing", service);

        CamelInfraResource resource = new CamelInfraResource("failing", service);
        context.setVariable("failing" + CamelInfraResource.CONTEXT_VARIABLE_SUFFIX, resource);

        CamelStopInfraAction action = new CamelStopInfraAction.Builder()
                .service("failing")
                .build();

        Assertions.assertThrows(CitrusRuntimeException.class, () -> action.execute(context));
        Assertions.assertEquals("running", resource.getStatus());
        Assertions.assertEquals("still running", resource.getOutput());
    }

    public static class FailingShutdownService {

        public boolean isRunning() {
            return true;
        }

        public String getLogs() {
            return "still running";
        }

        public void shutdown() {
            throw new IllegalStateException("shutdown failed");
        }
    }
}
