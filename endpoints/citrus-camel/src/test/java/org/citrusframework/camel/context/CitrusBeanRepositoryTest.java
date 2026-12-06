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

package org.citrusframework.camel.context;

import java.util.Map;
import java.util.Set;

import org.apache.camel.CamelContext;
import org.apache.camel.impl.DefaultCamelContext;
import org.apache.camel.support.DefaultRegistry;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.spi.ReferenceResolver;
import org.citrusframework.spi.SimpleReferenceResolver;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CitrusBeanRepositoryTest {

    @Test
    void shouldLookupBeanByNameAndTypeFromReferenceResolver() {
        SimpleReferenceResolver resolver = new SimpleReferenceResolver();
        StringBuilder bean = new StringBuilder("orders-client");
        resolver.bind("ordersDb", bean);

        CitrusBeanRepository repository = new CitrusBeanRepository(resolver);

        assertSame(bean, repository.lookupByName("ordersDb"));
        assertSame(bean, repository.lookupByNameAndType("ordersDb", StringBuilder.class));
        assertSame(bean, repository.lookupByNameAndType("ordersDb", CharSequence.class));
        assertNull(repository.lookupByNameAndType("ordersDb", Integer.class));
        assertNull(repository.lookupByName("missing"));

        Map<String, StringBuilder> byTypeWithName = repository.findByTypeWithName(StringBuilder.class);
        assertEquals(1, byTypeWithName.size());
        assertSame(bean, byTypeWithName.get("ordersDb"));

        Set<StringBuilder> byType = repository.findByType(StringBuilder.class);
        assertEquals(1, byType.size());
        assertTrue(byType.contains(bean));
    }

    @Test
    void shouldReturnNullAndEmptyWhenBeanMissingOrResolverThrows() {
        ReferenceResolver resolver = mock(ReferenceResolver.class);
        when(resolver.isResolvable(anyString())).thenReturn(true);
        when(resolver.isResolvable(anyString(), any())).thenReturn(true);
        when(resolver.resolve(anyString())).thenThrow(new CitrusRuntimeException("missing"));
        when(resolver.resolve(anyString(), any())).thenThrow(new CitrusRuntimeException("missing"));
        when(resolver.resolveAll(any())).thenThrow(new CitrusRuntimeException("boom"));

        CitrusBeanRepository repository = new CitrusBeanRepository(resolver);

        assertNull(repository.lookupByName("missing"));
        assertNull(repository.lookupByNameAndType("missing", String.class));
        assertTrue(repository.findByTypeWithName(String.class).isEmpty());
        assertTrue(repository.findByType(String.class).isEmpty());
    }

    @Test
    void shouldNotRecurseInfinitelyWhenWrappingCamelReferenceResolver() throws Exception {
        try (CamelContext camelContext = new DefaultCamelContext()) {
            SimpleReferenceResolver simpleResolver = new SimpleReferenceResolver();
            Object ordersDb = new Object();
            simpleResolver.bind("ordersDb", ordersDb);

            CamelReferenceResolver camelResolver = new CamelReferenceResolver(camelContext)
                    .withFallback(simpleResolver);

            DefaultRegistry registry = (DefaultRegistry) camelContext.getRegistry();
            registry.addBeanRepository(new CitrusBeanRepository(camelResolver));

            assertSame(ordersDb, camelContext.getRegistry().lookupByName("ordersDb"));
            assertNull(camelContext.getRegistry().lookupByName("missingBean"));
            assertNull(camelContext.getRegistry().lookupByNameAndType("missingBean", String.class));
            assertTrue(camelContext.getRegistry().findByTypeWithName(StringBuilder.class).isEmpty());
        }
    }

    @Test
    void shouldBreakIndirectWrapperCycleUsingThreadLocalGuard() throws Exception {
        try (CamelContext camelContext = new DefaultCamelContext()) {
            SimpleReferenceResolver simpleResolver = new SimpleReferenceResolver();
            Object ordersDb = new Object();
            simpleResolver.bind("ordersDb", ordersDb);

            CamelReferenceResolver camelResolver = new CamelReferenceResolver(camelContext)
                    .withFallback(simpleResolver);

            // Opaque ReferenceResolver wrapper that CitrusBeanRepository.unwrap() cannot strip
            ReferenceResolver opaqueWrapper = new ReferenceResolver() {
                @Override
                public <T> T resolve(Class<T> type) {
                    return camelResolver.resolve(type);
                }

                @Override
                public <T> T resolve(String name, Class<T> type) {
                    return camelResolver.resolve(name, type);
                }

                @Override
                public Object resolve(String name) {
                    return camelResolver.resolve(name);
                }

                @Override
                public <T> java.util.Map<String, T> resolveAll(Class<T> requiredType) {
                    return camelResolver.resolveAll(requiredType);
                }

                @Override
                public boolean isResolvable(String name) {
                    return camelResolver.isResolvable(name);
                }

                @Override
                public boolean isResolvable(Class<?> type) {
                    return camelResolver.isResolvable(type);
                }

                @Override
                public boolean isResolvable(String name, Class<?> type) {
                    return camelResolver.isResolvable(name, type);
                }

                @Override
                public void bind(String name, Object value) {
                    camelResolver.bind(name, value);
                }

                @Override
                public void destroy() {
                    camelResolver.destroy();
                }
            };

            DefaultRegistry registry = (DefaultRegistry) camelContext.getRegistry();
            registry.addBeanRepository(new CitrusBeanRepository(opaqueWrapper));

            assertSame(ordersDb, camelContext.getRegistry().lookupByName("ordersDb"));
            assertNull(camelContext.getRegistry().lookupByName("missingBean"));
            assertNull(camelContext.getRegistry().lookupByNameAndType("missingBean", String.class));
            assertTrue(camelContext.getRegistry().findByTypeWithName(StringBuilder.class).isEmpty());
            assertTrue(camelContext.getRegistry().findByType(StringBuilder.class).isEmpty());
        }
    }
}