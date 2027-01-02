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

import java.io.Closeable;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import org.apache.camel.spi.Registry;
import org.apache.camel.util.IOHelper;

/**
 * Camel {@link Registry} that looks up beans in a {@link CitrusBeanRepository} first and then in the wrapped registry.
 * All bind operations go to the wrapped registry.
 * <p>
 * Used as supplier registry of a {@link org.apache.camel.support.DefaultRegistry}, which is searched right after the
 * bean repositories. Replacing that registry is a single reference update and therefore safe on a Camel context that is
 * already in use, whereas adding a bean repository breaks lookups that are in progress in other threads.
 */
public class CitrusBeanRegistry implements Registry, Closeable {

    private final CitrusBeanRepository citrusBeans;
    private final Registry delegate;

    public CitrusBeanRegistry(CitrusBeanRepository citrusBeans, Registry delegate) {
        this.citrusBeans = citrusBeans;
        this.delegate = delegate;
    }

    public CitrusBeanRepository getCitrusBeans() {
        return citrusBeans;
    }

    @Override
    public Object lookupByName(String name) {
        Object bean = citrusBeans.lookupByName(name);
        return bean != null ? bean : delegate.lookupByName(name);
    }

    @Override
    public <T> T lookupByNameAndType(String name, Class<T> type) {
        T bean = citrusBeans.lookupByNameAndType(name, type);
        return bean != null ? bean : delegate.lookupByNameAndType(name, type);
    }

    @Override
    public <T> Map<String, T> findByTypeWithName(Class<T> type) {
        Map<String, T> beans = new LinkedHashMap<>(citrusBeans.findByTypeWithName(type));
        beans.putAll(delegate.findByTypeWithName(type));
        return beans;
    }

    @Override
    public <T> Set<T> findByType(Class<T> type) {
        Set<T> beans = new LinkedHashSet<>(citrusBeans.findByType(type));
        beans.addAll(delegate.findByType(type));
        return beans;
    }

    @Override
    public <T> T findSingleByType(Class<T> type) {
        T bean = citrusBeans.findSingleByType(type);
        return bean != null ? bean : delegate.findSingleByType(type);
    }

    @Override
    public void bind(String id, Class<?> type, Object bean) {
        delegate.bind(id, type, bean);
    }

    @Override
    public void bind(String id, Class<?> type, Object bean, String initMethod, String destroyMethod) {
        delegate.bind(id, type, bean, initMethod, destroyMethod);
    }

    @Override
    public void bind(String id, Class<?> type, Supplier<Object> bean) {
        delegate.bind(id, type, bean);
    }

    @Override
    public void bind(String id, Class<?> type, Supplier<Object> bean, String initMethod, String destroyMethod) {
        delegate.bind(id, type, bean, initMethod, destroyMethod);
    }

    @Override
    public void bindAsPrototype(String id, Class<?> type, Supplier<Object> bean) {
        delegate.bindAsPrototype(id, type, bean);
    }

    @Override
    public void unbind(String id) {
        delegate.unbind(id);
    }

    @Override
    public void close() throws IOException {
        if (delegate instanceof Closeable closeable) {
            IOHelper.close(closeable);
        }
    }
}
