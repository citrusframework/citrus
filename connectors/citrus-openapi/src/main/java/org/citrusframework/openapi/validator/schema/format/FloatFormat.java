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
 * - migrated to com.networknt:json-schema-validator 3.x, based on atlassian/openapi-request-validator#24
 */
package org.citrusframework.openapi.validator.schema.format;

import com.networknt.schema.ExecutionContext;
import com.networknt.schema.SchemaContext;
import com.networknt.schema.format.Format;
import com.networknt.schema.utils.JsonType;
import com.networknt.schema.utils.TypeFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.NumericNode;

import java.math.BigDecimal;

public class FloatFormat implements Format {
    @Override
    public String getName() {
        return "float";
    }

    @Override
    public String getMessageKey() {
        return "format.float";
    }

    @Override
    public boolean matches(final ExecutionContext executionContext, final SchemaContext schemaContext, final JsonNode value) {
        final JsonType nodeType = TypeFactory.getValueNodeType(value, schemaContext.getSchemaRegistryConfig());

        if (nodeType != JsonType.NUMBER) {
            return true;
        }

        final NumericNode numericValue = (NumericNode) value;

        if (numericValue.isNaN()) {
            return false;
        }

        final BigDecimal dec = numericValue.decimalValue();
        // Derive the float from the decimal: BigDecimal#floatValue() yields Infinity on overflow,
        // whereas NumericNode#floatValue() throws in Jackson 3 when the value is out of float range.
        final float f = dec.floatValue();
        if (Float.isInfinite(f) || Float.isNaN(f)) {
            return false;
        }

        final String original = String.valueOf(dec);
        final String parsed = String.valueOf(f);

        return original.equals(parsed);
    }
}
