/*
 * Licensed to the Apache Software Foundation (ASF) under one or more
 * contributor license agreements.  See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License.  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.citrusframework.mcp;

import io.quarkiverse.mcp.server.ToolCallException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CatalogToolsTest {

    private CatalogTools createTools() {
        CatalogService catalogService = new CatalogService();
        DocsData docsData = new DocsData();

        CatalogTools tools = new CatalogTools();
        tools.catalogService = catalogService;
        tools.docsData = docsData;
        return tools;
    }

    @Test
    void shouldGetActionDetails() {
        CatalogTools tools = createTools();

        CatalogTools.ComponentDetailResult result = tools.citrus_catalog_action("print", null);

        assertThat(result).isNotNull();
        assertThat(result.version()).isNotNull();
        assertThat(result.name()).isEqualTo("print");
        assertThat(result.properties().size()).isEqualTo(2);
        assertThat(result.properties().get(0).name()).isEqualTo("description");
        assertThat(result.properties().get(0).required()).isFalse();
        assertThat(result.properties().get(1).name()).isEqualTo("message");
        assertThat(result.properties().get(1).required()).isTrue();
    }

    @Test
    void shouldGetEndpointDetails() {
        CatalogTools tools = createTools();

        CatalogTools.ComponentDetailResult result = tools.citrus_catalog_endpoint("http-client", null);

        assertThat(result).isNotNull();
        assertThat(result.version()).isNotNull();
        assertThat(result.name()).isEqualTo("client");
        assertThat(result.fullName()).isEqualTo("http-client");
        assertThat(result.properties().size()).isEqualTo(23);
    }

    @Test
    void shouldGetActionSchema() {
        CatalogTools tools = createTools();

        String result = tools.citrus_catalog_action_schema("print", null);

        assertThat(result).isNotNull();
        assertThat(result).contains("The message to print.");

        result = tools.citrus_catalog_action_schema("iterate", null);

        assertThat(result).isNotNull();
        assertThat(result).contains("Sequence of test actions to execute.");
    }

    @Test
    void shouldGetEndpointSchema() {
        CatalogTools tools = createTools();

        String result = tools.citrus_catalog_endpoint_schema("kubernetes-client", null);

        assertThat(result).isNotNull();
        assertThat(result).contains("Kubernetes client");

        result = tools.citrus_catalog_endpoint_schema("direct-asynchronous", null);

        assertThat(result).isNotNull();
        assertThat(result).contains("The queue name.");
    }

    @Test
    void shouldGetActionsCatalogWithNullArguments() {
        CatalogTools tools = createTools();

        CatalogTools.ComponentListResult result = tools.citrus_catalog_actions(null, null, null);

        assertThat(result).isNotNull();
        assertThat(result.version()).isNotNull();
        assertThat(result.count()).isNotZero();
        assertThat(result.components().size()).isNotZero();
    }

    @Test
    void shouldGetActionsCatalogWithEmptyArguments() {
        CatalogTools tools = createTools();

        CatalogTools.ComponentListResult result = tools.citrus_catalog_actions("", "", "");

        assertThat(result).isNotNull();
        assertThat(result.version()).isNotNull();
        assertThat(result.count()).isNotZero();
        assertThat(result.components().size()).isNotZero();
    }

    @Test
    void shouldGetActionsCatalogWithFilter() {
        CatalogTools tools = createTools();

        CatalogTools.ComponentListResult result = tools.citrus_catalog_actions("print", null, null);

        assertThat(result).isNotNull();
        assertThat(result.count()).isEqualTo(result.components().size());
        // filter also matches titles and descriptions, so other actions mentioning "print" may be listed as well
        assertThat(result.components())
                .filteredOn(component -> component.name().equals("print"))
                .singleElement()
                .satisfies(print -> assertThat(print.properties()).hasSize(2));
    }

    @Test
    void shouldGetActionsCatalogWithGroup() {
        CatalogTools tools = createTools();

        CatalogTools.ComponentListResult result = tools.citrus_catalog_actions(null, "http", null);

        assertThat(result).isNotNull();
        assertThat(result.count()).isEqualTo(4);
    }

    @Test
    void shouldGetEndpointsCatalogWithNullArguments() {
        CatalogTools tools = createTools();

        CatalogTools.ComponentListResult result = tools.citrus_catalog_endpoints(null, null, null);

        assertThat(result).isNotNull();
        assertThat(result.version()).isNotNull();
        assertThat(result.count()).isNotZero();
    }

    @Test
    void shouldGetEndpointsCatalogWithEmptyArguments() {
        CatalogTools tools = createTools();

        CatalogTools.ComponentListResult result = tools.citrus_catalog_endpoints("", "", "");

        assertThat(result).isNotNull();
        assertThat(result.version()).isNotNull();
        assertThat(result.count()).isNotZero();
    }

    @Test
    void shouldGetEndpointsCatalogWithFilter() {
        CatalogTools tools = createTools();

        CatalogTools.ComponentListResult result = tools.citrus_catalog_endpoints("kubernetes-client", null, null);

        assertThat(result).isNotNull();
        assertThat(result.count()).isEqualTo(1);
        assertThat(result.components().size()).isEqualTo(1);
        assertThat(result.components().get(0).properties().size()).isEqualTo(11);
    }

    @Test
    void shouldGetEndpointsCatalogWithGroup() {
        CatalogTools tools = createTools();

        CatalogTools.ComponentListResult result = tools.citrus_catalog_endpoints(null, "http", null);

        assertThat(result).isNotNull();
        assertThat(result.count()).isEqualTo(2);
    }

    @Test
    void shouldGetFunctionDetails() {
        CatalogTools tools = createTools();

        CatalogTools.ComponentDetailResult result = tools.citrus_catalog_function("changeDate", null);

        assertThat(result.name()).isEqualTo("changeDate");
        assertThat(result.syntax()).isEqualTo("citrus:changeDate(value, offset, dateFormat)");
        assertThat(result.example()).isEqualTo("citrus:changeDate('01.01.2025', '+1d', 'dd.MM.yyyy')");
        assertThat(result.properties()).extracting(CatalogTools.PropertyInfo::name)
                .containsExactly("value", "offset", "dateFormat");
    }

    @Test
    void shouldGetFunctionsCatalogWithFilter() {
        CatalogTools tools = createTools();

        CatalogTools.ComponentListResult all = tools.citrus_catalog_functions(null, null);
        CatalogTools.ComponentListResult filtered = tools.citrus_catalog_functions("urlEncode", null);

        assertThat(all.components()).hasSize(all.count())
                .allSatisfy(function -> assertThat(function.syntax()).startsWith("citrus:"));
        assertThat(all.components()).extracting(CatalogTools.ComponentDetailResult::name).isSorted();
        assertThat(filtered.components()).extracting(CatalogTools.ComponentDetailResult::name).contains("urlEncode");
        assertThat(filtered.count()).isLessThan(all.count());
    }

    @Test
    void shouldGetValidationMatcherDetails() {
        CatalogTools tools = createTools();

        CatalogTools.ComponentDetailResult result = tools.citrus_catalog_validation_matcher("dateRange", null);

        assertThat(result.name()).isEqualTo("dateRange");
        assertThat(result.syntax()).isEqualTo("@dateRange(dateFrom, dateTo, dateFormat, lenient)@");
        assertThat(result.example()).isEqualTo("@dateRange('01.01.2025', '31.12.2025', 'dd.MM.yyyy', false)@");
        assertThat(result.properties()).extracting(CatalogTools.PropertyInfo::name)
                .containsExactly("dateFrom", "dateTo", "dateFormat", "lenient");
    }

    @Test
    void shouldGetValidationMatchersCatalog() {
        CatalogTools tools = createTools();

        CatalogTools.ComponentListResult result = tools.citrus_catalog_validation_matchers(null, null);

        assertThat(result.components()).isNotEmpty().hasSize(result.count())
                .allSatisfy(matcher -> assertThat(matcher.syntax()).startsWith("@"));
    }

    @Test
    void shouldFailForUnknownFunctionOrValidationMatcher() {
        CatalogTools tools = createTools();

        assertThatThrownBy(() -> tools.citrus_catalog_function("unknown", null))
                .isInstanceOf(ToolCallException.class).hasMessage("Function not found: unknown");
        assertThatThrownBy(() -> tools.citrus_catalog_validation_matcher(" ", null))
                .isInstanceOf(ToolCallException.class).hasMessage("Validation matcher name is required");
    }

    @Test
    void shouldGetCatalogSample() {
        CatalogTools tools = createTools();

        CatalogTools.SampleResult result = tools.citrus_catalog_sample("action", "send", null);

        assertThat(result).isNotNull();
        assertThat(result.kind()).isEqualTo("action");
        assertThat(result.name()).isEqualTo("send");
        assertThat(result.count()).isGreaterThan(0);
        assertThat(result.samples()).isNotEmpty();
        assertThat(result.samples().get(0).yaml()).isNotBlank();
        assertThat(result.samples().get(0).source()).contains("send");
        assertThat(result.samples().get(0).generated()).isFalse();
    }

    @Test
    void shouldGetCatalogSampleWithLimit() {
        CatalogTools tools = createTools();

        CatalogTools.SampleResult result = tools.citrus_catalog_sample("action", "send", 1);

        assertThat(result).isNotNull();
        assertThat(result.samples()).hasSize(1);
    }

    @Test
    void shouldReturnEmptySamplesForUnknownComponent() {
        CatalogTools tools = createTools();

        CatalogTools.SampleResult result = tools.citrus_catalog_sample("action", "nonexistent-xyz", null);

        assertThat(result).isNotNull();
        assertThat(result.count()).isEqualTo(0);
        assertThat(result.samples()).isEmpty();
    }

    @Test
    void shouldExposeStringDefaultValue() {
        CatalogTools tools = createTools();

        CatalogTools.ComponentDetailResult result = tools.citrus_catalog_validation_matcher("isWeekday", null);

        assertThat(result.properties())
                .filteredOn(property -> "dateFormat".equals(property.name()))
                .singleElement()
                .extracting(CatalogTools.PropertyInfo::defaultValue)
                .isEqualTo("dd.MM.yyyy");
    }

    @Test
    void shouldExposeNumberDefaultValue() {
        CatalogTools tools = createTools();

        CatalogTools.ComponentDetailResult result = tools.citrus_catalog_endpoint("http-client", null);

        assertThat(result.properties())
                .filteredOn(property -> "timeout".equals(property.name()))
                .singleElement()
                .extracting(CatalogTools.PropertyInfo::defaultValue)
                .isEqualTo("5000");
    }

    @Test
    void shouldExposeBooleanDefaultValue() {
        CatalogTools tools = createTools();

        CatalogTools.ComponentDetailResult result = tools.citrus_catalog_endpoint("graphql-client", null);

        assertThat(result.properties())
                .filteredOn(property -> "strict".equals(property.name()))
                .singleElement()
                .extracting(CatalogTools.PropertyInfo::defaultValue)
                .isEqualTo("true");
    }

    @Test
    void shouldNotExposeDefaultValueWhenCatalogDefinesNone() {
        CatalogTools tools = createTools();

        CatalogTools.ComponentDetailResult result = tools.citrus_catalog_endpoint("http-client", null);

        assertThat(result.properties())
                .filteredOn(property -> "requestUrl".equals(property.name()))
                .singleElement()
                .extracting(CatalogTools.PropertyInfo::defaultValue)
                .isNull();
    }

}
