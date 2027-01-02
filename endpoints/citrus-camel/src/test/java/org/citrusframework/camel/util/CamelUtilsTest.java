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

package org.citrusframework.camel.util;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import org.apache.camel.CamelContext;
import org.apache.camel.impl.DefaultCamelContext;
import org.apache.camel.spi.BeanRepository;
import org.apache.camel.spi.Registry;
import org.apache.camel.support.DefaultRegistry;
import org.apache.camel.support.SimpleRegistry;
import org.citrusframework.camel.UnitTestSupport;
import org.citrusframework.camel.actions.CreateCamelContextAction;
import org.citrusframework.camel.context.CamelReferenceResolver;
import org.citrusframework.camel.context.CitrusBeanRegistry;
import org.citrusframework.camel.endpoint.CamelEndpointConfiguration;
import org.citrusframework.spi.SimpleReferenceResolver;
import org.citrusframework.spring.context.SpringBeanReferenceResolver;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class CamelUtilsTest extends UnitTestSupport {

    @Mock
    private CamelContext camelContext;

    @Test
    public void testCamelBeanPropagation() {
        SimpleRegistry registry = new SimpleRegistry();

        when(camelContext.getRegistry()).thenReturn(registry);

        Object myBean = new Object();
        context.getReferenceResolver().bind("myBean", myBean);

        CamelReferenceResolver resolver = new CamelReferenceResolver(camelContext).withFallback(context.getReferenceResolver());
        context.setReferenceResolver(resolver);

        CamelEndpointConfiguration endpointConfiguration = new CamelEndpointConfiguration();
        endpointConfiguration.setCamelContext(camelContext);
        endpointConfiguration.setEndpointUri("direct:test?otherProp=foo&factory=#myBean&anotherProp=bar");
        CamelUtils.resolveEndpointUri(context, endpointConfiguration);

        assertEquals(myBean, registry.lookupByName("myBean"));
    }

    @Test
    public void testCamelBeanPropagationNotFound() {
        SimpleRegistry registry = new SimpleRegistry();

        when(camelContext.getRegistry()).thenReturn(registry);

        CamelReferenceResolver resolver = new CamelReferenceResolver(camelContext).withFallback(context.getReferenceResolver());
        context.setReferenceResolver(resolver);

        CamelEndpointConfiguration endpointConfiguration = new CamelEndpointConfiguration();
        endpointConfiguration.setCamelContext(camelContext);
        endpointConfiguration.setEndpointUri("direct:test?otherProp=foo&factory=#myBean&anotherProp=bar");
        CamelUtils.resolveEndpointUri(context, endpointConfiguration);

        assertNull(registry.lookupByName("myBean"));
    }

    @Test
    public void testExistingCamelBean() {
        SimpleRegistry registry = new SimpleRegistry();

        Object existingBean = new Object();
        registry.bind("myBean", existingBean);

        when(camelContext.getRegistry()).thenReturn(registry);

        Object myBean = new Object();
        context.getReferenceResolver().bind("myBean", myBean);

        CamelReferenceResolver resolver = new CamelReferenceResolver(camelContext).withFallback(context.getReferenceResolver());
        context.setReferenceResolver(resolver);

        CamelEndpointConfiguration endpointConfiguration = new CamelEndpointConfiguration();
        endpointConfiguration.setCamelContext(camelContext);
        endpointConfiguration.setEndpointUri("direct:test?otherProp=foo&factory=#myBean&anotherProp=bar");
        CamelUtils.resolveEndpointUri(context, endpointConfiguration);

        assertEquals(existingBean, registry.lookupByName("myBean"));
    }

    @Test
    public void shouldExposeBoundCitrusBeansInAutoCreatedDefaultCamelContext() throws Exception {
        SimpleReferenceResolver resolver = new SimpleReferenceResolver();
        Object client = new Object();
        resolver.bind("ordersDb", client);

        CamelContext resolved = CamelUtils.resolveCamelContext(resolver, new CamelEndpointConfiguration());
        try {
            assertTrue(resolved.isStarted());
            assertSame(client, resolved.getRegistry().lookupByName("ordersDb"));
        } finally {
            resolved.close();
        }
    }

    @Test
    public void shouldNotDuplicateCitrusBeanRepositoryOnRepeatedResolve() throws Exception {
        SimpleReferenceResolver resolver = new SimpleReferenceResolver();
        CamelEndpointConfiguration config = new CamelEndpointConfiguration();

        CamelContext first = CamelUtils.resolveCamelContext(resolver, config);
        try {
            DefaultRegistry registry = (DefaultRegistry) first.getRegistry();
            Registry attached = registry.getSupplierRegistry();
            assertInstanceOf(CitrusBeanRegistry.class, attached);

            CamelContext second = CamelUtils.resolveCamelContext(resolver, config);
            assertSame(first, second);
            assertSame(attached, registry.getSupplierRegistry());
        } finally {
            first.close();
        }
    }

    @Test
    public void shouldAttachCitrusBeanRepositoryToCreateCamelContextAction() throws Exception {
        SimpleReferenceResolver resolver = new SimpleReferenceResolver();
        Object client = new Object();
        resolver.bind("ordersDb", client);
        context.setReferenceResolver(resolver);

        CreateCamelContextAction action = new CreateCamelContextAction.Builder()
                .withReferenceResolver(resolver)
                .contextName("customCamelContext")
                .build();
        action.execute(context);

        CamelContext created = resolver.resolve("customCamelContext", CamelContext.class);
        try {
            assertSame(client, created.getRegistry().lookupByName("ordersDb"));
        } finally {
            created.close();
        }
    }

    @Test
    void shouldExposeSpringBeansInAutoCreatedDefaultCamelContext() throws Exception {
        Object springClient = new Object();
        try (AnnotationConfigApplicationContext applicationContext = new AnnotationConfigApplicationContext()) {
            applicationContext.registerBean("springOrdersDb", Object.class, () -> springClient);
            applicationContext.refresh();

            SpringBeanReferenceResolver resolver = new SpringBeanReferenceResolver(applicationContext);
            CamelContext resolved = CamelUtils.resolveCamelContext(resolver, new CamelEndpointConfiguration());
            try {
                assertTrue(resolved.isStarted());
                assertSame(springClient, resolved.getRegistry().lookupByName("springOrdersDb"));
                assertSame(springClient, resolved.getRegistry().lookupByNameAndType("springOrdersDb", Object.class));
            } finally {
                resolved.close();
            }
        }
    }

    /**
     * Camel iterates its bean repositories without synchronization, so attaching the Citrus beans to a shared Camel
     * context must not modify the repositories while a lookup in another thread is in progress.
     */
    @Test
    void shouldAttachCitrusBeansWhileRegistryLookupIsInProgress() throws Exception {
        SimpleReferenceResolver resolver = new SimpleReferenceResolver();
        Object client = new Object();
        resolver.bind("ordersDb", client);

        AttachOnLookupRepository repository = new AttachOnLookupRepository(resolver);
        try (CamelContext sharedContext = new DefaultCamelContext(new DefaultRegistry(repository))) {
            repository.camelContext = sharedContext;
            Registry registry = sharedContext.getRegistry();

            assertNull(registry.findSingleByType(StringBuilder.class));
            assertTrue(repository.attached);
            assertSame(client, registry.lookupByName("ordersDb"));
        }
    }

    @Test
    void shouldKeepLookupOrderAndSupplierBeansWhenAttached() throws Exception {
        SimpleReferenceResolver resolver = new SimpleReferenceResolver();
        resolver.bind("shared", "citrus");

        try (CamelContext sharedContext = new DefaultCamelContext()) {
            Registry registry = sharedContext.getRegistry();
            registry.bind("before", String.class, (Supplier<Object>) () -> "before");

            CamelUtils.attachCitrusBeanRepository(sharedContext, resolver);

            registry.bind("after", String.class, (Supplier<Object>) () -> "after");
            registry.bind("shared", String.class, (Supplier<Object>) () -> "supplier");
            registry.bind("shared", "camel");

            assertEquals("before", registry.lookupByName("before"));
            assertEquals("after", registry.lookupByNameAndType("after", String.class));
            assertEquals("citrus", registry.lookupByName("shared"));
            assertEquals("citrus", registry.lookupByNameAndType("shared", String.class));
            assertEquals("citrus", registry.findSingleByType(String.class));
            assertEquals(Set.of("before", "after", "shared"), registry.findByTypeWithName(String.class).keySet());
            assertEquals(Set.of("before", "after", "citrus", "supplier", "camel"), registry.findByType(String.class));

            registry.unbind("after");
            assertNull(registry.lookupByName("after"));
        }
    }

    /**
     * Attaches the Citrus beans from a second thread in the middle of a registry lookup.
     */
    private static class AttachOnLookupRepository implements BeanRepository {

        private final SimpleReferenceResolver resolver;
        private CamelContext camelContext;
        private boolean attached;

        private AttachOnLookupRepository(SimpleReferenceResolver resolver) {
            this.resolver = resolver;
        }

        @Override
        public <T> T findSingleByType(Class<T> type) {
            if (camelContext != null && !attached) {
                Thread other = new Thread(() -> CamelUtils.attachCitrusBeanRepository(camelContext, resolver));
                other.start();
                try {
                    other.join();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                attached = true;
            }
            return null;
        }

        @Override
        public Object lookupByName(String name) {
            return null;
        }

        @Override
        public <T> T lookupByNameAndType(String name, Class<T> type) {
            return null;
        }

        @Override
        public <T> Map<String, T> findByTypeWithName(Class<T> type) {
            return Collections.emptyMap();
        }

        @Override
        public <T> Set<T> findByType(Class<T> type) {
            return Collections.emptySet();
        }
    }
}
