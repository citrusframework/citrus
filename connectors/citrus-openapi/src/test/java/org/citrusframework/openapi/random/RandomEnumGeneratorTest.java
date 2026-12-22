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

import java.util.List;

import com.fasterxml.jackson.databind.node.TextNode;
import io.apitomy.datamodels.models.Schema;
import io.apitomy.datamodels.models.openapi.v3x.v30.OpenApi30SchemaImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static java.util.Collections.emptyList;
import static org.mockito.Mockito.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class RandomEnumGeneratorTest {

    private RandomEnumGenerator generator;
    private RandomContext mockContext;
    private RandomModelBuilder mockBuilder;
    private Schema schema;

    @BeforeEach
    public void setUp() {
        generator = new RandomEnumGenerator();
        mockContext = mock(RandomContext.class);
        mockBuilder = mock(RandomModelBuilder.class);
        schema = new OpenApi30SchemaImpl();

        when(mockContext.getRandomModelBuilder()).thenReturn(mockBuilder);
    }

    @Test
    public void testHandlesWithEnum() {
        schema.setEnum(List.of(TextNode.valueOf("value1"), TextNode.valueOf("value2"), TextNode.valueOf("value3")));

        boolean result = generator.handles(schema);

        assertTrue(result);
    }

    @Test
    public void testHandlesWithoutEnum() {
        schema.setEnum(null);

        boolean result = generator.handles(schema);

        assertFalse(result);
    }

    @Test
    public void testGenerateWithEnum() {
        schema.setEnum(List.of(TextNode.valueOf("value1"), TextNode.valueOf("value2"), TextNode.valueOf("value3")));

        generator.generateIntoContext(mockContext, schema);

        verify(mockBuilder).appendSimpleQuoted("citrus:randomEnumValue('value1','value2','value3')");
    }

    @Test
    public void testGenerateWithEmptyEnum() {
        schema.setEnum(emptyList());

        generator.generateIntoContext(mockContext, schema);

        verify(mockBuilder).appendSimpleQuoted("citrus:randomEnumValue()");
    }

    @Test
    public void testGenerateWithNullEnum() {
        schema.setEnum(null);

        generator.generateIntoContext(mockContext, schema);

        verify(mockBuilder, never()).appendSimpleQuoted(anyString());
    }
}
