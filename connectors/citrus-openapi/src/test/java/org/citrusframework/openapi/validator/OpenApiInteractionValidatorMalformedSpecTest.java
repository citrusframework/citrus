/*
 * Copyright 2016 Atlassian Pty Ltd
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
 *
 * Derived from com.atlassian.oai:openapi-request-validator-core 3.0.0
 * (https://github.com/atlassian/openapi-request-validator).
 * Modified by the Citrus project:
 * - moved from package com.atlassian.oai.validator to org.citrusframework.openapi.validator
 */
package org.citrusframework.openapi.validator;

import org.junit.jupiter.api.Test;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasProperty;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class OpenApiInteractionValidatorMalformedSpecTest {

    @Test
    public void givesReasonableError_whenEmptyString_whenUnknownSourceType() {
        final var exception = assertThrows(IllegalArgumentException.class, () ->
            OpenApiInteractionValidator.createFor("").build()
        );
        assertThat(exception.getMessage(), containsString("A specification URL or payload is required"));
    }

    @Test
    public void givesReasonableError_whenUnknownFile_whenUnknownSourceType() {
        assertThrows(OpenApiInteractionValidator.ApiLoadException.class, () ->
            OpenApiInteractionValidator.createFor("file://unknown").build()
        );
    }

    @Test
    public void givesReasonableError_whenEmptyJson_whenUnknownSourceType() {
        assertThrows(OpenApiInteractionValidator.ApiLoadException.class, () ->
            OpenApiInteractionValidator.createFor("{}").build()
        );
    }

    @Test
    public void givesReasonableError_whenMalformedJson_whenUnknownSourceType() {
        assertThrows(OpenApiInteractionValidator.ApiLoadException.class, () ->
            OpenApiInteractionValidator.createFor("{foo").build()
        );
    }

    @Test
    public void givesReasonableError_whenInvalidOAI3_whenUnknownSourceType() {
        final var exception = assertThrows(OpenApiInteractionValidator.ApiLoadException.class, () ->
            OpenApiInteractionValidator.createFor("/org/citrusframework/openapi/validator/oai/v3/api-malformed.yaml").build()
        );
        assertThat(exception, hasProperty("parseMessages", hasSize(1)));
    }

    @Test
    public void givesReasonableError_whenInvalidSwagger2_whenUnknownSourceType() {
        final var exception = assertThrows(OpenApiInteractionValidator.ApiLoadException.class, () ->
            OpenApiInteractionValidator.createFor("/org/citrusframework/openapi/validator/oai/v2/api-malformed.json").build()
        );
        assertThat(exception, hasProperty("parseMessages", hasSize(1)));
    }

    @Test
    public void givesReasonableError_whenEmptyString_whenUrlSource() {
        final var exception = assertThrows(IllegalArgumentException.class, () ->
            OpenApiInteractionValidator.createForSpecificationUrl("").build()
        );
        assertThat(exception.getMessage(), containsString("A specification URL is required"));
    }

    @Test
    public void givesReasonableError_whenEmptyString_whenInlineSource() {
        final var exception = assertThrows(IllegalArgumentException.class, () ->
            OpenApiInteractionValidator.createForInlineApiSpecification("").build()
        );
        assertThat(exception.getMessage(), containsString("A specification payload is required"));
    }

    @Test
    public void givesReasonableError_whenUnknownFile() {
        assertThrows(OpenApiInteractionValidator.ApiLoadException.class, () ->
            OpenApiInteractionValidator.createForSpecificationUrl("file:/unknown.txt").build()
        );
    }

    @Test
    public void givesReasonableError_whenEmptyJson() {
        assertThrows(OpenApiInteractionValidator.ApiLoadException.class, () ->
            OpenApiInteractionValidator.createForInlineApiSpecification("{}").build()
        );
    }

    @Test
    public void givesReasonableError_whenMalformedJson() {
        assertThrows(OpenApiInteractionValidator.ApiLoadException.class, () ->
            OpenApiInteractionValidator.createForInlineApiSpecification("{foo").build()
        );
    }

    @Test
    public void givesReasonableError_whenInvalidOAI3() {
        final var exception = assertThrows(OpenApiInteractionValidator.ApiLoadException.class, () ->
            OpenApiInteractionValidator.createForSpecificationUrl("/org/citrusframework/openapi/validator/oai/v3/api-malformed.yaml").build()
        );
        assertThat(exception, hasProperty("parseMessages", hasSize(1)));
    }

    @Test
    public void givesReasonableError_whenInvalidSwagger2() {
        final var exception = assertThrows(OpenApiInteractionValidator.ApiLoadException.class, () ->
            OpenApiInteractionValidator.createForSpecificationUrl("/org/citrusframework/openapi/validator/oai/v2/api-malformed.json").build()
        );
        assertThat(exception, hasProperty("parseMessages", hasSize(1)));
    }

}
