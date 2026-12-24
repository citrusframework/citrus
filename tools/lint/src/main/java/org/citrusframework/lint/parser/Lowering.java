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

import java.util.ArrayList;
import java.util.List;
import java.util.NavigableSet;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

import org.citrusframework.lint.model.ActionNode;
import org.citrusframework.lint.model.Diagnostic;
import org.citrusframework.lint.model.DslFile;
import org.citrusframework.lint.model.Source;
import org.citrusframework.lint.model.Suite;
import org.citrusframework.lint.model.Template;
import org.citrusframework.lint.model.TestCase;
import org.citrusframework.lint.model.ValueNode;
import org.citrusframework.lint.rules.Rule;

/** Converts loader spellings into the common kebab-case vocabulary. */
public final class Lowering {
    private static final Set<String> MAPS = Set.of("variables", "parameters", "headers", "properties");
    private final NavigableSet<Integer> errorOffsets = new TreeSet<>();

    private Lowering(Source source, List<Diagnostic> issues) {
        issues.stream().filter(issue -> issue.path().equals(source.path()))
                .filter(issue -> issue.rule() == Rule.DSL_SCHEMA_ERROR || issue.rule() == Rule.XML_SCHEMA_ERROR)
                .forEach(issue -> errorOffsets.add(issue.span().start()));
    }

    public static DslFile lower(Source source, Parsed parsed, DslFile.Kind kind, List<Diagnostic> issues) {
        var lowering = new Lowering(source, issues);
        var root = parsed.root().orElseThrow();
        return new DslFile(source, kind, switch (kind) {
            case TEST -> lowering.test(root);
            case SUITE -> lowering.suite(root.field("test-suite").orElse(root));
            case TEMPLATE -> new Template(text(root, "name"), declarations(root, "parameters"),
                    globalContext(root), lowering.actions(root, "actions"));
        });
    }

    private static boolean globalContext(MarkedNode root) {
        return root.fields().stream().filter(field -> key(field).equals("global-context"))
                .findFirst().map(field -> field.kind() == MarkedNode.Kind.ATTRIBUTE
                        ? !Set.of("false", "0").contains(field.text().strip())
                        : YamlSpelling.booleanValue(field.text())).orElse(true);
    }

    private Suite suite(MarkedNode root) {
        var tests = children(root).filter(node -> node.name().equals("tests"))
                .flatMap(node -> node.items().stream()).map(this::test).toList();
        return new Suite(text(root, "name"), actions(root, "before-all"), actions(root, "before-each"),
                actions(root, "after-each"), actions(root, "after-all"), tests);
    }

    private TestCase test(MarkedNode root) {
        return new TestCase(text(root, "name"), declarations(root, "variables"), declarations(root, "endpoints"),
                actions(root, "actions"), actions(root, "finally"));
    }

    private static Stream<MarkedNode> children(MarkedNode node) {
        return Stream.concat(node.fields().stream(), node.items().stream());
    }

    private static String text(MarkedNode parent, String name) {
        return children(parent).filter(node -> key(node).equals(name)).map(MarkedNode::text).findFirst().orElse("");
    }

    private static List<ValueNode> declarations(MarkedNode parent, String name) {
        return children(parent).filter(node -> node.name().equals(name))
                .flatMap(node -> value(node, false).children().stream()).toList();
    }

    private List<ActionNode> actions(MarkedNode parent, String name) {
        return children(parent).filter(node -> key(node).equals(name)).flatMap(this::group).toList();
    }

    private Stream<ActionNode> group(MarkedNode node) {
        if (node.kind() == MarkedNode.Kind.MAPPING) {
            return node.fields().stream().map(this::action);
        }
        return node.items().stream().flatMap(item -> item.kind() == MarkedNode.Kind.ELEMENT
                ? Stream.of(item) : item.fields().stream()).map(this::action);
    }

    private ActionNode action(MarkedNode node) {
        var groups = new ArrayList<ActionNode.Group>();
        var values = new ArrayList<ValueNode>();
        var variables = new ArrayList<ValueNode>();
        String kind = key(node);
        for (var child : children(node).toList()) {
            String name = key(child);
            if (isGroup(kind, name)) {
                groups.add(new ActionNode.Group(name, group(child).toList()));
            } else if (kind.equals("create-variables") && name.equals("variable")) {
                variables.add(value(child, false));
            } else {
                values.add(value(child, false));
            }
        }
        if (!variables.isEmpty()) {
            values.add(new ValueNode("variables", "", node.keySpan(), node.span(), variables, node.offsetMap()));
        }
        Integer firstError = errorOffsets.ceiling(node.span().start());
        boolean invalid = errorOffsets.contains(node.keySpan().start())
                || firstError != null && firstError < node.span().end();
        return new ActionNode(kind, values, groups, node.keySpan(), invalid);
    }

    private static boolean isGroup(String kind, String name) {
        return switch (name) {
            case "actions" -> true;
            case "success", "error" -> kind.equals("async");
            case "when" -> kind.equals("assert") || kind.equals("catch");
            case "action" -> kind.equals("wait-for");
            default -> false;
        };
    }

    private static ValueNode value(MarkedNode node, boolean opaque) {
        String name = opaque ? node.name() : key(node);
        boolean payload = opaque || name.equals("payload") || name.equals("data");
        List<ValueNode> fields;
        if (!opaque && MAPS.contains(name) && node.kind() == MarkedNode.Kind.MAPPING) {
            fields = node.fields().stream().map(Lowering::shorthand).toList();
        } else {
            fields = children(node).map(child -> value(child, payload)).toList();
        }
        return new ValueNode(name, node.text(), node.keySpan(), node.span(), fields, node.offsetMap());
    }

    private static ValueNode shorthand(MarkedNode field) {
        var name = new ValueNode("name", field.name(), field.keySpan(), field.keySpan(), List.of(),
                ignored -> field.keySpan().start());
        var value = new ValueNode("value", field.text(), field.keySpan(), field.span(),
                children(field).map(child -> value(child, true)).toList(), field.offsetMap());
        return new ValueNode(field.name(), "", field.keySpan(), field.span(), List.of(name, value), field.offsetMap());
    }

    private static String key(MarkedNode node) {
        if (node.kind() == MarkedNode.Kind.ELEMENT || node.kind() == MarkedNode.Kind.ATTRIBUTE) {
            return node.name();
        }
        return YamlSpelling.modelKey(node.name());
    }
}
