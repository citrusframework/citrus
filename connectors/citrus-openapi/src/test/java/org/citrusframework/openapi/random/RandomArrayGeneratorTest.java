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

package org.citrusframework.openapi.random;

import io.apitomy.datamodels.models.Schema;
import io.apitomy.datamodels.models.openapi.v3x.v30.OpenApi30Schema;
import io.apitomy.datamodels.models.openapi.v3x.v30.OpenApi30SchemaImpl;
import org.citrusframework.openapi.OpenApiConstants;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.atMost;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class RandomArrayGeneratorTest {

    private RandomArrayGenerator generator;
    private RandomContext mockContext;
    private RandomModelBuilder builderSpy;

    @BeforeEach
    public void setUp() {
        generator = new RandomArrayGenerator();
        mockContext = mock();

        builderSpy = spy(new RandomModelBuilder(true));

        when(mockContext.getRandomModelBuilder()).thenReturn(builderSpy);
    }

    private static OpenApi30Schema arraySchemaWithStringItems() {
        OpenApi30Schema schema = new OpenApi30SchemaImpl();
        schema.setType(OpenApiConstants.TYPE_ARRAY);

        OpenApi30Schema itemsSchema = new OpenApi30SchemaImpl();
        itemsSchema.setType(OpenApiConstants.TYPE_STRING);
        schema.setItems(itemsSchema);
        return schema;
    }

    @Test
    public void testGenerateArrayWithDefaultItems() {
        OpenApi30Schema schema = arraySchemaWithStringItems();

        generator.generateIntoContext(mockContext, schema);

        verify(builderSpy, atLeastOnce()).array(any());
        verify(mockContext, atLeastOnce()).generate(any(Schema.class));
    }

    @Test
    public void testGenerateArrayWithMinItems() {
        OpenApi30Schema schema = arraySchemaWithStringItems();
        schema.setMinItems(5);

        generator.generateIntoContext(mockContext, schema);

        verify(builderSpy, atLeastOnce()).array(any());
        verify(mockContext, atLeast(5)).generate(any(Schema.class));
    }

    @Test
    public void testGenerateArrayWithMaxItems() {
        OpenApi30Schema schema = arraySchemaWithStringItems();
        schema.setMaxItems(3);

        generator.generateIntoContext(mockContext, schema);

        verify(builderSpy, atLeastOnce()).array(any());
        verify(mockContext, atMost(3)).generate(any(Schema.class));
    }

    @Test
    public void testGenerateArrayWithMinMaxItems() {
        OpenApi30Schema schema = arraySchemaWithStringItems();
        schema.setMinItems(2);
        schema.setMaxItems(5);

        generator.generateIntoContext(mockContext, schema);

        verify(builderSpy, atLeastOnce()).array(any());
        verify(mockContext, atLeast(2)).generate(any(Schema.class));
        verify(mockContext, atMost(5)).generate(any(Schema.class));
    }

    @Test
    public void testGenerateArrayWithUnsupportedItems() {
        // Array without any (single) items schema is not supported
        OpenApi30Schema schema = new OpenApi30SchemaImpl();

        assertThrows(UnsupportedOperationException.class,
                () -> generator.generateIntoContext(mockContext, schema));
    }
}
