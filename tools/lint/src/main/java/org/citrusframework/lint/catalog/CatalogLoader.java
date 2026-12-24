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
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.dom.DOMSource;
import javax.xml.validation.SchemaFactory;

import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import org.w3c.dom.Element;
import org.xml.sax.SAXException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Reads only the generator output packaged under the lint module's private root. */
public final class CatalogLoader {

    private static final String ROOT = "META-INF/citrus-lint/catalog/";
    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .enable(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY)
            .build();
    private static final String DRAFT_7 = "http://json-schema.org/draft-07/schema#";
    private static final Map<String, Aggregate> CATALOGS = Map.of(
            "actions", new Aggregate("test-actions", Set.of("testAction", "testActionGroup")),
            "containers", new Aggregate("test-containers", Set.of("testContainer")),
            "endpoints", new Aggregate("endpoints", Set.of("testEndpoint", "testEndpointGroup")),
            "functions", new Aggregate("functions", Set.of("testFunction")),
            "validationMatcher", new Aggregate("validation-matcher", Set.of("testValidationMatcher")),
            "validators", new Aggregate("validators", Set.of("messageValidator")),
            "infraServices", new Aggregate("infra-services", Set.of("testInfraService")));
    private static final Map<String, String> SCHEMAS = Map.of(
            "citrus-yaml", "citrus-testcase.json",
            "citrus-template", "citrus-template.json",
            "citrus-xml-io", "citrus-testcase.xsd");

    private record Aggregate(String suffix, Set<String> kinds) {
    }

    private CatalogLoader() {
    }

    public static CatalogBundle load(ClassLoader loader, String version) throws IOException {
        if (version == null || !version.matches("[a-zA-Z0-9][a-zA-Z0-9._+-]*") || version.equals("latest")) {
            throw new IOException("Invalid lint catalog version " + version);
        }
        String directory = ROOT + "citrus/" + version + "/";
        JsonNode index = versionIndex(loader, version);
        Map<String, JsonNode> catalogs = new HashMap<>();
        for (var catalog : CATALOGS.entrySet()) {
            String file = "citrus-catalog-aggregate-" + catalog.getValue().suffix() + ".json";
            verifyDescriptor(index.path("catalogs").path(catalog.getKey()), version, file);
            JsonNode entries = parse(read(loader, directory + file), file);
            for (var item : entries.properties()) {
                JsonNode entry = item.getValue();
                String kind = entry.path("kind").stringValue();
                if (!item.getKey().equals(entry.path("name").stringValue())
                        || kind == null || !catalog.getValue().kinds().contains(kind)) {
                    throw new IOException("Invalid entry in " + file);
                }
            }
            catalogs.put(catalog.getKey(), entries);
        }

        Schema metaSchema = draft7MetaSchema();
        Map<String, byte[]> schemas = new HashMap<>();
        Set<String> xmlActions = new HashSet<>();
        for (var schema : SCHEMAS.entrySet()) {
            String file = schema.getValue();
            verifyDescriptor(index.path("schemas").path(schema.getKey()), version, file);
            byte[] data = read(loader, directory + file);
            if (file.endsWith(".xsd")) {
                verifyXsd(data, xmlActions);
            } else {
                JsonNode document = parse(data, file);
                if (!DRAFT_7.equals(document.path("$schema").stringValue()) || !metaSchema.validate(document).isEmpty()) {
                    throw new IOException("Invalid lint schema " + file);
                }
            }
            schemas.put(file, data);
        }
        return new CatalogBundle(schemas, catalogs, xmlActions);
    }

    private static JsonNode versionIndex(ClassLoader loader, String version) throws IOException {
        JsonNode definitions = parse(read(loader, ROOT + "index.json"), "index.json").path("definitions");
        String expected = "citrus/" + version + "/index.json";
        boolean found = false;
        for (JsonNode definition : definitions) {
            if (version.equals(definition.path("version").stringValue())) {
                if (found || !expected.equals(definition.path("fileName").stringValue())) {
                    throw new IOException("Invalid lint catalog path for " + version);
                }
                found = true;
            }
        }
        if (!definitions.isArray() || !found) {
            throw new IOException("Missing lint catalog for " + version);
        }
        JsonNode index = parse(read(loader, ROOT + expected), expected);
        if (!version.equals(index.path("version").stringValue()) || index.path("catalogs").size() != CATALOGS.size()) {
            throw new IOException("Invalid lint catalog index for " + version);
        }
        return index;
    }

    private static void verifyDescriptor(JsonNode descriptor, String version, String file) throws IOException {
        if (!version.equals(descriptor.path("version").stringValue()) || !file.equals(descriptor.path("file").stringValue())) {
            throw new IOException("Invalid lint catalog descriptor for " + file);
        }
    }

    private static byte[] read(ClassLoader loader, String path) throws IOException {
        try (var input = loader.getResourceAsStream(path)) {
            if (input == null) {
                throw new IOException("Missing lint resource " + path);
            }
            return input.readAllBytes();
        }
    }

    private static JsonNode parse(byte[] data, String file) throws IOException {
        try {
            JsonNode node = JSON.readTree(data);
            if (!node.isObject() || node.isEmpty()) {
                throw new IOException("Expected non-empty JSON object in " + file);
            }
            return node;
        } catch (JacksonException e) {
            throw new IOException("Invalid lint resource " + file, e);
        }
    }

    private static Schema draft7MetaSchema() throws IOException {
        SchemaRegistry registry = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_7,
                builder -> builder.schemaLoader(loader -> loader.fetchRemoteResources(false)));
        try (var stream = SchemaRegistry.class.getResourceAsStream("/draft-07/schema")) {
            if (stream == null) {
                throw new IOException("Missing bundled draft-07 metaschema");
            }
            return registry.getSchema(stream);
        }
    }

    private static void verifyXsd(byte[] data, Set<String> xmlActions) throws IOException {
        try {
            var parser = DocumentBuilderFactory.newDefaultNSInstance();
            parser.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            parser.setXIncludeAware(false);
            parser.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            parser.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            SchemaFactory factory = SchemaFactory.newDefaultInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setProperty(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            var document = parser.newDocumentBuilder().parse(new ByteArrayInputStream(data));
            factory.newSchema(new DOMSource(document));

            var types = document.getElementsByTagNameNS(XMLConstants.W3C_XML_SCHEMA_NS_URI, "complexType");
            for (int i = 0; i < types.getLength(); i++) {
                var type = (Element) types.item(i);
                if (!"TestActions".equals(type.getAttribute("name"))) {
                    continue;
                }
                var elements = type.getElementsByTagNameNS(XMLConstants.W3C_XML_SCHEMA_NS_URI, "element");
                for (int j = 0; j < elements.getLength(); j++) {
                    String ref = ((Element) elements.item(j)).getAttribute("ref");
                    if (!ref.isEmpty()) {
                        xmlActions.add(ref.substring(ref.indexOf(':') + 1));
                    }
                }
            }
            if (xmlActions.isEmpty()) {
                throw new IOException("Missing TestActions in citrus-testcase.xsd");
            }
        } catch (ParserConfigurationException | SAXException e) {
            throw new IOException("Invalid lint schema citrus-testcase.xsd", e);
        }
    }
}
