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

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import org.apache.camel.spi.BeanRepository;
import org.citrusframework.spi.ReferenceResolver;

/**
 * Camel {@link BeanRepository} backed by a Citrus {@link ReferenceResolver}.
 * Exposes beans bound in Citrus (for example via {@code @BindToRegistry}) to Camel components
 * that resolve registry references by name (such as {@code mongodb:ordersDb}).
 */
public class CitrusBeanRepository implements BeanRepository {

    private volatile ReferenceResolver referenceResolver;
    private final ThreadLocal<Boolean> lookupInProgress = new ThreadLocal<>();

    public CitrusBeanRepository(ReferenceResolver referenceResolver) {
        this.referenceResolver = unwrap(referenceResolver);
    }

    public static ReferenceResolver unwrap(ReferenceResolver resolver) {
        ReferenceResolver current = resolver;
        while (current instanceof CamelReferenceResolver camelReferenceResolver) {
            current = camelReferenceResolver.getFallback();
        }
        return current;
    }

    public ReferenceResolver getReferenceResolver() {
        return referenceResolver;
    }

    public void setReferenceResolver(ReferenceResolver referenceResolver) {
        this.referenceResolver = unwrap(referenceResolver);
    }

    @Override
    public Object lookupByName(String name) {
        ReferenceResolver resolver = this.referenceResolver;
        if (resolver == null || name == null || Boolean.TRUE.equals(lookupInProgress.get())) {
            return null;
        }
        lookupInProgress.set(Boolean.TRUE);
        try {
            if (resolver.isResolvable(name)) {
                return resolver.resolve(name);
            }
            return null;
        } catch (RuntimeException e) {
            return null;
        } finally {
            lookupInProgress.remove();
        }
    }

    @Override
    public <T> T lookupByNameAndType(String name, Class<T> type) {
        ReferenceResolver resolver = this.referenceResolver;
        if (resolver == null || name == null || type == null || Boolean.TRUE.equals(lookupInProgress.get())) {
            return null;
        }
        lookupInProgress.set(Boolean.TRUE);
        try {
            if (resolver.isResolvable(name, type)) {
                return resolver.resolve(name, type);
            }
            return null;
        } catch (RuntimeException e) {
            return null;
        } finally {
            lookupInProgress.remove();
        }
    }

    @Override
    public <T> Map<String, T> findByTypeWithName(Class<T> type) {
        ReferenceResolver resolver = this.referenceResolver;
        if (resolver == null || type == null || Boolean.TRUE.equals(lookupInProgress.get())) {
            return Collections.emptyMap();
        }
        lookupInProgress.set(Boolean.TRUE);
        try {
            Map<String, T> resolved = resolver.resolveAll(type);
            return resolved != null ? resolved : Collections.emptyMap();
        } catch (RuntimeException e) {
            return Collections.emptyMap();
        } finally {
            lookupInProgress.remove();
        }
    }

    @Override
    public <T> Set<T> findByType(Class<T> type) {
        Map<String, T> byName = findByTypeWithName(type);
        if (byName.isEmpty()) {
            return Collections.emptySet();
        }
        return new LinkedHashSet<>(byName.values());
    }
}
