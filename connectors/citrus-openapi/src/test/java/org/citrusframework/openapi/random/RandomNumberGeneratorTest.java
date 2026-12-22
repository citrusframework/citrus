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

import java.math.BigDecimal;
import java.util.stream.Stream;

import io.apitomy.datamodels.models.openapi.v3x.v30.OpenApi30Schema;
import io.apitomy.datamodels.models.openapi.v3x.v30.OpenApi30SchemaImpl;
import org.citrusframework.openapi.OpenApiConstants;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class RandomNumberGeneratorTest {

    private RandomNumberGenerator generator;
    private RandomContext mockContext;
    private RandomModelBuilder mockBuilder;
    private OpenApi30Schema schema;

    static Stream<Arguments> findLeastSignificantDecimalPlaceArguments() {
        return Stream.of(
                Arguments.of(new BigDecimal("1234.5678"), 4),
                Arguments.of(new BigDecimal("123.567"), 3),
                Arguments.of(new BigDecimal("123.56"), 2),
                Arguments.of(new BigDecimal("123.5"), 1),
                Arguments.of(new BigDecimal("123.0"), 0),
                Arguments.of(new BigDecimal("123"), 0));
    }

    @BeforeEach
    public void setUp() {
        generator = new RandomNumberGenerator();
        mockContext = mock(RandomContext.class);
        mockBuilder = mock(RandomModelBuilder.class);
        schema = new OpenApi30SchemaImpl();

        when(mockContext.getRandomModelBuilder()).thenReturn(mockBuilder);
    }

    @Test
    public void testGenerateDefaultBounds() {
        generator.generateIntoContext(mockContext, schema);
        verify(mockBuilder).appendSimple("citrus:randomNumberGenerator('2', '-1000', '1000', 'false', 'false')");
    }

    @Test
    public void testGenerateWithMinimum() {
        schema.setMinimum(BigDecimal.valueOf(5));
        generator.generateIntoContext(mockContext, schema);
        // Max is because of guessing a reasonable range
        verify(mockBuilder).appendSimple("citrus:randomNumberGenerator('2', '5', '1005', 'false', 'false')");
    }

    @Test
    public void testGenerateWithMaximum() {
        schema.setMaximum(BigDecimal.valueOf(15));
        generator.generateIntoContext(mockContext, schema);
        // Min is because of guessing a reasonable range
        verify(mockBuilder).appendSimple("citrus:randomNumberGenerator('2', '-985', '15', 'false', 'false')");
    }

    @Test
    public void testGenerateWithMinimumAndMaximum() {
        schema.setMinimum(BigDecimal.valueOf(5));
        schema.setMaximum(BigDecimal.valueOf(15));
        generator.generateIntoContext(mockContext, schema);
        verify(mockBuilder).appendSimple("citrus:randomNumberGenerator('2', '5', '15', 'false', 'false')");
    }

    @Test
    public void testGenerateWithExclusiveMinimum() {
        schema.setMinimum(BigDecimal.valueOf(5));
        schema.setExclusiveMinimum(true);
        generator.generateIntoContext(mockContext, schema);
        // Max is because of guessing a reasonable range
        verify(mockBuilder).appendSimple("citrus:randomNumberGenerator('2', '5', '1005', 'true', 'false')");
    }

    @Test
    public void testGenerateWithExclusiveMaximum() {
        schema.setMaximum(BigDecimal.valueOf(15));
        schema.setExclusiveMaximum(true);
        generator.generateIntoContext(mockContext, schema);
        // Min is because of guessing a reasonable range
        verify(mockBuilder).appendSimple("citrus:randomNumberGenerator('2', '-985', '15', 'false', 'true')");
    }

    @Test
    public void testGenerateWithMultipleOf() {
        schema.setMultipleOf(BigDecimal.valueOf(5));
        schema.setMinimum(BigDecimal.valueOf(10));
        schema.setMaximum(BigDecimal.valueOf(50));
        generator.generateIntoContext(mockContext, schema);
        verify(mockBuilder).appendSimple("citrus:randomNumberGenerator('0', '10', '50', 'false', 'false', '5')");
    }

    @Test
    public void testGenerateWithIntegerType() {
        schema.setType("integer");
        schema.setMinimum(BigDecimal.valueOf(1));
        schema.setMaximum(BigDecimal.valueOf(10));
        generator.generateIntoContext(mockContext, schema);
        verify(mockBuilder).appendSimple("citrus:randomNumberGenerator('0', '1', '10', 'false', 'false')");
    }

    @Test
    public void testGenerateWithFloatType() {
        schema.setType("number");
        schema.setMinimum(BigDecimal.valueOf(1.5));
        schema.setMaximum(BigDecimal.valueOf(10.5));
        generator.generateIntoContext(mockContext, schema);
        verify(mockBuilder).appendSimple("citrus:randomNumberGenerator('2', '1.5', '10.5', 'false', 'false')");
    }

    @Test
    public void testGenerateWithMultipleOfFloat() {
        schema.setType("number");
        schema.setMultipleOf(BigDecimal.valueOf(0.5));
        schema.setMinimum(BigDecimal.valueOf(1.0));
        schema.setMaximum(BigDecimal.valueOf(5.0));
        generator.generateIntoContext(mockContext, schema);
        verify(mockBuilder).appendSimple("citrus:randomNumberGenerator('1', '1.0', '5.0', 'false', 'false', '0.5')");
    }

    @Test
    public void testCalculateMinRelativeToMaxWithMultipleOf() {
        BigDecimal max = new BigDecimal("1000");
        Number multipleOf = new BigDecimal("10");

        BigDecimal result = RandomNumberGenerator.calculateMinRelativeToMax(max, multipleOf);

        BigDecimal expected = max.subtract(new BigDecimal(multipleOf.toString()).abs().multiply(RandomNumberGenerator.HUNDRED));
        assertEquals(expected, result);
    }

    @Test
    public void testCalculateMinRelativeToMaxWithoutMultipleOf() {
        BigDecimal max = new BigDecimal("1000");

        BigDecimal result = RandomNumberGenerator.calculateMinRelativeToMax(max, null);

        BigDecimal expected = max.subtract(max.multiply(BigDecimal.valueOf(2)).max(RandomNumberGenerator.THOUSAND));
        assertEquals(expected, result);
    }

    @Test
    public void testCalculateMaxRelativeToMinWithMultipleOf() {
        BigDecimal min = new BigDecimal("1000");
        Number multipleOf = new BigDecimal("10");

        BigDecimal result = RandomNumberGenerator.calculateMaxRelativeToMin(min, multipleOf);

        BigDecimal expected = min.add(new BigDecimal(multipleOf.toString()).abs().multiply(RandomNumberGenerator.HUNDRED));
        assertEquals(expected, result);
    }

    @Test
    public void testCalculateMaxRelativeToMinWithoutMultipleOf() {
        BigDecimal min = new BigDecimal("1000");

        BigDecimal result = RandomNumberGenerator.calculateMaxRelativeToMin(min, null);

        BigDecimal expected = min.add(min.multiply(BigDecimal.valueOf(2)).max(RandomNumberGenerator.THOUSAND));
        assertEquals(expected, result);
    }

    @Test
    public void testHandlesWithIntegerType() {
        OpenApi30Schema schema = new OpenApi30SchemaImpl();
        schema.setType(OpenApiConstants.TYPE_INTEGER);

        assertTrue(generator.handles(schema));
    }

    @Test
    public void testHandlesWithNumberType() {
        OpenApi30Schema schema = new OpenApi30SchemaImpl();
        schema.setType(OpenApiConstants.TYPE_NUMBER);

        assertTrue(generator.handles(schema));
    }

    @Test
    public void testHandlesWithOtherType() {
        OpenApi30Schema schema = new OpenApi30SchemaImpl();
        schema.setType("string");

        assertFalse(generator.handles(schema));
    }

    @Test
    public void testHandlesWithNullType() {
        OpenApi30Schema schema = new OpenApi30SchemaImpl();
        schema.setType(null);

        assertFalse(generator.handles(schema));
    }

    @Test
    public void testHandlesWithNullSchema() {
        assertFalse(generator.handles(null));
    }

    @ParameterizedTest(name = "number={0}, expectedSignificance={1}")
    @MethodSource("findLeastSignificantDecimalPlaceArguments")
    public void findLeastSignificantDecimalPlace(BigDecimal number, int expectedSignificance) {
        assertEquals(expectedSignificance, generator.findLeastSignificantDecimalPlace(number));
    }
}
