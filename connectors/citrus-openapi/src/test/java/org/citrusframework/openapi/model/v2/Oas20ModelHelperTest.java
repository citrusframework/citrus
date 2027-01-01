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

package org.citrusframework.openapi.model.v2;

import java.util.List;
import java.util.Optional;

import com.fasterxml.jackson.databind.node.TextNode;
import io.apitomy.datamodels.models.Schema;
import io.apitomy.datamodels.models.openapi.OpenApiResponse;
import io.apitomy.datamodels.models.openapi.v2x.v20.OpenApi20Document;
import io.apitomy.datamodels.models.openapi.v2x.v20.OpenApi20DocumentImpl;
import io.apitomy.datamodels.models.openapi.v2x.v20.OpenApi20ItemsImpl;
import io.apitomy.datamodels.models.openapi.v2x.v20.OpenApi20Operation;
import io.apitomy.datamodels.models.openapi.v2x.v20.OpenApi20OperationImpl;
import io.apitomy.datamodels.models.openapi.v2x.v20.OpenApi20Parameter;
import io.apitomy.datamodels.models.openapi.v2x.v20.OpenApi20ParameterImpl;
import io.apitomy.datamodels.models.openapi.v2x.v20.OpenApi20Response;
import io.apitomy.datamodels.models.openapi.v2x.v20.OpenApi20ResponseImpl;
import io.apitomy.datamodels.models.openapi.v2x.v20.OpenApi20Responses;
import io.apitomy.datamodels.models.openapi.v2x.v20.OpenApi20ResponsesImpl;
import io.apitomy.datamodels.models.openapi.v2x.v20.OpenApi20SchemaImpl;
import org.citrusframework.openapi.model.OasModelHelper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class Oas20ModelHelperTest {

    private static OpenApi20Response responseWithSchema() {
        OpenApi20Response response = new OpenApi20ResponseImpl();
        response.setSchema(new OpenApi20SchemaImpl());
        return response;
    }

    @Test
    public void shouldFindRandomResponseWithGoodStatusCode() {
        OpenApi20Document document = new OpenApi20DocumentImpl();
        OpenApi20Operation operation = new OpenApi20OperationImpl();

        OpenApi20Response nokResponse = responseWithSchema();
        OpenApi20Response okResponse = responseWithSchema();

        OpenApi20Responses responses = new OpenApi20ResponsesImpl();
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
        OpenApi20Document document = new OpenApi20DocumentImpl();
        OpenApi20Operation operation = new OpenApi20OperationImpl();

        OpenApi20Response nokResponse403 = responseWithSchema();
        OpenApi20Response nokResponse407 = responseWithSchema();

        OpenApi20Responses responses = new OpenApi20ResponsesImpl();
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
        OpenApi20Document document = new OpenApi20DocumentImpl();
        OpenApi20Operation operation = new OpenApi20OperationImpl();

        OpenApi20Response nokResponse403 = responseWithSchema();
        OpenApi20Response nokResponse407 = responseWithSchema();

        OpenApi20Responses responses = new OpenApi20ResponsesImpl();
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
        OpenApi20Parameter parameter = new OpenApi20ParameterImpl();
        parameter.setSchema(new OpenApi20SchemaImpl());

        Optional<Schema> parameterSchema = Oas20ModelHelper.getParameterSchema(parameter);
        assertTrue(parameterSchema.isPresent());
        assertSame(parameter.getSchema(), parameterSchema.get());
    }

    @Test
    public void shouldFindSchemaFromParameter() {
        OpenApi20Parameter parameter = new OpenApi20ParameterImpl();
        parameter.setName("testParameter");
        parameter.setType("string");
        parameter.setFormat("date-time");
        parameter.setItems(new OpenApi20ItemsImpl());
        parameter.setMultipleOf(2);
        parameter.setDefault(TextNode.valueOf("defaultValue"));
        parameter.setEnum(List.of(TextNode.valueOf("value1"), TextNode.valueOf("value2")));
        parameter.setPattern("pattern");
        parameter.setDescription("description");
        parameter.setUniqueItems(true);
        parameter.setMaximum(100.0);
        parameter.setMaxItems(10);
        parameter.setMaxLength(20);
        parameter.setExclusiveMaximum(true);
        parameter.setMinimum(0.0);
        parameter.setMinItems(1);
        parameter.setMinLength(5);
        parameter.setExclusiveMinimum(false);

        Optional<Schema> schemaOptional = Oas20ModelHelper.getParameterSchema(parameter);
        assertTrue(schemaOptional.isPresent());

        Schema parameterSchema = schemaOptional.get();
        assertEquals("testParameter", parameterSchema.getTitle());
        assertEquals("string", OasModelHelper.getType(parameterSchema));
        assertEquals("date-time", parameterSchema.getFormat());
        assertEquals(1, OasModelHelper.getItemSchemas(parameterSchema).size());
        assertNotNull(OasModelHelper.getItemSchema(parameterSchema).orElse(null));
        assertEquals(parameter.getMultipleOf(), parameterSchema.getMultipleOf());
        assertEquals(parameter.getDefault(), parameterSchema.getDefault());
        assertEquals(parameter.getEnum(), parameterSchema.getEnum());
        assertEquals(parameter.getPattern(), parameterSchema.getPattern());
        assertEquals(parameter.getDescription(), parameterSchema.getDescription());
        assertEquals(parameter.isUniqueItems(), parameterSchema.isUniqueItems());
        assertEquals(parameter.getMaximum(), parameterSchema.getMaximum());
        assertEquals(parameter.getMaxItems(), parameterSchema.getMaxItems());
        assertEquals(parameter.getMaxLength(), parameterSchema.getMaxLength());
        assertEquals(parameter.isExclusiveMaximum(), OasModelHelper.isExclusiveMaximum(parameterSchema));
        assertEquals(parameter.getMinimum(), parameterSchema.getMinimum());
        assertEquals(parameter.getMinItems(), parameterSchema.getMinItems());
        assertEquals(parameter.getMinLength(), parameterSchema.getMinLength());
        assertEquals(parameter.isExclusiveMinimum(), OasModelHelper.isExclusiveMinimum(parameterSchema));
    }
}
