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

package org.citrusframework.camel.endpoint;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

import org.apache.camel.CamelContext;
import org.citrusframework.camel.CamelSettings;
import org.citrusframework.camel.message.kamelet.KameletProcessor;
import org.citrusframework.camel.message.kamelet.KameletPropertyValidator;

/**
 * Builder for creating Kamelet-backed Camel endpoints and processors.
 * Collects the Kamelet name and parameters, validates required properties
 * against the Kamelet definition, and produces either a {@link CamelEndpoint}
 * or a {@link KameletProcessor.Builder}.
 */
public class KameletEndpointBuilder {

    private final String kameletName;
    private final Map<String, Object> parameters = new LinkedHashMap<>();
    private CamelContext camelContext;

    public KameletEndpointBuilder(String kameletName) {
        this.kameletName = kameletName;
    }

    public KameletEndpointBuilder parameter(String name, Object value) {
        this.parameters.put(name, value);
        return this;
    }

    public KameletEndpointBuilder camelContext(CamelContext camelContext) {
        this.camelContext = camelContext;
        return this;
    }

    /**
     * Builds an asynchronous {@link CamelEndpoint} backed by this Kamelet.
     */
    public CamelEndpoint asEndpoint() {
        return asEndpoint(false);
    }

    /**
     * Builds a {@link CamelEndpoint} backed by this Kamelet.
     * @param inOut if true, creates a synchronous (request-reply) endpoint
     */
    public CamelEndpoint asEndpoint(boolean inOut) {
        validate();

        String kameletUri = buildKameletUri();

        if (inOut) {
            CamelSyncEndpointConfiguration endpointConfiguration = new CamelSyncEndpointConfiguration();
            endpointConfiguration.setCamelContext(camelContext);
            endpointConfiguration.setEndpointUri(kameletUri);
            endpointConfiguration.setTimeout(CamelSettings.getTimeout());
            return new CamelSyncEndpoint(endpointConfiguration);
        } else {
            CamelEndpointConfiguration endpointConfiguration = new CamelEndpointConfiguration();
            endpointConfiguration.setCamelContext(camelContext);
            endpointConfiguration.setEndpointUri(kameletUri);
            endpointConfiguration.setTimeout(CamelSettings.getTimeout());
            return new CamelEndpoint(endpointConfiguration);
        }
    }

    /**
     * Creates a {@link KameletProcessor.Builder} for using this Kamelet as a message processor.
     */
    public KameletProcessor.Builder asProcessor() {
        validate();

        KameletProcessor.Builder builder = KameletProcessor.Builder.forKamelet(kameletName);
        if (camelContext != null) {
            builder.camelContext(camelContext);
        }
        parameters.forEach(builder::parameter);
        return builder;
    }

    /**
     * Builds the Kamelet URI string.
     */
    public String buildKameletUri() {
        StringBuilder uri = new StringBuilder("kamelet:").append(kameletName);
        if (!parameters.isEmpty()) {
            uri.append("?");
            uri.append(parameters.entrySet().stream()
                    .map(e -> e.getKey() + "=" + e.getValue())
                    .collect(Collectors.joining("&")));
        }
        return uri.toString();
    }

    /**
     * Validates that all required Kamelet properties are present.
     */
    public void validate() {
        KameletPropertyValidator.validate(kameletName, parameters);
    }
}
