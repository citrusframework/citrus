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

import java.util.function.BiConsumer;

import io.apitomy.datamodels.models.Schema;
import org.citrusframework.openapi.model.OasModelHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class RandomGeneratorBuilderTest {

    private BiConsumer<RandomContext, Schema> consumerMock;
    private RandomContext contextMock;
    private Schema schemaMock;

    @BeforeEach
    public void setUp() {
        consumerMock = mock();
        contextMock = mock();
        schemaMock = mock();
    }

    @Test
    public void testRandomGeneratorBuilderWithTypeAndFormat() {
        String type = "type1";
        String format = "format1";

        RandomGenerator generator = RandomGeneratorBuilder.randomGeneratorBuilder(type, format)
                .build(consumerMock);
        Schema schema = (Schema) ReflectionTestUtils.getField(generator, "schema");
        assertNotNull(schema);
        assertEquals(type, OasModelHelper.getType(schema));
        assertEquals(format, schema.getFormat());
    }

    @Test
    public void testRandomGeneratorBuilderWithType() {
        String type = "type1";

        RandomGenerator generator = RandomGeneratorBuilder.randomGeneratorBuilder()
                .withType(type)
                .build(consumerMock);
        Schema schema = (Schema) ReflectionTestUtils.getField(generator, "schema");
        assertNotNull(schema);
        assertEquals(type, OasModelHelper.getType(schema));
    }

    @Test
    public void testRandomGeneratorBuilderWithFormat() {
        String format = "format1";

        RandomGenerator generator = RandomGeneratorBuilder.randomGeneratorBuilder()
                .withFormat(format)
                .build(consumerMock);
        Schema schema = (Schema) ReflectionTestUtils.getField(generator, "schema");
        assertNotNull(schema);
        assertEquals(format, schema.getFormat());
    }

    @Test
    public void testRandomGeneratorBuilderWithPattern() {
        String pattern = "pattern1";

        RandomGenerator generator = RandomGeneratorBuilder.randomGeneratorBuilder()
                .withPattern(pattern)
                .build(consumerMock);
        Schema schema = (Schema) ReflectionTestUtils.getField(generator, "schema");
        assertNotNull(schema);
        assertEquals(pattern, schema.getPattern());
    }

    @Test
    public void testRandomGeneratorBuilderWithEnum() {
        RandomGenerator generator = RandomGeneratorBuilder.randomGeneratorBuilder()
                .withEnum()
                .build(consumerMock);
        Schema schema = (Schema) ReflectionTestUtils.getField(generator, "schema");
        assertNotNull(schema);
        assertNotNull(schema.getEnum());
        assertTrue(schema.getEnum().isEmpty());
    }

    @Test
    public void testBuildGenerator() {
        RandomGenerator generator = RandomGeneratorBuilder.randomGeneratorBuilder()
                .build(consumerMock);

        generator.generateIntoContext(contextMock, schemaMock);

        verify(consumerMock).accept(contextMock, schemaMock);
    }
}
