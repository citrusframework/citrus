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

/**
 * Validation of HTTP requests and responses against an OpenAPI specification.
 * <p>
 * The classes in this package and its sub-packages are derived from
 * <a href="https://github.com/atlassian/openapi-request-validator">com.atlassian.oai:openapi-request-validator-core</a>
 * 3.0.0, Copyright 2016 Atlassian Pty Ltd, licensed under the Apache License, Version 2.0.
 * The upstream project is not compatible with {@code com.networknt:json-schema-validator} 3.x, see
 * <a href="https://github.com/atlassian/openapi-request-validator/issues/21">atlassian/openapi-request-validator#21</a>.
 * <p>
 * Modifications by the Citrus project:
 * <ul>
 *     <li>moved from package {@code com.atlassian.oai.validator} to {@code org.citrusframework.openapi.validator}</li>
 *     <li>migrated to {@code com.networknt:json-schema-validator} 3.x, based on
 *     <a href="https://github.com/atlassian/openapi-request-validator/pull/24">atlassian/openapi-request-validator#24</a></li>
 *     <li>moved the message bundle to {@code org/citrusframework/openapi/validator/messages.properties}</li>
 *     <li>removed the unused {@code schema.ProcessingMessageConverter} as well as the unused resources
 *     {@code swagger/validation/default-levels.properties} and {@code swagger/validation/schema-validation.properties}</li>
 *     <li>removed {@code report.LevelLoader#defaultsLoader()}, which looked up a {@code default-levels.properties}
 *     in the classpath root instead of the (empty) upstream defaults</li>
 *     <li>replaced the jsr305 annotations {@code javax.annotation.Nonnull} and {@code Nullable} by
 *     {@code jakarta.annotation}, and removed the {@code package-info} files that only declared
 *     {@code @ParametersAreNonnullByDefault}</li>
 *     <li>{@code schema.SchemaValidator} throws a {@code CitrusRuntimeException} if a JSON schema cannot be constructed</li>
 * </ul>
 * Each derived file carries the original copyright notice and lists its modifications in the file header.
 * <p>
 * <b>This package and its sub-packages are internal to Citrus.</b> They are not part of the public API and may change
 * without notice and without deprecation between releases. Configure OpenAPI validation through the API in
 * {@code org.citrusframework.openapi.validation} instead.
 * <p>
 * Validation levels can still be configured as documented upstream, i.e. with a {@code swagger-validator.properties}
 * file on the classpath, a {@code .swagger-validator} file in the working directory or {@code swagger.*} system properties.
 */
package org.citrusframework.openapi.validator;
