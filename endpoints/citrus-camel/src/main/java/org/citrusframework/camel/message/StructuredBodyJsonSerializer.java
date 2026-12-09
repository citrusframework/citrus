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

package org.citrusframework.camel.message;

/**
 * Pluggable SPI for serializing custom or driver-specific Camel payload objects into JSON strings
 * during inbound {@link CamelMessageConverter} conversion.
 *
 * <p>Implementations can be registered in any of three ways:
 * <ul>
 *     <li>As a bean in the Citrus {@link org.citrusframework.spi.ReferenceResolver} (e.g., via
 *     {@code @BindToRegistry} or a Spring {@code @Bean})</li>
 *     <li>Via Citrus resource path discovery under {@value #RESOURCE_PATH}</li>
 *     <li>Via Java {@link java.util.ServiceLoader} under
 *     {@code META-INF/services/org.citrusframework.camel.message.StructuredBodyJsonSerializer}</li>
 * </ul>
 */
public interface StructuredBodyJsonSerializer {

    /**
     * Resource lookup path for Citrus SPI discovery.
     */
    String RESOURCE_PATH = "META-INF/citrus/camel/json/serializer";

    /**
     * Returns {@code true} if this serializer handles the given value.
     */
    boolean supports(Object value);

    /**
     * Serializes the given value to a JSON string (a JSON object or array at top level,
     * or any valid JSON value fragment when nested inside a container).
     * Returning {@code null} declines conversion and falls back to the next serializer or default handling.
     */
    String toJson(Object value);

    /**
     * Execution priority when multiple serializers support the same value.
     * Lower values take precedence.
     */
    default int order() {
        return 0;
    }
}
