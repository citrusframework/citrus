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

package org.citrusframework.openapi.model.v3;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;

import io.apitomy.datamodels.models.Schema;
import io.apitomy.datamodels.models.openapi.OpenApiResponse;
import io.apitomy.datamodels.models.openapi.v3x.v30.OpenApi30ComponentsImpl;
import io.apitomy.datamodels.models.openapi.v3x.v30.OpenApi30Document;
import io.apitomy.datamodels.models.openapi.v3x.v30.OpenApi30DocumentImpl;
import io.apitomy.datamodels.models.openapi.v3x.v30.OpenApi30Header;
import io.apitomy.datamodels.models.openapi.v3x.v30.OpenApi30HeaderImpl;
import io.apitomy.datamodels.models.openapi.v3x.v30.OpenApi30MediaType;
import io.apitomy.datamodels.models.openapi.v3x.v30.OpenApi30MediaTypeImpl;
import io.apitomy.datamodels.models.openapi.v3x.v30.OpenApi30Operation;
import io.apitomy.datamodels.models.openapi.v3x.v30.OpenApi30OperationImpl;
import io.apitomy.datamodels.models.openapi.v3x.v30.OpenApi30Parameter;
import io.apitomy.datamodels.models.openapi.v3x.v30.OpenApi30ParameterImpl;
import io.apitomy.datamodels.models.openapi.v3x.v30.OpenApi30Response;
import io.apitomy.datamodels.models.openapi.v3x.v30.OpenApi30ResponseImpl;
import io.apitomy.datamodels.models.openapi.v3x.v30.OpenApi30Responses;
import io.apitomy.datamodels.models.openapi.v3x.v30.OpenApi30ResponsesImpl;
import io.apitomy.datamodels.models.openapi.v3x.v30.OpenApi30Schema;
import io.apitomy.datamodels.models.openapi.v3x.v30.OpenApi30SchemaImpl;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.openapi.model.OasModelHelper;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class Oas30ModelHelperTest {

    private static OpenApi30Header header(String required) {
        OpenApi30Header header = new OpenApi30HeaderImpl();
        if (required != null) {
            header.setRequired(Boolean.valueOf(required));
        }
        return header;
    }

    private static OpenApi30Response responseWithHeader(String name, OpenApi30Header header) {
        OpenApi30Response response = new OpenApi30ResponseImpl();
        response.addHeader(name, header);
        return response;
    }

    private static OpenApi30Document documentWithSchema(String name, Schema schema) {
        OpenApi30Document oasDocument = new OpenApi30DocumentImpl();
        var components = new OpenApi30ComponentsImpl();
        if (schema != null) {
            components.addSchema(name, (OpenApi30Schema) schema);
        }
        oasDocument.setComponents(components);
        return oasDocument;
    }

    private static OpenApi30MediaType mediaTypeWithSchema() {
        OpenApi30MediaType mediaType = new OpenApi30MediaTypeImpl();
        mediaType.setSchema(new OpenApi30SchemaImpl());
        return mediaType;
    }

    @Test
    public void getRequiredHeaders_shouldNotFindRequiredHeadersWithoutRequiredAttribute() {
        var header = header(null);
        header.setSchema(new OpenApi30SchemaImpl());
        var response = responseWithHeader("X-TEST", header);

        Map<String, Schema> result = Oas30ModelHelper.getRequiredHeaders(null, response);

        assertThat(result).isEmpty();
    }

    @Test
    public void getRequiredHeaders_shouldFindRequiredHeaders() {
        var header = header("true");
        header.setSchema(new OpenApi30SchemaImpl());
        var response = responseWithHeader("X-TEST", header);

        Map<String, Schema> result = Oas30ModelHelper.getRequiredHeaders(null, response);

        assertThat(result)
                .containsExactly(Map.entry("X-TEST", header.getSchema()));
    }

    @Test
    public void getRequiredHeaders_shouldNotFindOptionalHeaders() {
        var header = header("false");
        header.setSchema(new OpenApi30SchemaImpl());
        var response = responseWithHeader("X-TEST", header);

        Map<String, Schema> result = Oas30ModelHelper.getRequiredHeaders(null, response);

        assertThat(result).isEmpty();
    }

    @Test
    public void getRequiredHeaders_shouldResolveReferencesOfRequiredHeaders() {
        var header = header("true");
        var reference = "reference";
        header.set$ref(reference);
        var response = responseWithHeader("X-TEST", header);

        var referencedSchema = new OpenApi30SchemaImpl();
        var oasDocument = documentWithSchema(reference, referencedSchema);

        Map<String, Schema> result = Oas30ModelHelper.getRequiredHeaders(oasDocument, response);

        assertThat(result)
                .containsExactly(Map.entry("X-TEST", referencedSchema));
    }

    @Test
    public void getRequiredHeaders_shouldThrowException_whenHeaderDefinitionIsInvalid() {
        var header = header("true");
        var response = responseWithHeader("X-TEST", header);

        var oasDocument = documentWithSchema(null, null);

        assertThatThrownBy(() -> Oas30ModelHelper.getHeaders(oasDocument, response))
                .isInstanceOf(CitrusRuntimeException.class)
                .hasMessage("Failed to resolve schema in OpenAPI specification, tried reference as well!");
    }

    @Test
    public void getHeaders_shouldFindRequiredHeadersWithoutRequiredAttribute() {
        var header = header(null);
        header.setSchema(new OpenApi30SchemaImpl());
        var response = responseWithHeader("X-TEST", header);

        Map<String, Schema> result = Oas30ModelHelper.getHeaders(null, response);

        assertThat(result)
                .containsExactly(Map.entry("X-TEST", header.getSchema()));
    }

    @Test
    public void getHeaders_shouldFindRequiredHeaders() {
        var header = header("true");
        header.setSchema(new OpenApi30SchemaImpl());
        var response = responseWithHeader("X-TEST", header);

        Map<String, Schema> result = Oas30ModelHelper.getHeaders(null, response);

        assertThat(result)
                .containsExactly(Map.entry("X-TEST", header.getSchema()));
    }

    @Test
    public void getHeaders_shouldFindOptionalHeaders() {
        var header = header("false");
        header.setSchema(new OpenApi30SchemaImpl());
        var response = responseWithHeader("X-TEST", header);

        Map<String, Schema> result = Oas30ModelHelper.getHeaders(null, response);

        assertThat(result)
                .containsExactly(Map.entry("X-TEST", header.getSchema()));
    }

    @Test
    public void getHeaders_shouldResolveReferencesOfHeaders() {
        var header = header(null);
        var reference = "reference";
        header.set$ref(reference);
        var response = responseWithHeader("X-TEST", header);

        var referencedSchema = new OpenApi30SchemaImpl();
        var oasDocument = documentWithSchema(reference, referencedSchema);

        Map<String, Schema> result = Oas30ModelHelper.getHeaders(oasDocument, response);

        assertThat(result)
                .containsExactly(Map.entry("X-TEST", referencedSchema));
    }

    @Test
    public void getHeaders_shouldThrowException_whenHeaderDefinitionIsInvalid() {
        var header = header(null);
        var response = responseWithHeader("X-TEST", header);

        var oasDocument = documentWithSchema(null, null);

        assertThatThrownBy(() -> Oas30ModelHelper.getHeaders(oasDocument, response))
                .isInstanceOf(CitrusRuntimeException.class)
                .hasMessage("Failed to resolve schema in OpenAPI specification, tried reference as well!");
    }

    @Test
    public void shouldFindAllRequestTypesForOperation() {
        OpenApi30Operation operation = new OpenApi30OperationImpl();

        OpenApi30Response response = new OpenApi30ResponseImpl();
        response.addContent(MediaType.APPLICATION_JSON_VALUE, new OpenApi30MediaTypeImpl());
        response.addContent(MediaType.APPLICATION_XML_VALUE, new OpenApi30MediaTypeImpl());

        OpenApi30Responses responses = new OpenApi30ResponsesImpl();
        responses.addItem("200", response);
        operation.setResponses(responses);

        Collection<String> responseTypes = Oas30ModelHelper.getResponseTypes(operation, response);

        assertTrue(responseTypes.contains(MediaType.APPLICATION_JSON_VALUE));
        assertTrue(responseTypes.contains(MediaType.APPLICATION_XML_VALUE));
    }

    @Test
    public void shouldFindRandomResponseWithGoodStatusCode() {
        OpenApi30Document document = new OpenApi30DocumentImpl();
        OpenApi30Operation operation = new OpenApi30OperationImpl();

        OpenApi30Response nokResponse = new OpenApi30ResponseImpl();
        nokResponse.addContent(MediaType.TEXT_PLAIN_VALUE, mediaTypeWithSchema());

        OpenApi30Response okResponse = new OpenApi30ResponseImpl();
        okResponse.addContent(MediaType.APPLICATION_JSON_VALUE, mediaTypeWithSchema());
        okResponse.addContent(MediaType.APPLICATION_XML_VALUE, mediaTypeWithSchema());

        OpenApi30Responses responses = new OpenApi30ResponsesImpl();
        responses.addItem("403", nokResponse);
        responses.addItem("200", okResponse);
        operation.setResponses(responses);

        Optional<OpenApiResponse> responseForRandomGeneration = OasModelHelper.getResponseForRandomGeneration(
                document, operation, null, null);
        assertTrue(responseForRandomGeneration.isPresent());
        assertSame(okResponse, responseForRandomGeneration.get());
    }

    @Test
    public void shouldFindFirstResponseInAbsenceOfAGoodOne() {
        OpenApi30Document document = new OpenApi30DocumentImpl();
        OpenApi30Operation operation = new OpenApi30OperationImpl();

        OpenApi30Response nokResponse403 = new OpenApi30ResponseImpl();
        nokResponse403.addContent(MediaType.TEXT_PLAIN_VALUE, mediaTypeWithSchema());

        OpenApi30Response nokResponse407 = new OpenApi30ResponseImpl();
        nokResponse407.addContent(MediaType.TEXT_PLAIN_VALUE, mediaTypeWithSchema());

        OpenApi30Responses responses = new OpenApi30ResponsesImpl();
        responses.addItem("403", nokResponse403);
        responses.addItem("407", nokResponse407);
        operation.setResponses(responses);

        Optional<OpenApiResponse> responseForRandomGeneration = OasModelHelper.getResponseForRandomGeneration(
                document, operation, null, null);
        assertTrue(responseForRandomGeneration.isPresent());
        assertSame(nokResponse403, responseForRandomGeneration.get());
    }

    @Test
    public void shouldFindDefaultResponseInAbsenceOfAGoodOne() {
        OpenApi30Document document = new OpenApi30DocumentImpl();
        OpenApi30Operation operation = new OpenApi30OperationImpl();

        OpenApi30Response nokResponse403 = new OpenApi30ResponseImpl();
        nokResponse403.addContent(MediaType.TEXT_PLAIN_VALUE, mediaTypeWithSchema());

        OpenApi30Response nokResponse407 = new OpenApi30ResponseImpl();
        nokResponse407.addContent(MediaType.TEXT_PLAIN_VALUE, mediaTypeWithSchema());

        OpenApi30Responses responses = new OpenApi30ResponsesImpl();
        responses.setDefault(nokResponse407);
        responses.addItem("403", nokResponse403);
        responses.addItem("407", nokResponse407);
        operation.setResponses(responses);

        Optional<OpenApiResponse> responseForRandomGeneration = OasModelHelper.getResponseForRandomGeneration(
                document, operation, null, null);
        assertTrue(responseForRandomGeneration.isPresent());
        assertSame(nokResponse407, responseForRandomGeneration.get());
    }

    @Test
    public void shouldFindParameterSchema() {
        OpenApi30Parameter parameter = new OpenApi30ParameterImpl();
        parameter.setSchema(new OpenApi30SchemaImpl());

        Optional<Schema> parameterSchema = Oas30ModelHelper.getParameterSchema(parameter);
        assertTrue(parameterSchema.isPresent());
        assertSame(parameter.getSchema(), parameterSchema.get());
    }

    @Test
    public void shouldNotFindParameterSchema() {
        OpenApi30Parameter parameter = new OpenApi30ParameterImpl();

        Optional<Schema> parameterSchema = Oas30ModelHelper.getParameterSchema(parameter);
        assertTrue(parameterSchema.isEmpty());
    }
}
