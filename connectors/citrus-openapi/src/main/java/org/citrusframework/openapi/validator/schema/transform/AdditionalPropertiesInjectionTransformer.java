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
package org.citrusframework.openapi.validator.schema.transform;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * Transformer that injects `additionalProperties: false` into the nodes in the schema tree if additional properties validation is enabled.
 * <p>
 * Won't affect any node that already has `additionalProperties` set.
 * <p>
 * <strong>OAS 3.1 closed-schema interaction:</strong> when a schema declares
 * {@code unevaluatedProperties} (a JSON Schema 2020-12 keyword used by OAS 3.1
 * to express closed-schema semantics across {@code allOf}/{@code anyOf}/{@code oneOf}
 * compositions), this transformer skips injection on that subtree's composition
 * branches. Otherwise the injected {@code additionalProperties: false} on each
 * branch would reject any property declared in a sibling branch, causing valid
 * payloads to fail before {@code unevaluatedProperties} ever runs.
 */
public class AdditionalPropertiesInjectionTransformer extends SchemaTransformer {

    private static final String UNEVALUATED_PROPERTIES_FIELD = "unevaluatedProperties";

    private static final AdditionalPropertiesInjectionTransformer INSTANCE = new AdditionalPropertiesInjectionTransformer();

    public static AdditionalPropertiesInjectionTransformer getInstance() {
        return INSTANCE;
    }

    @Override
    public void apply(final JsonNode schemaObject, final SchemaTransformationContext context) {
        if (schemaObject == null || !context.isAdditionalPropertiesValidationEnabled()) {
            return;
        }

        if (!hasAdditionalFieldSet(schemaObject) && !hasDiscriminatorField(schemaObject) && hasPropertiesField(schemaObject)) {
            disableAdditionalProperties((ObjectNode) schemaObject);
        }

        // 3.1 closed-schema guard: when this node uses unevaluatedProperties,
        // its composition branches will be evaluated as part of the
        // unevaluated-analysis pass. Injecting additionalProperties:false into
        // each branch would generate spurious failures because each branch only
        // declares its own properties, not its siblings'. Recursing into nested
        // properties is still safe — they are independent subtrees.
        if (hasUnevaluatedPropertiesField(schemaObject)) {
            properties(schemaObject).forEachRemaining(child -> apply(child, context));
            return;
        }

        applyToChildSchemas(schemaObject, child -> apply(child, context));
    }

    private static boolean hasUnevaluatedPropertiesField(final JsonNode n) {
        return n != null && n.has(UNEVALUATED_PROPERTIES_FIELD);
    }
}
