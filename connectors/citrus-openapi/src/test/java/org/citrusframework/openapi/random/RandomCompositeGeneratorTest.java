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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.assertArg;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.atMost;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class RandomCompositeGeneratorTest {

    private RandomCompositeGenerator generator;
    private RandomContext mockContext;
    private RandomModelBuilder builderSpy;

    @BeforeEach
    public void setUp() {
        generator = new RandomCompositeGenerator();
        mockContext = mock(RandomContext.class);
        builderSpy = spy(new RandomModelBuilder(true));

        when(mockContext.getRandomModelBuilder()).thenReturn(builderSpy);
    }

    @Test
    public void testHandlesCompositeSchema() {
        OpenApi30Schema schema = new OpenApi30SchemaImpl();
        schema.addAllOf(new OpenApi30SchemaImpl());

        assertThat(generator.handles(schema)).isTrue();
    }

    @Test
    public void testGenerateAllOf() {
        OpenApi30Schema schema = new OpenApi30SchemaImpl();
        schema.addAllOf(new OpenApi30SchemaImpl());
        schema.addAllOf(new OpenApi30SchemaImpl());
        schema.addAllOf(new OpenApi30SchemaImpl());

        generator.generateIntoContext(mockContext, schema);

        verify(builderSpy).object(any());
        verify(mockContext).generate(schema.getAllOf().get(0));
        verify(mockContext).generate(schema.getAllOf().get(1));
        verify(mockContext).generate(schema.getAllOf().get(2));
    }

    @Test
    public void testGenerateAnyOf() {
        OpenApi30Schema schema = new OpenApi30SchemaImpl();
        schema.addAnyOf(new OpenApi30SchemaImpl());
        schema.addAnyOf(new OpenApi30SchemaImpl());
        schema.addAnyOf(new OpenApi30SchemaImpl());

        generator.generateIntoContext(mockContext, schema);

        verify(builderSpy, atMost(2)).object(any());
        verify(mockContext, atLeast(1)).generate(assertArg(arg -> assertThat(schema.getAnyOf()).contains((OpenApi30Schema) arg)));
        verify(mockContext, atMost(3)).generate(assertArg(arg -> assertThat(schema.getAnyOf()).contains((OpenApi30Schema) arg)));
    }

    @Test
    public void testGenerateOneOf() {
        OpenApi30Schema schema = new OpenApi30SchemaImpl();
        schema.addOneOf(new OpenApi30SchemaImpl());
        schema.addOneOf(new OpenApi30SchemaImpl());
        schema.addOneOf(new OpenApi30SchemaImpl());

        generator.generateIntoContext(mockContext, schema);

        verify(builderSpy, atLeastOnce()).object(any());
        verify(mockContext).generate(any(Schema.class));
    }

    @Test
    public void testGenerateWithNoCompositeSchema() {
        OpenApi30Schema schema = new OpenApi30SchemaImpl();

        generator.generateIntoContext(mockContext, schema);

        verify(builderSpy, never()).object(any());
        verify(mockContext, never()).generate(any(Schema.class));
    }
}
