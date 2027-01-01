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

package org.citrusframework.jbang.cli;

import org.aesh.command.metadata.MetadataProviderRegistry;
import org.aesh.command.metadata.MetadataRegistry;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AeshMetadataRegistryTest {

    @Test
    void shouldGenerateMetadataRegistryWithStableName() throws ClassNotFoundException {
        Class<?> registry = Class.forName("org.citrusframework.jbang.cli._AeshMetadataRegistry");

        assertTrue(MetadataRegistry.class.isAssignableFrom(registry));
    }

    @Test
    void shouldUseGeneratedMetadataInTests() {
        assertNotNull(MetadataProviderRegistry.getProvider(CitrusJBangMain.class));
    }
}
