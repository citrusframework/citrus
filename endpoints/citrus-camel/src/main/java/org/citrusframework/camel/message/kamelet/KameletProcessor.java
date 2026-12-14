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

package org.citrusframework.camel.message.kamelet;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.apache.camel.CamelContext;
import org.apache.camel.Exchange;
import org.apache.camel.Processor;
import org.apache.camel.builder.RouteBuilder;
import org.citrusframework.camel.dsl.CamelContextAware;
import org.citrusframework.camel.message.CamelMessageProcessor;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.message.processor.camel.CamelKameletProcessorBuilder;
import org.citrusframework.spi.ReferenceResolver;
import org.citrusframework.spi.ReferenceResolverAware;

/**
 * Message processor that routes messages through a Kamelet action.
 * Creates a temporary route that sends the exchange to the Kamelet endpoint,
 * then removes the route after processing.
 */
public class KameletProcessor extends CamelMessageProcessor {

    public KameletProcessor(CamelContext camelContext, Processor processor) {
        super(camelContext, processor);
    }

    /**
     * Fluent builder.
     */
    public static class Builder
            extends CamelMessageProcessor.CamelMessageProcessorBuilder<KameletProcessor, Builder>
            implements CamelKameletProcessorBuilder<KameletProcessor, Builder>,
            ReferenceResolverAware, CamelContextAware<Builder> {

        private String kameletName;
        private final Map<String, Object> parameters = new LinkedHashMap<>();
        private String routeId = "citrus-kamelet-" + UUID.randomUUID();

        public static Builder forKamelet(String name) {
            Builder builder = new Builder();
            builder.kameletName = name;
            return builder;
        }

        @Override
        public Builder kamelet(String name) {
            this.kameletName = name;
            return this;
        }

        @Override
        public Builder parameter(String name, Object value) {
            this.parameters.put(name, value);
            return this;
        }

        public Builder routeId(String id) {
            this.routeId = id;
            return this;
        }

        @Override
        public KameletProcessor doBuild() {
            if (kameletName == null || kameletName.isBlank()) {
                throw new CitrusRuntimeException("Missing Kamelet name for Kamelet processor");
            }

            KameletPropertyValidator.validate(kameletName, parameters);

            String kameletUri = buildKameletUri();
            RouteBuilder routeBuilder = new RouteBuilder(camelContext) {
                @Override
                public void configure() {
                    from("direct:" + routeId)
                            .routeId(routeId)
                            .to(kameletUri);
                }
            };

            try {
                camelContext.addRoutes(routeBuilder);
            } catch (Exception e) {
                throw new CitrusRuntimeException(
                        "Failed to create Kamelet route for '%s'".formatted(kameletName), e);
            }

            return new KameletProcessor(camelContext, new KameletRouteProcessor(routeId, routeBuilder));
        }

        private String buildKameletUri() {
            StringBuilder uri = new StringBuilder("kamelet:").append(kameletName);
            if (!parameters.isEmpty()) {
                uri.append("?");
                uri.append(parameters.entrySet().stream()
                        .map(e -> e.getKey() + "=" + e.getValue())
                        .collect(Collectors.joining("&")));
            }
            return uri.toString();
        }
    }

    private record KameletRouteProcessor(String routeId, RouteBuilder routeBuilder) implements Processor {

        @Override
        public void process(Exchange exchange) throws Exception {
            try (var producerTemplate = routeBuilder.getContext().createProducerTemplate()) {
                producerTemplate.send("direct:" + routeId, exchange);
            } finally {
                routeBuilder.getContext().removeRoute(routeId);
            }
        }
    }
}
