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

import org.citrusframework.openapi.validator.model.Request;
import org.citrusframework.openapi.validator.model.SimpleRequest;
import org.citrusframework.openapi.validator.report.ValidationReport;
import org.junit.jupiter.api.Test;

import static org.citrusframework.openapi.validator.util.ValidatorTestUtil.assertFail;
import static org.citrusframework.openapi.validator.util.ValidatorTestUtil.assertPass;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class OpenAPIV3RequestExplodedParamValidationTest {

    private final OpenApiInteractionValidator openApi3Validator =
            OpenApiInteractionValidator.createForSpecificationUrl("/org/citrusframework/openapi/validator/oai/v3/api-exploded-query-params.yaml").build();

    private static SimpleRequest buildValidBuildsRequest() {
        return SimpleRequest.Builder
                .get("/api/builds")
                .withQueryParam("sinceBuild", "someBuild")
                .withContentType("application/json")
                .build();
    }

    private static SimpleRequest buildInvalidBuildsRequest() {
        return SimpleRequest.Builder
                .get("/api/builds")
                .withQueryParam("since", "someString")
                .withContentType("application/json")
                .build();
    }

    private static SimpleRequest buildInvalidMoreBuildsRequest() {
        return SimpleRequest.Builder
                .get("/api/more-builds")
                .withQueryParam("sinceBuild", "someBuild")
                .withQueryParam("since", "2021-01-01")
                .withContentType("application/json")
                .build();
    }

    private static SimpleRequest buildValidMoreBuildsRequest() {
        return SimpleRequest.Builder
                .get("/api/more-builds")
                .withQueryParam("sinceBuild", "someBuild")
                .withQueryParam("since", "2021-01-01")
                .withQueryParam("maxBuilds", "10")
                .withContentType("application/json")
                .build();
    }

    private static SimpleRequest buildValidBuildsWithRefRequest() {
        return SimpleRequest.Builder
                .get("/api/builds-with-ref")
                .withQueryParam("since", "2021-01-01")
                .withQueryParam("maxBuilds", "10")
                .withContentType("application/json")
                .build();
    }

    private static SimpleRequest buildValidQueryParameterRequiredTrue() {
        return SimpleRequest.Builder
                .get("/api/query-parameter-required-true")
                .withContentType("application/json")
                .withQueryParam("from", "2021-01-01")
                .withQueryParam("to", "2021-01-02")
                .build();
    }

    private static SimpleRequest buildInvalidValidQueryParameterRequiredTrueBothMissing() {
        return SimpleRequest.Builder
                .get("/api/query-parameter-required-true")
                .withContentType("application/json")
                .build();
    }

    private static SimpleRequest buildInvalidValidQueryParameterRequiredTrueOneMissing() {
        return SimpleRequest.Builder
                .get("/api/query-parameter-required-true")
                .withContentType("application/json")
                .withQueryParam("from", "2021-01-01")
                .build();
    }

    private static SimpleRequest buildValidQueryParameterRequiredFalseBothProvided() {
        return SimpleRequest.Builder
                .get("/api/query-parameter-required-false")
                .withContentType("application/json")
                .withQueryParam("from", "2021-01-01")
                .withQueryParam("to", "2021-01-02")
                .build();
    }

    private static SimpleRequest buildValidQueryParameterRequiredFalseBothMissing() {
        return SimpleRequest.Builder
                .get("/api/query-parameter-required-false")
                .withContentType("application/json")
                .build();
    }

    private static SimpleRequest buildInvalidQueryParameterRequiredFalse() {
        return SimpleRequest.Builder
                .get("/api/query-parameter-required-false")
                .withContentType("application/json")
                .withQueryParam("from", "2021-01-01")
                .build();
    }

    private static SimpleRequest buildInvalidBuildsWithRefRequest() {
        return SimpleRequest.Builder
                .get("/api/builds-with-ref")
                .withQueryParam("maxBuilds", "10")
                .withContentType("application/json")
                .build();
    }

    private static SimpleRequest buildValidRequestWithArrayQueryParams() {
        return SimpleRequest.Builder
            .get("/api/data")
            .withQueryParam("id", "1")
            .withQueryParam("outcomes", "SUCCESS", "FAILURE", "SKIPPED")
            .withContentType("application/json")
            .build();
    }

    private static SimpleRequest buildInvalidRequestWithArrayQueryParams() {
        return SimpleRequest.Builder
            .get("/api/data")
            .withQueryParam("id", "1")
            .withQueryParam("outcomes", "SUCCESS", "FAILURE", "SKIPPED", "INVALID-OUTCOME")
            .withContentType("application/json")
            .build();
    }

    @Test
    public void valid_OpenApi3() {
        // given:
        final Request request = buildValidBuildsRequest();

        // when:
        final ValidationReport result = openApi3Validator.validateRequest(request);

        // then:
        assertPass(result);
        assertTrue(result.getMessages().isEmpty());
    }

    @Test
    public void valid_arrayQueryParam_OpenApi3() {
        // given:
        final Request request = buildValidRequestWithArrayQueryParams();

        // when:
        final ValidationReport result = openApi3Validator.validateRequest(request);

        // then:
        assertPass(result);
        assertTrue(result.getMessages().isEmpty());
    }

    @Test
    public void invalid_arrayQueryParam_OpenApi3() {
        // given:
        final Request request = buildInvalidRequestWithArrayQueryParams();

        // when:
        final ValidationReport result = openApi3Validator.validateRequest(request);

        // then:
        assertFail(result, "validation.request.parameter.schema.enum");
    }
    
    @Test
    public void invalid_OpenApi3() {
        // given:
        final Request request = buildInvalidBuildsRequest();

        // when:
        final ValidationReport result = openApi3Validator.validateRequest(request);

        // then:
        assertFail(result, "validation.request.parameter.schema.format.date");
    }

    @Test
    public void invalid_missing_required_param_OpenApi3() {
        // given:
        final Request request = buildInvalidMoreBuildsRequest();

        // when:
        final ValidationReport result = openApi3Validator.validateRequest(request);

        // then:
        assertFail(result, "validation.request.parameter.query.missing");
    }

    @Test
    public void valid_required_params_OpenApi3() {
        // given:
        final Request request = buildValidMoreBuildsRequest();

        // when:
        final ValidationReport result = openApi3Validator.validateRequest(request);

        // then:
        assertPass(result);
        assertTrue(result.getMessages().isEmpty());
    }

    @Test
    public void valid_with_ref_OpenApi3() {
        // given:
        final Request request = buildValidBuildsWithRefRequest();

        // when:
        final ValidationReport result = openApi3Validator.validateRequest(request);

        // then:
        assertPass(result);
        assertTrue(result.getMessages().isEmpty());
    }

    @Test
    public void invalid_with_ref_OpenApi3() {
        // given:
        final Request request = buildInvalidBuildsWithRefRequest();

        // when:
        final ValidationReport result = openApi3Validator.validateRequest(request);

        // then:
        assertFail(result, "validation.request.parameter.query.missing");
    }

    @Test
    public void valid_query_parameter_required_true_OpenApi3() {
        // given:
        final Request request = buildValidQueryParameterRequiredTrue();

        // when:
        final ValidationReport result = openApi3Validator.validateRequest(request);

        // then:
        assertPass(result);
        assertTrue(result.getMessages().isEmpty());
    }

    @Test
    public void invalid_query_parameter_required_true_both_missing_OpenApi3() {
        // given:
        final Request request = buildInvalidValidQueryParameterRequiredTrueBothMissing();

        // when:
        final ValidationReport result = openApi3Validator.validateRequest(request);

        // then:
        assertFail(result, "validation.request.parameter.query.missing");
    }

    @Test
    public void invalid_query_parameter_required_true_one_missing_OpenApi3() {
        // given:
        final Request request = buildInvalidValidQueryParameterRequiredTrueOneMissing();

        // when:
        final ValidationReport result = openApi3Validator.validateRequest(request);

        // then:
        assertFail(result, "validation.request.parameter.query.missing");
    }

    @Test
    public void valid_query_parameter_required_false_both_provided_OpenApi3() {
        // given:
        final Request request = buildValidQueryParameterRequiredFalseBothProvided();

        // when:
        final ValidationReport result = openApi3Validator.validateRequest(request);

        // then:
        assertPass(result);
        assertTrue(result.getMessages().isEmpty());
    }

    @Test
    public void valid_query_parameter_required_false_both_missing_OpenApi3() {
        // given:
        final Request request = buildValidQueryParameterRequiredFalseBothMissing();

        // when:
        final ValidationReport result = openApi3Validator.validateRequest(request);

        // then:
        assertPass(result);
        assertTrue(result.getMessages().isEmpty());
    }

    @Test
    public void invalid_query_parameter_required_false_one_missing_OpenApi3() {
        // given:
        final Request request = buildInvalidQueryParameterRequiredFalse();

        // when:
        final ValidationReport result = openApi3Validator.validateRequest(request);

        // then:
        assertFail(result, "validation.request.parameter.query.missing");
    }
}
