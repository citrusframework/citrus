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

package org.citrusframework.spring.xml;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import jakarta.xml.bind.JAXBContext;
import jakarta.xml.bind.JAXBElement;
import jakarta.xml.bind.JAXBException;
import jakarta.xml.bind.Unmarshaller;

import org.citrusframework.endpoint.Endpoint;
import org.citrusframework.spi.ReferenceResolver;
import org.citrusframework.spi.SimpleReferenceResolver;
import org.citrusframework.spring.context.SpringBeanReferenceResolver;
import org.citrusframework.xml.actions.ExpectTimeout;
import org.citrusframework.xml.actions.Receive;
import org.citrusframework.xml.actions.Send;
import org.citrusframework.xml.actions.XmlTestActionBuilder;
import org.springframework.beans.factory.BeanCreationException;
import org.springframework.beans.factory.BeanFactoryUtils;
import org.springframework.context.ApplicationContext;
import org.springframework.util.StringUtils;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

/** Shared JAXB and Spring reference support for Citrus XML beans. */
public final class SpringXmlBeanSupport {

    private static final ConcurrentHashMap<Class<?>, JAXBContext> ACTION_CONTEXTS = new ConcurrentHashMap<>();

    private SpringXmlBeanSupport() {
    }

    public record UnmarshaledBean<T>(T value, List<Object> endpointAwareActions) {
    }

    public static JAXBContext createJaxbContext() {
        try {
            return JAXBContext.newInstance("org.citrusframework.xml:org.citrusframework.xml.actions:org.citrusframework.xml.container");
        } catch (JAXBException e) {
            throw new BeanCreationException("Failed to create Citrus XML JAXB context", e);
        }
    }

    public static <T> UnmarshaledBean<T> unmarshal(Element element, JAXBContext jaxbContext, Class<T> expectedType) {
        List<Object> endpointAwareActions = new ArrayList<>();
        Unmarshaller.Listener listener = new Unmarshaller.Listener() {
            @Override
            public void afterUnmarshal(Object target, Object parent) {
                if (target instanceof Send || target instanceof Receive || target instanceof ExpectTimeout) {
                    endpointAwareActions.add(target);
                }
            }
        };

        try {
            Unmarshaller unmarshaller = jaxbContext.createUnmarshaller();
            unmarshaller.setListener(listener);

            Object value = null;
            JAXBException coreFailure = null;
            try {
                value = unwrap(unmarshaller.unmarshal(element));
            } catch (JAXBException e) {
                coreFailure = e;
            }

            if (coreFailure != null || value instanceof Node) {
                var actionBuilder = XmlTestActionBuilder.lookup(element.getLocalName(), element.getNamespaceURI());
                if (actionBuilder.isEmpty()) {
                    if (coreFailure != null) {
                        throw coreFailure;
                    }
                    throw new BeanCreationException("Unrecognized Citrus XML element '" + element.getTagName() + "'");
                }
                endpointAwareActions.clear();
                value = unmarshalAction(element, actionBuilder.get().getClass(), listener);
            }

            if (!expectedType.isInstance(value)) {
                throw new BeanCreationException("Expected " + expectedType.getName()
                        + " when unmarshalling Citrus XML element '" + element.getTagName() + "'");
            }
            return new UnmarshaledBean<>(expectedType.cast(value), List.copyOf(endpointAwareActions));
        } catch (JAXBException e) {
            throw new BeanCreationException("Failed to unmarshal Citrus XML element '" + element.getTagName() + "'", e);
        }
    }

    private static Object unwrap(Object value) {
        return value instanceof JAXBElement<?> element ? element.getValue() : value;
    }

    private static Object unmarshalAction(Element element, Class<?> actionType, Unmarshaller.Listener listener) throws JAXBException {
        JAXBContext actionContext = ACTION_CONTEXTS.computeIfAbsent(actionType, type -> {
            try {
                return JAXBContext.newInstance(type);
            } catch (JAXBException e) {
                throw new BeanCreationException("Failed to create JAXB context for action " + type.getName(), e);
            }
        });

        Unmarshaller unmarshaller = actionContext.createUnmarshaller();
        unmarshaller.setListener(listener);
        return unmarshaller.unmarshal(element, actionType).getValue();
    }

    public static ReferenceResolver createReferenceResolver(ApplicationContext applicationContext) {
        return createReferenceResolver(applicationContext, null);
    }

    public static ReferenceResolver createReferenceResolver(ApplicationContext applicationContext, ReferenceResolver fallback) {
        return createReferenceResolver(applicationContext, fallback, new SimpleReferenceResolver());
    }

    public static ReferenceResolver createReferenceResolver(ApplicationContext applicationContext, ReferenceResolver fallback,
                                                              SimpleReferenceResolver localRegistry) {
        return new HierarchicalSpringReferenceResolver(applicationContext, fallback, localRegistry);
    }

    public static void resolveSpringEndpoints(List<Object> endpointAwareActions, ApplicationContext applicationContext) {
        for (Object action : endpointAwareActions) {
            switch (action) {
                case Send send -> {
                    Endpoint endpoint = findSpringEndpoint(send.getEndpoint(), applicationContext);
                    if (endpoint != null) {
                        send.setEndpoint(endpoint);
                    }
                }
                case Receive receive -> {
                    Endpoint endpoint = findSpringEndpoint(receive.getEndpoint(), applicationContext);
                    if (endpoint != null) {
                        receive.setEndpoint(endpoint);
                    }
                }
                case ExpectTimeout timeout -> {
                    Endpoint endpoint = findSpringEndpoint(timeout.getEndpoint(), applicationContext);
                    if (endpoint != null) {
                        timeout.setEndpoint(endpoint);
                    }
                }
                case null, default -> {
                }
            }
        }
    }

    private static Endpoint findSpringEndpoint(String endpointUri, ApplicationContext applicationContext) {
        if (StringUtils.hasText(endpointUri) && !endpointUri.contains(":") && !endpointUri.contains("${")
                && applicationContext.containsBean(endpointUri) && applicationContext.isTypeMatch(endpointUri, Endpoint.class)) {
            return applicationContext.getBean(endpointUri, Endpoint.class);
        }
        return null;
    }

    private static class HierarchicalSpringReferenceResolver extends SpringBeanReferenceResolver {

        private final SimpleReferenceResolver localRegistry;
        private final ReferenceResolver fallback;

        HierarchicalSpringReferenceResolver(ApplicationContext applicationContext, ReferenceResolver fallback,
                                            SimpleReferenceResolver localRegistry) {
            super(applicationContext);
            this.fallback = fallback;
            this.localRegistry = localRegistry;
            if (fallback != null) {
                super.setFallback(fallback);
            }
        }

        @Override
        public void bind(String name, Object value) {
            localRegistry.bind(name, value);
        }

        @Override
        public boolean isResolvable(String name) {
            return localRegistry.isResolvable(name) || super.isResolvable(name);
        }

        @Override
        public boolean isResolvable(Class<?> type) {
            return localRegistry.isResolvable(type)
                    || BeanFactoryUtils.beanNamesForTypeIncludingAncestors(getApplicationContext(), type).length > 0
                    || super.isResolvable(type);
        }

        @Override
        public boolean isResolvable(String name, Class<?> type) {
            ApplicationContext applicationContext = getApplicationContext();
            return localRegistry.isResolvable(name, type)
                    || applicationContext.containsBean(name) && applicationContext.isTypeMatch(name, type)
                    || super.isResolvable(name, type);
        }

        @Override
        public Object resolve(String name) {
            return localRegistry.isResolvable(name) ? localRegistry.resolve(name) : super.resolve(name);
        }

        @Override
        public <T> T resolve(Class<T> type) {
            return localRegistry.isResolvable(type) ? localRegistry.resolve(type) : super.resolve(type);
        }

        @Override
        public <T> T resolve(String name, Class<T> type) {
            if (localRegistry.isResolvable(name, type)) {
                return localRegistry.resolve(name, type);
            }

            ApplicationContext applicationContext = getApplicationContext();
            if (applicationContext.containsBean(name) && applicationContext.isTypeMatch(name, type)) {
                return applicationContext.getBean(name, type);
            }

            if (fallback != null && fallback.isResolvable(name, type)) {
                return fallback.resolve(name, type);
            }

            return super.resolve(name, type);
        }

        @Override
        public <T> Map<String, T> resolveAll(Class<T> type) {
            Map<String, T> beans = new LinkedHashMap<>();
            if (fallback != null) {
                beans.putAll(fallback.resolveAll(type));
            }
            beans.putAll(BeanFactoryUtils.beansOfTypeIncludingAncestors(getApplicationContext(), type));
            beans.putAll(localRegistry.resolveAll(type));

            if (beans.isEmpty()) {
                beans.putAll(super.resolveAll(type));
            }
            return beans;
        }

        @Override
        public void destroy() {
            localRegistry.destroy();
        }
    }
}
