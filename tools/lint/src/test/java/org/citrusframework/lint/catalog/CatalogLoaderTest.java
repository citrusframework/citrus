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

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.node.ObjectNode;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CatalogLoaderTest {

    private static final String ROOT = "META-INF/citrus-lint/catalog/";
    private final ClassLoader loader = getClass().getClassLoader();

    @Test
    void loadsOnlyVersionMatchedPrivateAssets() throws IOException {
        String version = read("META-INF/citrus-lint/version.txt").strip();
        String dir = ROOT + "citrus/" + version + "/";
        CatalogBundle bundle = CatalogLoader.load(replace("citrus-catalog/index.json",
                read(ROOT + "index.json").replace(version, "stale")), version);
        assertTrue(bundle.entries("functions").has("randomString"));
        byte[] template = bundle.schema("citrus-template.json");
        assertTrue(template.length > 0);
        byte first = template[0];
        template[0]++;
        assertEquals(first, bundle.schema("citrus-template.json")[0]);
        ((ObjectNode) bundle.entries("functions")).remove("randomString");
        assertTrue(bundle.entries("functions").has("randomString"));

        String functions = "citrus-catalog-aggregate-functions.json";
        String index = read(dir + "index.json");
        assertAll(
                () -> rejects(ROOT + "index.json", "{", version),
                () -> rejects(ROOT + "index.json", read(ROOT + "index.json").replace("citrus/", "../"), version),
                () -> rejects(dir + "index.json", index.replace(version, "stale"), version),
                () -> rejects(dir + "index.json", index.replace(functions, "/functions.json"), version),
                () -> rejects(dir + "index.json", index.replace(functions, "citrus-catalog-aggregate-endpoints.json"), version),
                () -> rejects(dir + functions, read(dir + "citrus-catalog-aggregate-endpoints.json"), version),
                () -> rejects(dir + functions, null, version),
                () -> rejects(dir + functions, "{}", version),
                () -> rejects(dir + "citrus-testcase.json", "[", version),
                () -> rejects(dir + "citrus-template.json", "{}", version),
                () -> rejects(dir + "citrus-template.json", """
                        {"$schema":"http://json-schema.org/draft-07/schema#","type":42}
                        """, version),
                () -> rejects(dir + "citrus-testcase.xsd", "<invalid/>", version),
                () -> assertThrows(IOException.class, () -> CatalogLoader.load(loader, "latest")),
                () -> assertThrows(IOException.class, () -> CatalogLoader.load(loader, version + "-other")));
    }

    private String read(String name) throws IOException {
        try (InputStream input = loader.getResourceAsStream(name)) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private void rejects(String name, String content, String version) {
        assertThrows(IOException.class, () -> CatalogLoader.load(replace(name, content), version), name);
    }

    private ClassLoader replace(String path, String content) {
        return new ClassLoader(loader) {
            @Override
            public InputStream getResourceAsStream(String name) {
                if (name.equals(path)) {
                    return content == null ? null : new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8));
                }
                if (name.startsWith("citrus-catalog/")) {
                    return super.getResourceAsStream(ROOT + name.substring("citrus-catalog/".length()));
                }
                return super.getResourceAsStream(name);
            }
        };
    }
}
