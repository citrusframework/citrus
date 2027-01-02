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

import java.net.URISyntaxException;
import java.util.Objects;

import jakarta.xml.bind.JAXBContext;
import jakarta.xml.bind.JAXBException;
import org.apache.camel.CamelContext;
import org.apache.camel.NoSuchBeanException;
import org.apache.camel.impl.DefaultCamelContext;
import org.apache.camel.spi.Registry;
import org.apache.camel.support.DefaultRegistry;
import org.apache.camel.util.URISupport;
import org.citrusframework.camel.CamelSettings;
import org.citrusframework.camel.context.CamelReferenceResolver;
import org.citrusframework.camel.context.CitrusBeanRegistry;
import org.citrusframework.camel.context.CitrusBeanRepository;
import org.citrusframework.camel.endpoint.CamelEndpointConfiguration;
import org.citrusframework.context.TestContext;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.spi.ReferenceResolver;
import org.citrusframework.util.ClassLoaderHelper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Camel utilities.
 */
public class CamelUtils {

    private static final Logger logger = LoggerFactory.getLogger(CamelUtils.class);

    private static final Object CAMEL_CONTEXT_LOCK = new Object();

    private static final Object REGISTRY_LOCK = new Object();

    private static volatile JAXBContext context;

    /**
     * Creates new Camel JaxB context.
     * @return
     * @throws JAXBException
     */
    public static JAXBContext getJaxbContext() throws JAXBException {
        if (context == null) {
            synchronized (CamelUtils.class) {
                if (context == null) {
                    context = JAXBContext.newInstance("org.apache.camel:" +
                            "org.apache.camel.model:" +
                            "org.apache.camel.model.config:" +
                            "org.apache.camel.model.dataformat:" +
                            "org.apache.camel.model.language:" +
                            "org.apache.camel.model.loadbalancer:" +
                            "org.apache.camel.model.rest:" +
                            "org.apache.camel.model.transformer:" +
                            "org.apache.camel.model.validator:" +
                            "org.apache.camel.core.xml:" +
                            "org.apache.camel.spring.xml:" +
                            "org.apache.camel.model", ClassLoaderHelper.getClassLoader());
                }
            }
        }

        return context;
    }

    /**
     * Resolves endpoint uri with bean reference support, that resolves beans from Citrus context.
     */
    public static String resolveEndpointUri(TestContext context, CamelEndpointConfiguration endpointConfiguration) {
        String endpointUri;
        if (endpointConfiguration.getEndpointUri() != null) {
            endpointUri = context.replaceDynamicContentInString(endpointConfiguration.getEndpointUri()).trim();

            // check for bean references in endpoint uri
            if (endpointUri.contains("=#")) {
                CamelContext camelContext = resolveCamelContext(context.getReferenceResolver(), endpointConfiguration);
                if (camelContext != null) {
                    try {
                        URISupport.parseQuery(endpointUri).values().stream()
                                .filter(Objects::nonNull)
                                .filter(it -> it instanceof String)
                                .map(it -> it.toString().trim())
                                .filter(it -> it.startsWith("#"))
                                .map(it -> it.substring(1))
                                .forEach(beanRef -> {
                                    boolean missing;
                                    try {
                                        missing = camelContext.getRegistry().lookupByName(beanRef) == null;
                                    } catch (NoSuchBeanException e) {
                                        missing = true;
                                    }

                                    if (missing && context.getReferenceResolver().isResolvable(beanRef)) {
                                        logger.info("Propagating bean reference '{}' to Camel registry", beanRef);
                                        camelContext.getRegistry().bind(beanRef,
                                                context.getReferenceResolver().resolve(beanRef));
                                    }
                                });
                    } catch (URISyntaxException e) {
                        logger.warn("Failed to parse Camel endpoint uri", e);
                    }
                }
            }
        } else if (endpointConfiguration.getEndpoint() != null) {
            endpointUri = endpointConfiguration.getEndpoint().getEndpointUri();
        } else {
            throw new CitrusRuntimeException("Missing endpoint or endpointUri on Camel producer");
        }

        return endpointUri;
    }

    /**
     * Resolves Camel context from given Citrus test context.
     */
    public static CamelContext resolveCamelContext(ReferenceResolver referenceResolver,
                                                   CamelEndpointConfiguration endpointConfiguration) {
        CamelContext camelContext = findExistingCamelContext(referenceResolver, endpointConfiguration);
        if (camelContext == null) {
            synchronized (CAMEL_CONTEXT_LOCK) {
                camelContext = findExistingCamelContext(referenceResolver, endpointConfiguration);
                if (camelContext == null) {
                    camelContext = new DefaultCamelContext();
                    attachCitrusBeanRepository(camelContext, referenceResolver);
                    try {
                        camelContext.start();
                    } catch (Exception e) {
                        throw new IllegalStateException("Failed to start Camel context '%s'".formatted(CamelSettings.getContextName()), e);
                    }
                    if (referenceResolver != null) {
                        referenceResolver.bind(CamelSettings.getContextName(), camelContext);
                    }

                    // Bean repository was attached before the context was started
                    return camelContext;
                }
            }
        }

        attachCitrusBeanRepository(camelContext, referenceResolver);
        return camelContext;
    }

    private static CamelContext findExistingCamelContext(ReferenceResolver referenceResolver,
                                                         CamelEndpointConfiguration endpointConfiguration) {
        if (endpointConfiguration != null && endpointConfiguration.getCamelContext() != null) {
            return endpointConfiguration.getCamelContext();
        }
        if (referenceResolver instanceof CamelReferenceResolver camelReferenceResolver &&
                camelReferenceResolver.getCamelContext() != null) {
            return camelReferenceResolver.getCamelContext();
        }
        if (referenceResolver != null && referenceResolver.resolveAll(CamelContext.class).size() == 1) {
            return referenceResolver.resolve(CamelContext.class);
        }
        if (referenceResolver != null && referenceResolver.isResolvable(CamelSettings.getContextName(), CamelContext.class)) {
            return referenceResolver.resolve(CamelSettings.getContextName(), CamelContext.class);
        }
        return null;
    }

    /**
     * Attaches a {@link CitrusBeanRepository} to a {@link DefaultRegistry}-backed {@link CamelContext}
     * if one is not already registered, or updates the existing {@link CitrusBeanRepository} to point
     * to the unwrapped {@link ReferenceResolver}. Safe to call while other threads use the {@link CamelContext}.
     */
    public static void attachCitrusBeanRepository(CamelContext camelContext, ReferenceResolver referenceResolver) {
        if (camelContext == null || referenceResolver == null) {
            return;
        }
        ReferenceResolver targetResolver = CitrusBeanRepository.unwrap(referenceResolver);
        if (targetResolver == null) {
            return;
        }
        if (camelContext.getRegistry() instanceof DefaultRegistry defaultRegistry) {
            synchronized (REGISTRY_LOCK) {
                Registry supplierRegistry = defaultRegistry.getSupplierRegistry();
                if (supplierRegistry instanceof CitrusBeanRegistry citrusRegistry) {
                    CitrusBeanRepository citrusBeans = citrusRegistry.getCitrusBeans();
                    if (citrusBeans.getReferenceResolver() != targetResolver) {
                        citrusBeans.setReferenceResolver(targetResolver);
                    }
                    return;
                }

                // Do not use addBeanRepository() here, Camel may iterate the repositories in another thread
                defaultRegistry.setSupplierRegistry(
                        new CitrusBeanRegistry(new CitrusBeanRepository(targetResolver), supplierRegistry));
            }
        }
    }
}
