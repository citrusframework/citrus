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

import static org.citrusframework.openapi.OpenApiConstants.FORMAT_DATE;
import static org.citrusframework.openapi.OpenApiConstants.FORMAT_DATE_TIME;
import static org.citrusframework.openapi.OpenApiConstants.FORMAT_UUID;
import static org.citrusframework.openapi.OpenApiConstants.TYPE_BOOLEAN;
import static org.citrusframework.openapi.OpenApiConstants.TYPE_STRING;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class OasRandomConfigurationTest {

    private RandomConfiguration randomConfiguration;

    @BeforeEach
    public void setUp() {
        randomConfiguration = RandomConfiguration.RANDOM_CONFIGURATION;
    }

    private static Schema schema(String type, String format) {
        var schema = new OpenApi30SchemaImpl();
        schema.setType(type);
        schema.setFormat(format);
        return schema;
    }

    private void assertGeneratorHandles(Schema schema) {
        RandomGenerator generator = randomConfiguration.getGenerator(schema);
        assertNotNull(generator);
        assertTrue(generator.handles(schema));
    }

    @Test
    public void testGetGeneratorForDateFormat() {
        assertGeneratorHandles(schema(TYPE_STRING, FORMAT_DATE));
    }

    @Test
    public void testGetGeneratorForDateTimeFormat() {
        assertGeneratorHandles(schema(TYPE_STRING, FORMAT_DATE_TIME));
    }

    @Test
    public void testGenerateDateTimeUsesRfc3339Format() {
        Schema schema = schema(TYPE_STRING, FORMAT_DATE_TIME);

        RandomContext mockContext = mock(RandomContext.class);
        RandomModelBuilder mockBuilder = mock(RandomModelBuilder.class);
        when(mockContext.getRandomModelBuilder()).thenReturn(mockBuilder);

        randomConfiguration.getGenerator(schema).generateIntoContext(mockContext, schema);

        verify(mockBuilder).appendSimpleQuoted("citrus:currentDate('yyyy-MM-dd'T'HH:mm:ssXXX')");
    }

    @Test
    public void testGetGeneratorForUUIDFormat() {
        assertGeneratorHandles(schema(TYPE_STRING, FORMAT_UUID));
    }

    @Test
    public void testGetGeneratorForEmailFormat() {
        assertGeneratorHandles(schema(TYPE_STRING, "email"));
    }

    @Test
    public void testGetGeneratorForURIFormat() {
        assertGeneratorHandles(schema(TYPE_STRING, "uri"));
    }

    @Test
    public void testGetGeneratorForHostnameFormat() {
        assertGeneratorHandles(schema(TYPE_STRING, "hostname"));
    }

    @Test
    public void testGetGeneratorForIPv4Format() {
        assertGeneratorHandles(schema(TYPE_STRING, "ipv4"));
    }

    @Test
    public void testGetGeneratorForIPv6Format() {
        assertGeneratorHandles(schema(TYPE_STRING, "ipv6"));
    }

    @Test
    public void testGetGeneratorForBooleanType() {
        assertGeneratorHandles(schema(TYPE_BOOLEAN, null));
    }

    @Test
    public void testGetGeneratorForStringType() {
        assertGeneratorHandles(schema(TYPE_STRING, null));
    }

    @Test
    public void testGetGeneratorForNumberType() {
        assertGeneratorHandles(schema("number", null));
    }

    @Test
    public void testGetGeneratorForObjectType() {
        assertGeneratorHandles(schema("object", null));
    }

    @Test
    public void testGetGeneratorForArrayType() {
        assertGeneratorHandles(schema("array", null));
    }

    @Test
    public void testGetGeneratorForEnum() {
        var schema = new OpenApi30SchemaImpl();
        schema.setEnum(List.of(TextNode.valueOf("value1"), TextNode.valueOf("value2")));

        assertGeneratorHandles(schema);
    }

    @Test
    public void testGetGeneratorForNullSchema() {
        Schema schema = new OpenApi30SchemaImpl();
        RandomGenerator generator = randomConfiguration.getGenerator(schema);
        assertNotNull(generator);
        assertSame(generator, RandomGenerator.NOOP_RANDOM_GENERATOR);
    }
}
