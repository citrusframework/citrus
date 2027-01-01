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
import io.apitomy.datamodels.models.openapi.v3x.v30.OpenApi30Schema;
import io.apitomy.datamodels.models.openapi.v3x.v30.OpenApi30SchemaImpl;
import io.apitomy.datamodels.models.Schema;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class RandomGeneratorTest {

    private RandomGenerator generator;
    private OpenApi30Schema mockSchema;

    @BeforeEach
    public void setUp() {
        mockSchema = new OpenApi30SchemaImpl();
        generator = new RandomGenerator(mockSchema) {
            @Override
            void generateIntoContext(RandomContext randomContext, Schema schema) {
                // Implementation not needed for this test
            }
        };
    }

    @Test
    public void testHandlesWithMatchingTypeAndFormat() {
        OpenApi30Schema otherSchema = new OpenApi30SchemaImpl();
        otherSchema.setType("type1");
        otherSchema.setFormat("format1");

        mockSchema.setType("type1");
        mockSchema.setFormat("format1");

        assertTrue(generator.handles(otherSchema));
    }

    @Test
    public void testHandlesWithTypeAny() {
        OpenApi30Schema otherSchema = new OpenApi30SchemaImpl();
        otherSchema.setType("type1");
        otherSchema.setFormat("format1");

        mockSchema.setType(RandomGenerator.ANY);
        mockSchema.setFormat("format1");

        assertTrue(generator.handles(otherSchema));
    }

    @Test
    public void testHandlesWithFormatAny() {
        OpenApi30Schema otherSchema = new OpenApi30SchemaImpl();
        otherSchema.setType("type1");
        otherSchema.setFormat("format1");

        mockSchema.setType("type1");
        mockSchema.setFormat(RandomGenerator.ANY);

        assertTrue(generator.handles(otherSchema));
    }

    @Test
    public void testHandlesWithPatternAny() {
        OpenApi30Schema otherSchema = new OpenApi30SchemaImpl();
        otherSchema.setType("type1");
        otherSchema.setPattern("pattern1");

        mockSchema.setType("type1");
        mockSchema.setPattern(RandomGenerator.ANY);

        assertTrue(generator.handles(otherSchema));
    }

    @Test
    public void testHandlesWithMatchingPattern() {
        OpenApi30Schema otherSchema = new OpenApi30SchemaImpl();
        otherSchema.setType("type1");
        otherSchema.setPattern("pattern1");

        mockSchema.setType("type1");
        mockSchema.setPattern("pattern1");

        assertTrue(generator.handles(otherSchema));
    }

    @Test
    public void testHandlesWithMatchingEnum() {
        OpenApi30Schema otherSchema = new OpenApi30SchemaImpl();
        otherSchema.setType("type1");
        otherSchema.setEnum(List.of(TextNode.valueOf("value1"), TextNode.valueOf("value2")));

        mockSchema.setType("type1");
        mockSchema.setEnum(List.of(TextNode.valueOf("value1"), TextNode.valueOf("value2")));

        assertTrue(generator.handles(otherSchema));
    }

    @Test
    public void testHandlesWithNonMatchingType() {
        OpenApi30Schema otherSchema = new OpenApi30SchemaImpl();
        otherSchema.setType("type2");
        otherSchema.setFormat("format1");

        mockSchema.setType("type1");
        mockSchema.setFormat("format1");

        assertFalse(generator.handles(otherSchema));
    }

    @Test
    public void testHandlesWithNonMatchingFormat() {
        OpenApi30Schema otherSchema = new OpenApi30SchemaImpl();
        otherSchema.setType("type1");
        otherSchema.setFormat("format2");

        mockSchema.setType("type1");
        mockSchema.setFormat("format1");

        assertFalse(generator.handles(otherSchema));
    }

    @Test
    public void testHandlesWithNullSchema() {
        assertFalse(generator.handles(null));
    }

    @Test
    public void testHandlesWithNullGeneratorSchema() {
        RandomGenerator generatorWithNullSchema = new RandomGenerator() {
            @Override
            void generateIntoContext(RandomContext randomContext, Schema schema) {
                // Do nothing
            }
        };

        assertFalse(generatorWithNullSchema.handles(mockSchema));
    }

    @Test
    public void testNullGenerator() {
        RandomContext mockContext = mock(RandomContext.class);

        RandomGenerator.NOOP_RANDOM_GENERATOR.generateIntoContext(mockContext, mockSchema);

        verify(mockContext, never()).getRandomModelBuilder();
    }
}
