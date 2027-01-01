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

import io.apitomy.datamodels.models.openapi.v3x.v30.OpenApi30Schema;
import io.apitomy.datamodels.models.openapi.v3x.v30.OpenApi30SchemaImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class RandomStringGeneratorTest {

    private RandomStringGenerator generator;
    private RandomContext mockContext;
    private RandomModelBuilder mockBuilder;
    private OpenApi30Schema schema;

    @BeforeEach
    public void setUp() {
        generator = new RandomStringGenerator();
        mockContext = mock(RandomContext.class);
        mockBuilder = mock(RandomModelBuilder.class);
        schema = new OpenApi30SchemaImpl();

        when(mockContext.getRandomModelBuilder()).thenReturn(mockBuilder);
    }

    @Test
    public void testGenerateDefaultLength() {
        generator.generateIntoContext(mockContext, schema);
        verify(mockBuilder).appendSimpleQuoted("citrus:randomString(10,MIXED,true,1)");
    }

    @Test
    public void testGenerateWithMinLength() {
        schema.setMinLength(5);
        generator.generateIntoContext(mockContext, schema);
        verify(mockBuilder).appendSimpleQuoted("citrus:randomString(10,MIXED,true,5)");
    }

    @Test
    public void testGenerateWithMaxLength() {
        schema.setMaxLength(15);
        generator.generateIntoContext(mockContext, schema);
        verify(mockBuilder).appendSimpleQuoted("citrus:randomString(15,MIXED,true,1)");
    }

    @Test
    public void testGenerateWithMinAndMaxLength() {
        schema.setMinLength(3);
        schema.setMaxLength(8);
        generator.generateIntoContext(mockContext, schema);
        verify(mockBuilder).appendSimpleQuoted("citrus:randomString(8,MIXED,true,3)");
    }

    @Test
    public void testGenerateWithZeroMinLength() {
        schema.setMinLength(0);
        generator.generateIntoContext(mockContext, schema);
        verify(mockBuilder).appendSimpleQuoted("citrus:randomString(10,MIXED,true,1)");
    }

    @Test
    public void testGenerateWithZeroMaxLength() {
        schema.setMaxLength(0);
        generator.generateIntoContext(mockContext, schema);
        verify(mockBuilder).appendSimpleQuoted("citrus:randomString(10,MIXED,true,1)");
    }
}
