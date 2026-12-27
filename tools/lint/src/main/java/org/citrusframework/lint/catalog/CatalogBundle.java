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

package org.citrusframework.lint.catalog;

import java.io.IOException;
import java.util.Map;
import java.util.Set;

import tools.jackson.databind.JsonNode;

/** Validated private resources for one Citrus version. */
public final class CatalogBundle {

    private final Map<String, byte[]> schemas;
    private final Map<String, JsonNode> catalogs;
    private final Set<String> xmlActions;

    CatalogBundle(Map<String, byte[]> schemas, Map<String, JsonNode> catalogs, Set<String> xmlActions) {
        this.xmlActions = Set.copyOf(xmlActions);
        this.schemas = Map.copyOf(schemas);
        this.catalogs = Map.copyOf(catalogs);
    }

    public boolean isXmlAction(String name) {
        return xmlActions.contains(name);
    }

    public byte[] schema(String file) throws IOException {
        byte[] bytes = schemas.get(file);
        if (bytes == null) {
            throw new IOException("Missing lint schema " + file);
        }
        return bytes.clone();
    }

    public JsonNode entries(String indexKey) throws IOException {
        JsonNode entries = catalogs.get(indexKey);
        if (entries == null) {
            throw new IOException("Missing lint catalog " + indexKey);
        }
        return entries.deepCopy();
    }
}
