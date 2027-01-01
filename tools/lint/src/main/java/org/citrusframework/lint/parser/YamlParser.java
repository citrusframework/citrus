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
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.function.IntUnaryOperator;

import org.citrusframework.lint.model.Diagnostic;
import org.citrusframework.lint.model.Source;
import org.citrusframework.lint.model.Span;
import org.citrusframework.lint.rules.Rule;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.error.Mark;
import org.yaml.snakeyaml.error.MarkedYAMLException;
import org.yaml.snakeyaml.error.YAMLException;
import org.yaml.snakeyaml.nodes.MappingNode;
import org.yaml.snakeyaml.nodes.Node;
import org.yaml.snakeyaml.nodes.ScalarNode;
import org.yaml.snakeyaml.nodes.SequenceNode;
import org.yaml.snakeyaml.nodes.Tag;

/** Compose only. No YAML constructor is invoked on the document. */
public final class YamlParser {
    private static final Set<Tag> SCALARS = Set.of(Tag.STR, Tag.NULL, Tag.BOOL, Tag.INT, Tag.FLOAT, Tag.TIMESTAMP);

    private final Source source;
    private final Limits limits;
    private final Set<Node> active = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Set<Node> seen = Collections.newSetFromMap(new IdentityHashMap<>());
    private final IntUnaryOperator offsets;
    private int aliases;
    private int expanded;
    private int position;

    private YamlParser(Source source, Limits limits) {
        this.source = source;
        this.limits = limits;
        offsets = originalOffsets(source.text());
    }

    public static Parsed parse(Source source, Limits limits) {
        if (limits.exceedsBytes(source.text())) {
            return Parsed.failure(source, Diagnostic.at(Rule.DSL_PARSE_ERROR, source, 0, 0,
                    "Input exceeds " + limits.bytes() + " bytes"));
        }
        return new YamlParser(source, limits).parse();
    }

    private Parsed parse() {
        var options = new LoaderOptions();
        options.setAllowDuplicateKeys(false);
        options.setAllowRecursiveKeys(false);
        options.setCodePointLimit(limits.bytes());
        options.setNestingDepthLimit(limits.depth());
        options.setMaxAliasesForCollections(limits.aliases());
        try {
            // compose (unlike composeAll) requires a single document.
            Node root;
            var yaml = new Yaml(options);
            try {
                root = yaml.compose(new StringReader(source.text()));
            } catch (IllegalArgumentException e) {
                // SnakeYAML can propagate parseInt or Character.toChars failures for Unicode escapes.
                return error("Invalid YAML escape: " + e.getMessage());
            }
            if (root == null) {
                return error("Expected a YAML document");
            }
            return Parsed.success(source, visit(root, "", span(root), 0, false));
        } catch (MarkedYAMLException e) {
            position = offset(e.getProblemMark());
            return error(e.getProblem());
        } catch (YAMLException e) {
            return error(e.getMessage());
        }
    }

    private Parsed error(String message) {
        return Parsed.failure(source, Diagnostic.at(Rule.DSL_PARSE_ERROR, source, position, position, message));
    }

    private MarkedNode visit(Node node, String name, Span key, int depth, boolean expanding) {
        boolean alias = enter(node, expanding);
        Span value = span(node);
        String text = "";
        MarkedNode.Kind kind;
        List<MarkedNode> fields = List.of();
        List<MarkedNode> items = List.of();
        IntUnaryOperator mapping = ignored -> value.start();
        if (node instanceof ScalarNode scalar && SCALARS.contains(node.getTag())) {
            kind = MarkedNode.Kind.SCALAR;
            text = scalar.getValue();
            mapping = scalarOffsets(scalar, value);
        } else if (depth >= limits.depth()) {
            throw new YAMLException("YAML nesting depth exceeded");
        } else if (node instanceof SequenceNode sequence && Tag.SEQ.equals(node.getTag())) {
            kind = MarkedNode.Kind.SEQUENCE;
            items = new ArrayList<>();
            for (Node child : sequence.getValue()) {
                items.add(visit(child, "", span(child), depth + 1, expanding || alias));
            }
        } else if (node instanceof MappingNode map && Tag.MAP.equals(node.getTag())) {
            kind = MarkedNode.Kind.MAPPING;
            fields = fields(map, depth + 1, expanding || alias);
        } else {
            throw new YAMLException("Unsupported YAML tag: " + node.getTag());
        }
        active.remove(node);
        return new MarkedNode(kind, name, "", node.getTag().getValue(), text, key, value, fields, items, mapping);
    }

    private List<MarkedNode> fields(MappingNode map, int depth, boolean expanding) {
        var names = new HashSet<String>();
        var fields = new ArrayList<MarkedNode>();
        for (var tuple : map.getValue()) {
            Node key = tuple.getKeyNode();
            enter(key, expanding);
            if (!(key instanceof ScalarNode scalar) || !SCALARS.contains(key.getTag())) {
                throw new YAMLException("Expected a scalar YAML key");
            }
            if (!names.add(scalar.getValue())) {
                throw new YAMLException("Duplicate YAML key: " + scalar.getValue());
            }
            active.remove(key);
            fields.add(visit(tuple.getValueNode(), scalar.getValue(), span(key), depth, expanding));
        }
        return fields;
    }

    private boolean enter(Node node, boolean expanding) {
        position = offset(node.getStartMark());
        if (++expanded > limits.expandedNodes()) {
            throw new YAMLException("YAML expanded node limit exceeded");
        }
        if (!active.add(node)) {
            throw new YAMLException("Recursive YAML alias");
        }
        // Charge the alias token once, but charge all descendants on each expansion.
        boolean alias = !seen.add(node);
        if (alias && !expanding && ++aliases > limits.aliases()) {
            throw new YAMLException("YAML alias limit exceeded");
        }
        return alias;
    }

    private IntUnaryOperator scalarOffsets(ScalarNode node, Span span) {
        int quote = node.isPlain() ? 0 : 1;
        String text = node.getValue();
        // Marks may include an anchor or tag before the actual scalar.
        int start = span.end() - quote - text.length();
        if (start >= span.start() + quote && source.text().startsWith(text, start)) {
            return index -> start + index;
        }
        return ignored -> span.start();
    }

    private Span span(Node node) {
        return new Span(source.path(), offset(node.getStartMark()), offset(node.getEndMark()));
    }

    private int offset(Mark mark) {
        return mark == null ? 0 : offsets.applyAsInt(mark.getIndex());
    }

    // SnakeYAML marks count code points, while Java substrings use UTF-16 indices.
    private static IntUnaryOperator originalOffsets(String text) {
        int count = text.codePointCount(0, text.length());
        if (count == text.length()) {
            return IntUnaryOperator.identity();
        }
        int[] indices = new int[count + 1];
        for (int i = 0; i < count; i++) {
            indices[i + 1] = indices[i] + Character.charCount(text.codePointAt(indices[i]));
        }
        return i -> indices[i];
    }
}
