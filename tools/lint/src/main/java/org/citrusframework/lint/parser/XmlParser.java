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

package org.citrusframework.lint.parser;

import java.io.StringReader;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.IntUnaryOperator;
import java.util.stream.IntStream;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

import org.citrusframework.lint.model.Diagnostic;
import org.citrusframework.lint.model.Source;
import org.citrusframework.lint.model.Span;
import org.citrusframework.lint.rules.Rule;

/** StAX supplies decoded values and checks syntax. A parallel cursor retains original token positions. */
public final class XmlParser {
    public static final String NAMESPACE = "http://citrusframework.org/schema/xml/testcase";

    private final Source source;
    private final String xml;
    private final Limits limits;
    private int cursor;
    private int nodes;
    private boolean xml11;

    private XmlParser(Source source, Limits limits) {
        this.source = source;
        xml = source.text();
        this.limits = limits;
        cursor = xml.startsWith("\uFEFF") ? 1 : 0;
    }

    public static Parsed parse(Source source, Limits limits) {
        return parse(source, limits, ignored -> { });
    }

    static Parsed parse(Source source, Limits limits, Consumer<String> onExternalResolution) {
        if (limits.exceedsBytes(source.text())) {
            return Parsed.failure(source, Diagnostic.at(Rule.DSL_PARSE_ERROR, source, 0, 0,
                    "Input exceeds " + limits.bytes() + " bytes"));
        }
        XMLInputFactory factory;
        try {
            factory = XmlSecurity.inputFactory(onExternalResolution);
        } catch (IllegalArgumentException | javax.xml.stream.FactoryConfigurationError e) {
            return Parsed.failure(source, Diagnostic.at(Rule.LINT_INTERNAL, source.path(), "Cannot secure XML parser"));
        }
        var parser = new XmlParser(source, limits);
        try {
            var reader = factory.createXMLStreamReader(new StringReader(parser.xml.substring(parser.cursor)));
            try {
                return parser.read(reader);
            } finally {
                reader.close();
            }
        } catch (XMLStreamException e) {
            int at = parser.cursor;
            if (e.getLocation() != null) {
                at = Math.clamp(e.getLocation().getCharacterOffset(), at, parser.xml.length());
            }
            return Parsed.failure(source, Diagnostic.at(Rule.DSL_PARSE_ERROR, source, at, at, e.getMessage()));
        }
    }

    private Parsed read(XMLStreamReader reader) throws XMLStreamException {
        xml11 = "1.1".equals(reader.getVersion());
        var stack = new ArrayDeque<Element>();
        MarkedNode root = null;
        while (reader.hasNext()) {
            switch (reader.next()) {
                case XMLStreamConstants.DTD, XMLStreamConstants.ENTITY_REFERENCE ->
                        throw new XMLStreamException("DOCTYPE and custom entities are forbidden");
                case XMLStreamConstants.START_ELEMENT -> {
                    if (stack.size() >= limits.depth()) {
                        throw new XMLStreamException("XML depth limit exceeded");
                    }
                    if (!stack.isEmpty()) {
                        content(stack.peek());
                    } else {
                        skipProlog();
                    }
                    var element = start(reader, stack.isEmpty() ? reader.getPrefix().isEmpty() : stack.peek().implicit);
                    if (stack.isEmpty() && !NAMESPACE.equals(element.namespace)) {
                        return Parsed.failure(source, Diagnostic.at(Rule.DSL_ROOT_ERROR, source, element.key,
                                "Expected XML namespace " + NAMESPACE));
                    }
                    stack.push(element);
                }
                case XMLStreamConstants.CHARACTERS, XMLStreamConstants.CDATA, XMLStreamConstants.SPACE -> {
                    if (!stack.isEmpty()) {
                        stack.peek().text.append(reader.getText());
                    }
                }
                case XMLStreamConstants.END_ELEMENT -> {
                    var element = stack.pop();
                    if (!element.empty) {
                        content(element);
                        cursor = xml.indexOf('>', cursor) + 1;
                    }
                    var node = element.finish(span(element.key.start(), cursor));
                    if (stack.isEmpty()) {
                        root = node;
                    } else {
                        stack.peek().children.add(node);
                    }
                }
                default -> { /* Comments and processing instructions are skipped by the lexical cursor. */ }
            }
        }
        return Parsed.success(source, root);
    }

    private void skipProlog() {
        do {
            cursor = xml.indexOf('<', cursor);
        } while (skipMarkup());
    }

    private boolean skipMarkup() {
        if (xml.startsWith("<!--", cursor)) {
            cursor = xml.indexOf("-->", cursor + 4) + 3;
        } else if (xml.startsWith("<?", cursor)) {
            cursor = xml.indexOf("?>", cursor + 2) + 2;
        } else {
            return false;
        }
        return true;
    }

    private Element start(XMLStreamReader reader, boolean implicit) throws XMLStreamException {
        nodes += 1 + reader.getAttributeCount();
        if (nodes > limits.expandedNodes()) {
            throw new XMLStreamException("XML node limit exceeded");
        }
        int start = cursor++;
        String name = reader.getLocalName();
        cursor += name.length() + (reader.getPrefix().isEmpty() ? 0 : reader.getPrefix().length() + 1);
        Span key = span(start, cursor);
        var attributes = attributes();
        implicit &= !attributes.containsKey("xmlns");
        String namespace = Objects.requireNonNullElse(reader.getNamespaceURI(), implicit ? NAMESPACE : "");
        if ("http://www.w3.org/2001/XInclude".equals(namespace)) {
            throw new XMLStreamException("XInclude is forbidden");
        }
        var element = new Element(name, namespace, key, implicit, xml.charAt(cursor - 2) == '/');
        for (int i = 0; i < reader.getAttributeCount(); i++) {
            String local = reader.getAttributeLocalName(i);
            String prefix = reader.getAttributePrefix(i);
            Attribute token = attributes.get(prefix.isEmpty() ? local : prefix + ":" + local);
            var offsets = new Offsets();
            offsets.append(xml, xml11, token.value.start(), token.value.end(), false);
            element.fields.add(new MarkedNode(MarkedNode.Kind.ATTRIBUTE, local,
                    Objects.requireNonNullElse(reader.getAttributeNamespace(i), ""), "", reader.getAttributeValue(i),
                    token.key, token.value, List.of(), List.of(), offsets.finish(token.value.start())));
        }
        return element;
    }

    private record Attribute(Span key, Span value) { }

    private Map<String, Attribute> attributes() {
        Map<String, Attribute> attributes = new HashMap<>();
        while (true) {
            skipWhitespace();
            if (xml.charAt(cursor) == '/' || xml.charAt(cursor) == '>') {
                cursor += xml.charAt(cursor) == '/' ? 2 : 1;
                return attributes;
            }
            int start = cursor;
            while (xml.charAt(cursor) != '=' && !whitespace()) {
                cursor++;
            }
            Span key = span(start, cursor);
            cursor = xml.indexOf('=', cursor) + 1;
            skipWhitespace();
            char quote = xml.charAt(cursor++);
            int end = xml.indexOf(quote, cursor);
            attributes.put(xml.substring(start, key.end()), new Attribute(key, span(cursor, end)));
            cursor = end + 1;
        }
    }

    private boolean whitespace() {
        char ch = xml.charAt(cursor);
        return Character.isWhitespace(ch) || (xml11 && ch == '\u0085');
    }

    private void skipWhitespace() {
        while (whitespace()) {
            cursor++;
        }
    }

    private Span span(int start, int end) {
        return new Span(source.path(), start, end);
    }

    private void content(Element element) {
        while (true) {
            int end = xml.indexOf('<', cursor);
            element.offsets.append(xml, xml11, cursor, end, false);
            cursor = end;
            if (xml.startsWith("<![CDATA[", cursor)) {
                int close = xml.indexOf("]]>", cursor + 9);
                element.offsets.append(xml, xml11, cursor + 9, close, true);
                cursor = close + 3;
            } else if (!skipMarkup()) {
                return;
            }
        }
    }

    private static final class Offsets {
        private final IntStream.Builder positions = IntStream.builder();
        private int last = -1;

        void append(String xml, boolean xml11, int start, int end, boolean literal) {
            for (int i = start; i < end; i++) {
                positions.add(i);
                if (!literal && xml.charAt(i) == '&') {
                    int close = xml.indexOf(';', i);
                    if (xml.startsWith("&#", i)) {
                        boolean hex = xml.startsWith("&#x", i);
                        int code = Integer.parseInt(xml, i + (hex ? 3 : 2), close, hex ? 16 : 10);
                        if (Character.isSupplementaryCodePoint(code)) {
                            positions.add(i);
                        }
                    }
                    i = close;
                } else if (xml.startsWith("\r\n", i) || (xml11 && xml.startsWith("\r\u0085", i))) {
                    i++;
                }
                last = i + 1;
            }
        }

        IntUnaryOperator finish(int fallback) {
            int[] map = positions.add(last < 0 ? fallback : last).build().toArray();
            return offset -> map[offset];
        }
    }

    private static final class Element {
        final String name;
        final String namespace;
        final Span key;
        final boolean implicit;
        final boolean empty;
        final StringBuilder text = new StringBuilder();
        final Offsets offsets = new Offsets();
        final List<MarkedNode> fields = new ArrayList<>();
        final List<MarkedNode> children = new ArrayList<>();

        Element(String name, String namespace, Span key, boolean implicit, boolean empty) {
            this.name = name;
            this.namespace = namespace;
            this.key = key;
            this.implicit = implicit;
            this.empty = empty;
        }

        MarkedNode finish(Span span) {
            return new MarkedNode(MarkedNode.Kind.ELEMENT, name, namespace, "", text.toString(),
                    key, span, fields, children, offsets.finish(key.start()));
        }
    }
}
