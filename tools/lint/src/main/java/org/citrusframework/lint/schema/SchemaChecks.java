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

package org.citrusframework.lint.schema;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import javax.xml.XMLConstants;
import javax.xml.transform.sax.SAXSource;

import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import com.networknt.schema.path.NodePath;
import org.citrusframework.lint.catalog.CatalogBundle;
import org.citrusframework.lint.model.Diagnostic;
import org.citrusframework.lint.model.DslFile.Kind;
import org.citrusframework.lint.model.Source;
import org.citrusframework.lint.model.Span;
import org.citrusframework.lint.parser.MarkedNode;
import org.citrusframework.lint.parser.Parsed;
import org.citrusframework.lint.parser.XmlParser;
import org.citrusframework.lint.parser.XmlSecurity;
import org.citrusframework.lint.rules.Rule;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;
import org.xml.sax.helpers.AttributesImpl;
import org.xml.sax.helpers.DefaultHandler;
import org.xml.sax.helpers.XMLFilterImpl;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

public final class SchemaChecks {
    private static final Set<String> SUITE_FIELDS = Set.of("tests", "before-all", "before-each", "after-all",
            "after-each", "beforeAll", "beforeEach", "afterAll", "afterEach");
    private static final Set<String> TEST_ELEMENTS = Set.of("description", "variables", "endpoints",
            "configuration", "actions", "finally");
    private static final Map<CatalogBundle, Schemas> CACHE = new WeakHashMap<>();

    private record YamlSchema(JsonNode document, Schema validator) { }

    private record Schemas(YamlSchema test, YamlSchema template, javax.xml.validation.Schema xml) { }

    private SchemaChecks() {
    }

    private static synchronized Schemas schemas(CatalogBundle assets) throws IOException, SAXException {
        var schemas = CACHE.get(assets);
        if (schemas == null) {
            schemas = new Schemas(yaml(assets.schema("citrus-testcase.json")),
                    yaml(assets.schema("citrus-template.json")), XmlSecurity.schema(assets.schema("citrus-testcase.xsd")));
            CACHE.put(assets, schemas);
        }
        return schemas;
    }

    private static YamlSchema yaml(byte[] bytes) {
        var document = JsonMapper.shared().readTree(bytes);
        var registry = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_7,
                builder -> builder.schemaLoader(loader -> loader.fetchRemoteResources(false)));
        return new YamlSchema(document, registry.getSchema(document));
    }

    public static List<Diagnostic> validate(Parsed parsed, Kind kind, CatalogBundle assets) {
        if (parsed.root().isEmpty()) {
            return parsed.diagnostics();
        }
        var source = parsed.source();
        var root = parsed.root().orElseThrow();
        var issues = new ArrayList<Diagnostic>();
        boolean xml = source.format() == Source.Format.XML;
        MarkedNode invalid = xml ? invalidXmlRoot(root, kind) : invalidYamlRoot(root, kind);
        if (invalid != null) {
            return List.of(Diagnostic.at(Rule.DSL_ROOT_ERROR, source, invalid.keySpan(),
                    "Unexpected '" + invalid.name() + "' in " + kind + " document"));
        }
        try {
            var schemas = schemas(assets);
            if (xml) {
                var events = new Events(root, source, issues);
                var validator = XmlSecurity.validator(schemas.xml());
                validator.setErrorHandler(events.errors());
                validator.validate(new SAXSource(events, new InputSource()));
            } else {
                var schema = kind == Kind.TEMPLATE ? schemas.template() : schemas.test();
                validateYaml(source, root, schema, issues);
            }
        } catch (IOException | SAXException e) {
            issues.add(Diagnostic.at(Rule.LINT_INTERNAL, source.path(), "Cannot validate DSL schema: " + e.getMessage()));
        }
        return List.copyOf(issues);
    }

    private static MarkedNode invalidYamlRoot(MarkedNode root, Kind kind) {
        if (root.kind() != MarkedNode.Kind.MAPPING) {
            return root;
        }
        for (var field : root.fields()) {
            if (SUITE_FIELDS.contains(field.name()) || field.name().equals("test")
                    || field.name().equals("test-suite") != (kind == Kind.SUITE)) {
                return field;
            }
        }
        if (kind == Kind.SUITE) {
            var suite = root.field("test-suite").orElse(root);
            if (suite == root || suite.kind() != MarkedNode.Kind.MAPPING) {
                return suite;
            }
            for (var entry : suite.field("tests").map(MarkedNode::items).orElseGet(List::of)) {
                for (var field : entry.fields()) {
                    if (SUITE_FIELDS.contains(field.name()) || field.name().equals("test-suite")) {
                        return field;
                    }
                }
            }
        }
        return null;
    }

    private static MarkedNode invalidXmlRoot(MarkedNode root, Kind kind) {
        String expected = switch (kind) {
            case TEST -> "test";
            case SUITE -> "test-suite";
            case TEMPLATE -> "template";
        };
        if (!root.name().equals(expected)) {
            return root;
        }
        if (kind == Kind.TEST) {
            return misplacedHook(root);
        }
        for (var element : root.items()) {
            if (kind == Kind.SUITE && !SUITE_FIELDS.contains(element.name()) && !element.name().equals("description")) {
                return element;
            }
            if (element.name().equals("tests")) {
                for (var test : element.items()) {
                    for (var child : test.items()) {
                        if (!TEST_ELEMENTS.contains(child.name())) {
                            return child;
                        }
                    }
                }
            }
        }
        return null;
    }

    private static MarkedNode misplacedHook(MarkedNode element) {
        if (SUITE_FIELDS.contains(element.name())) {
            return element;
        }
        for (var child : element.items()) {
            var misplaced = misplacedHook(child);
            if (misplaced != null) {
                return misplaced;
            }
        }
        return null;
    }

    private static void validateYaml(Source source, MarkedNode root, YamlSchema schema, List<Diagnostic> issues) {
        var marks = new SourceMap(source, schema.document(), issues);
        var instance = marks.convert(root);
        var failures = new LinkedHashMap<Span, Diagnostic>();
        var errors = schema.validator().validate(instance);
        var parents = new HashSet<NodePath>();
        for (var error : errors) {
            for (var path = error.getInstanceLocation(); path.getNameCount() > 0; path = path.getParent()) {
                if (!parents.add(path.getParent())) {
                    break;
                }
            }
        }
        for (var error : errors) {
            if (parents.contains(error.getInstanceLocation()) && Set.of("oneOf", "anyOf", "type").contains(error.getKeyword())) {
                continue;
            }
            // Root dispatch has already excluded the alternative suite branch.
            var evaluated = error.getEvaluationPath();
            if (schema.document().has("anyOf") && evaluated.getNameCount() >= 2
                    && "anyOf".equals(evaluated.getElement(0)) && "0".equals(evaluated.getElement(1).toString())
                    && !instance.has("test-suite")) {
                continue;
            }
            var node = marks.lookup(error.getInstanceLocation(), error.getProperty());
            var location = error.getInstanceLocation();
            int size = location.getNameCount();
            if ("additionalProperties".equals(error.getKeyword()) && size >= 2
                    && "endpoints".equals(location.getElement(size - 2))
                    && source.hasEndpointBuilder(node.name()) && node.kind() == MarkedNode.Kind.MAPPING) {
                // The generated catalog cannot carry schemas for project-local endpoint builders.
                continue;
            }
            Span span = "additionalProperties".equals(error.getKeyword()) ? node.keySpan() : node.span();
            String message = error.getMessage();
            if ((node.name().equals("applyTemplate") || node.name().equals("apply-template"))
                    && node.field("name").isEmpty() && node.field("file").isEmpty()) {
                message = "Expected a template name or file";
            }
            failures.putIfAbsent(span, Diagnostic.at(Rule.DSL_SCHEMA_ERROR, source, span, message));
        }
        issues.addAll(failures.values());
    }

    /** Replay only already-secured parser events. No XML text, resolver or document schema is loaded. */
    private static final class Events extends XMLFilterImpl {
        private final MarkedNode root;
        private final Source source;
        private final List<Diagnostic> issues;
        private final Map<Span, Diagnostic> errors = new LinkedHashMap<>();
        private MarkedNode current;

        Events(MarkedNode root, Source source, List<Diagnostic> issues) {
            this.root = root;
            this.source = source;
            this.issues = issues;
        }

        DefaultHandler errors() {
            return new DefaultHandler() {
                @Override
                public void error(SAXParseException error) {
                    String message = error.getMessage();
                    var attribute = current.fields().stream()
                            .filter(field -> message.contains("'" + field.name() + "'")
                                    || message.contains("'" + field.text() + "'")).findFirst();
                    var span = attribute.map(MarkedNode::span).orElse(current.keySpan());
                    errors.putIfAbsent(span, Diagnostic.at(Rule.XML_SCHEMA_ERROR, source, span, message));
                }
            };
        }

        @Override
        public void parse(InputSource ignored) throws SAXException {
            getContentHandler().startDocument();
            emit(root, false);
            getContentHandler().endDocument();
            issues.addAll(errors.values());
        }

        private void emit(MarkedNode element, boolean action) throws SAXException {
            current = element;
            if (action && !XmlParser.NAMESPACE.equals(element.namespace())) {
                issues.add(Diagnostic.at(Rule.DSL_ROOT_ERROR, source, element.keySpan(), "Foreign action namespace"));
            }
            if (action && element.name().equals("apply-template")
                    && element.field("file").isEmpty() && element.field("name").isEmpty()) {
                issues.add(Diagnostic.at(Rule.XML_SCHEMA_ERROR, source, element.keySpan(), "Expected a template name or file"));
            }
            var attributes = new AttributesImpl();
            for (var field : element.fields()) {
                if (!XMLConstants.W3C_XML_SCHEMA_INSTANCE_NS_URI.equals(field.namespace())) {
                    attributes.addAttribute(field.namespace(), field.name(), field.name(), "CDATA", field.text());
                }
            }
            var handler = getContentHandler();
            handler.startElement(element.namespace(), element.name(), element.name(), attributes);
            if (!element.text().isEmpty()) {
                handler.characters(element.text().toCharArray(), 0, element.text().length());
            }
            boolean group = switch (element.name()) {
                case "actions", "finally", "before-all", "before-each", "after-all", "after-each",
                     "when", "error", "success", "action" -> true;
                default -> false;
            };
            for (var child : element.items()) {
                emit(child, group);
            }
            current = element;
            handler.endElement(element.namespace(), element.name(), element.name());
        }
    }
}
