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

import java.util.HashMap;
import java.util.Map;

import io.apitomy.datamodels.models.Schema;
import io.apitomy.datamodels.models.openapi.v3x.v30.OpenApi30SchemaImpl;
import org.citrusframework.openapi.OpenApiSpecification;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;

public class RandomContextTest {

    private OpenApiSpecification specificationMock;

    private RandomContext randomContext;

    private Map<String, Schema> schemaDefinitions;

    @BeforeEach
    public void setUp() {
        RandomModelBuilder randomModelBuilderMock = mock();
        specificationMock = mock();

        schemaDefinitions = new HashMap<>();

        randomContext = spy(new RandomContext(specificationMock, true));
        ReflectionTestUtils.setField(randomContext, "randomModelBuilder", randomModelBuilderMock);

        doReturn(schemaDefinitions).when(randomContext).getSchemaDefinitions();
    }

    @Test
    public void testGenerateWithResolvedSchema() {
        Schema oasSchema = new OpenApi30SchemaImpl();
        randomContext.generate(oasSchema);
        verify(randomContext).doGenerate(oasSchema);
    }

    @Test
    public void testGenerateWithReferencedSchema() {
        Schema referencedSchema = new OpenApi30SchemaImpl();
        schemaDefinitions.put("reference", referencedSchema);
        OpenApi30SchemaImpl oasSchema = new OpenApi30SchemaImpl();
        oasSchema.set$ref("reference");

        randomContext.generate(oasSchema);
        verify(randomContext).doGenerate(referencedSchema);
    }

    @Test
    public void testGetRandomModelBuilder() {
        assertNotNull(randomContext.getRandomModelBuilder());
    }

    @Test
    public void testGetSpecification() {
        assertEquals(specificationMock, randomContext.getSpecification());
    }

    @Test
    public void testCacheVariable() {
        HashMap<String, String> cachedValue1 = randomContext.get("testKey", k -> new HashMap<>());
        HashMap<String, String> cachedValue2 = randomContext.get("testKey", k -> new HashMap<>());

        assertSame(cachedValue1, cachedValue2);
    }
}
