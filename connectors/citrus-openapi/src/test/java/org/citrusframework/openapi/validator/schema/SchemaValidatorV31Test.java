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
package org.citrusframework.openapi.validator.schema;

import org.citrusframework.openapi.validator.report.MessageResolver;
import io.swagger.parser.OpenAPIParser;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.SpecVersion;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.parser.core.models.ParseOptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.citrusframework.openapi.validator.util.ValidatorTestUtil.assertFail;
import static org.citrusframework.openapi.validator.util.ValidatorTestUtil.assertFailWithoutContext;
import static org.citrusframework.openapi.validator.util.ValidatorTestUtil.assertPass;

public class SchemaValidatorV31Test {

    private final String apiWithPathRef = "/org/citrusframework/openapi/validator/oai/v31/api-with-path-ref.yaml";
    private final String apiWithMultiSchema = "/org/citrusframework/openapi/validator/oai/v31/api-with-multi-schema.yaml";

    private final SchemaValidator schemaValidatorWithPathRef = validator(apiWithPathRef);
    private final SchemaValidator schemaValidatorWithMultiSchema = validator(apiWithMultiSchema);

    private OpenAPI parserWithPathRef;
    private OpenAPI parserWithMultiSchema;

    @BeforeEach
    public void setup() {
        final ParseOptions parseOptions = new ParseOptions();
        parseOptions.setResolve(true);
        parseOptions.setResolveFully(true);
        parserWithPathRef = new OpenAPIParser().readLocation(apiWithPathRef, null, parseOptions).getOpenAPI();
        parserWithMultiSchema = new OpenAPIParser().readLocation(apiWithMultiSchema, null, parseOptions).getOpenAPI();
    }

    @Test
    public void validate_pathParameter_withRef_shouldPass() {
        final String value = "admin";
        final Schema schema = parserWithPathRef.getPaths().get("/reports/{reportType}").getGet().getParameters().get(0).getSchema();
        assertPass(schemaValidatorWithPathRef.validate(value, schema, "prefix"));
    }

    @Test
    public void validate_pathParameter_withRef_shouldFail() {
        final String value = "user";
        final Schema schema = parserWithPathRef.getPaths().get("/reports/{reportType}").getGet().getParameters().get(0).getSchema();
        assertFail(schemaValidatorWithPathRef.validate(value, schema, "prefix"));
    }

    @Test
    public void validate_pathParameter_withMultiSchema_withRef_havingValidIntValue_shouldPass() {
        final String reportIdSchemaValue1 = "1";
        final String reportIdSchemaValue2 = "9";
        final String reportIdSchemaValue3 = "5";

        final Schema reportIdSchema = parserWithMultiSchema.getPaths().get("/reports/{reportId}/{detailedView}").getGet().getParameters().get(0).getSchema();
        assertPass(schemaValidatorWithMultiSchema.validate(reportIdSchemaValue1, reportIdSchema, "prefix"));
        assertPass(schemaValidatorWithMultiSchema.validate(reportIdSchemaValue2, reportIdSchema, "prefix"));
        assertPass(schemaValidatorWithMultiSchema.validate(reportIdSchemaValue3, reportIdSchema, "prefix"));
    }

    @Test
    public void validate_pathParameter_withMultiSchema_withRef_havingInvalidIntValue_shouldFail() {
        final String reportIdSchemaValue1 = "10";
        final String reportIdSchemaValue2 = "0";

        final Schema reportIdSchema = parserWithMultiSchema.getPaths().get("/reports/{reportId}/{detailedView}").getGet().getParameters().get(0).getSchema();
        assertFail(schemaValidatorWithMultiSchema.validate(reportIdSchemaValue1, reportIdSchema, "prefix"));
        assertFail(schemaValidatorWithMultiSchema.validate(reportIdSchemaValue2, reportIdSchema, "prefix"));
    }

    @Test
    public void validate_pathParameter_withMultiSchema_withRef_shouldPass() {
        final String detailedViewSchemaValue1 = "1";
        final String detailedViewSchemaValue2 = "true";
        final String detailedViewSchemaValue3 = "default";

        final Schema detailedViewSchema = parserWithMultiSchema.getPaths().get("/reports/{reportId}/{detailedView}").getGet().getParameters().get(1).getSchema();

        assertPass(schemaValidatorWithMultiSchema.validate(detailedViewSchemaValue1, detailedViewSchema, "prefix"));
        assertPass(schemaValidatorWithMultiSchema.validate(detailedViewSchemaValue2, detailedViewSchema, "prefix"));
        assertPass(schemaValidatorWithMultiSchema.validate(detailedViewSchemaValue3, detailedViewSchema, "prefix"));
    }

    @Test
    public void validate_pathParameter_withMultiSchema_withRef_havingValidBoolValue_shouldPass() {
        final String includeSummarySchemaValue1 = "true";
        final String includeSummarySchemaValue2 = "false";

        final Schema includeSummarySchema = parserWithMultiSchema.getPaths().get("/reports/{reportId}/{detailedView}").getGet().getParameters().get(2).getSchema();

        assertPass(schemaValidatorWithMultiSchema.validate(includeSummarySchemaValue1, includeSummarySchema, "prefix"));
        assertPass(schemaValidatorWithMultiSchema.validate(includeSummarySchemaValue2, includeSummarySchema, "prefix"));
    }

    @Test
    public void validate_pathParameter_withMultiSchema_withRef_havingInvalidBoolValue_shouldFail() {
        final String includeSummarySchemaValue1 = "test";

        final Schema includeSummarySchema = parserWithMultiSchema.getPaths().get("/reports/{reportId}/{detailedView}").getGet().getParameters().get(2).getSchema();

        assertFailWithoutContext(schemaValidatorWithMultiSchema.validate(includeSummarySchemaValue1, includeSummarySchema, "prefix"), "validation.prefix.schema.invalidJson");
    }

    @Test
    public void validate_exclusiveMaximum() {
        final var openAPI = new OpenAPI(SpecVersion.V31);
        final var schemaValidator = new SchemaValidator(openAPI, new MessageResolver());
        final var schema = new IntegerSchema();
        schema.exclusiveMaximumValue(BigDecimal.valueOf(10));

        final var res = schemaValidator.validate("10", schema, "request");
        assertFail(res, "validation.request.schema.exclusiveMaximum");
    }

    private SchemaValidator validator(final String api) {
        final ParseOptions parseOptions = new ParseOptions();
        parseOptions.setResolve(true);
        return new SchemaValidator(new OpenAPIParser().readLocation(api, null, parseOptions).getOpenAPI(), new MessageResolver());
    }
}
