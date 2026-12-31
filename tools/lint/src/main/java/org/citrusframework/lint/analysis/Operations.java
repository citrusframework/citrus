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

package org.citrusframework.lint.analysis;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

import org.citrusframework.lint.analysis.Operation.Branch;
import org.citrusframework.lint.analysis.Operation.Finding;
import org.citrusframework.lint.analysis.Operation.Read;
import org.citrusframework.lint.analysis.Operation.Write;
import org.citrusframework.lint.catalog.CatalogBundle;
import org.citrusframework.lint.model.ActionNode;
import org.citrusframework.lint.model.Source;
import org.citrusframework.lint.model.Span;
import org.citrusframework.lint.model.ValueNode;
import org.citrusframework.lint.rules.ComponentRules;
import org.citrusframework.lint.rules.FunctionRules;
import org.citrusframework.lint.rules.Rule;

import static org.citrusframework.lint.rules.ComponentRules.literal;

/** Extract ordered operations without executing actions, resolving beans or opening resources. */
public final class Operations {
    private static final Pattern CAPTURE = Pattern.compile("@variable\\(('?)([a-zA-Z_0-9.-]+)\\1\\)@");
    private static final Pattern TARGET = Pattern.compile("\\$\\{([^{}]+)}");
    private static final Set<String> SOAP_OPERATIONS = Set.of("send-request", "receive-request", "send-response", "receive-response");
    // YAML declares the message fields directly on the send operation, XML nests them in a message element.
    private static final Set<String> KAFKA_SEND_INPUTS = Set.of("key", "message", "headers", "body");
    private static final Pattern URI = Pattern.compile("^[A-Za-z][A-Za-z0-9+.-]*:");
    private static final Set<String> LOOPS = Set.of("iterate", "repeat", "repeat-on-error");
    private static final Set<String> INPUTS = Set.of("message", "condition", "until", "times", "seconds",
            "milliseconds", "timeout", "wait", "interval", "file", "path", "selector", "select", "validate",
            "properties", "uri", "statements", "source", "value", "args", "command", "url", "data");
    private final ComponentRules components;
    private final FunctionRules functions;
    private final FileScan scanData = new FileScan();
    private boolean scanFailed;

    private final Map<Span, List<String>> propertyNames;

    public Operations(Source source) {
        this(source, Map.of());
    }

    public Operations(Source source, Map<Span, List<String>> propertyNames) {
        this.propertyNames = propertyNames;
        components = new ComponentRules(source);
        functions = new FunctionRules(source);
    }

    /** The actions, values and expressions this instance visited while reading the file. */
    public FileScan scanData() {
        return scanData;
    }

    public List<Operation> read(ActionNode node, CatalogBundle assets) {
        scanFailed = false;
        scanData.action(node);
        var result = new ArrayList<Operation>();
        if (!components.known(node, assets, false)) {
            var error = components.catalogError(assets);
            if (error != null) {
                return List.of(new Finding(error));
            }
            return List.of();
        }
        boolean failed = false;
        if (node.kind().equals("create-endpoint")) {
            failed |= !components.endpointTypes(node, assets).isEmpty();
            components.endpointProperties(node, assets).forEach(issue -> result.add(new Finding(issue)));
        } else if (node.kind().equals("receive")) {
            var fields = components.matcherFields(node);
            fields.forEach(scanData::matcher);
            failed |= !components.matchers(fields, assets).isEmpty();
        }
        boolean loop = LOOPS.contains(node.kind());
        var condition = new ArrayList<Operation>();
        var extracts = new ArrayList<ValueNode>();
        for (var field : node.values()) {
            if (field.key().equals("endpoint") && Set.of("send", "receive", "expect-timeout").contains(node.kind())) {
                endpointReference(field, assets, result);
            } else if (field.key().equals("extract") && (node.kind().equals("send") || node.kind().equals("receive"))) {
                for (var part : field.children()) {
                    collectExtracts(part, assets, result, extracts);
                }
            } else if (node.kind().equals("soap") && SOAP_OPERATIONS.contains(field.key())) {
                for (var part : field.entries("extract")) {
                    collectExtracts(part, assets, result, extracts);
                }
            } else if (node.kind().equals("kafka") && field.key().equals("send")) {
                for (var part : field.children()) {
                    if (part.key().equals("endpoint")) {
                        endpointReference(part, assets, result);
                    } else if (part.key().equals("extract")) {
                        for (var extract : part.children()) {
                            collectExtracts(extract, assets, result, extracts);
                        }
                    } else if (KAFKA_SEND_INPUTS.contains(part.key())) {
                        result.addAll(inputs(part, assets));
                    }
                }
            } else if (loop && (field.key().equals("until") || field.key().equals("condition"))) {
                condition.addAll(inputs(field, assets));
            } else if (INPUTS.contains(field.key())) {
                result.addAll(inputs(field, assets));
            }
        }

        boolean invalid = node.invalid() || failed || scanFailed || failed(result);
        for (var target : extracts) {
            var wrapped = TARGET.matcher(target.text());
            String name = wrapped.matches() ? wrapped.group(1) : target.text();
            if (literal(name)) {
                result.add(new Write(name, target.span(), false, invalid));
            }
        }
        switch (node.kind()) {
            case "create-variables" -> node.entries("variables").forEach(entry ->
                    result.addAll(assignment(entry, assets, node.invalid())));
            case "create-endpoint" -> endpointName(node.values(), 0).filter(name -> literal(name.text()))
                    .ifPresent(name -> {
                        result.add(new Write(name.text(), name.span(), true, invalid));
                        if (node.field("http").flatMap(http -> http.field("server")).isPresent()) {
                            result.add(new Write(name.text() + ".port", name.span(), false, invalid));
                            result.add(new Write(name.text() + ".url", name.span(), false, invalid));
                        }
                    });
            case "load" -> propertyNames.getOrDefault(node.span(), List.of()).forEach(name ->
                    result.add(new Write(name, node.span(), false, invalid)));
            case "input" -> {
                if (node.text("variable").isBlank()) {
                    result.add(new Write("userinput", node.span(), false, invalid));
                } else {
                    target(node.field("variable"), result, invalid);
                }
            }
            case "transform" -> target(node.field("variable"), result, invalid);
            case "selenium" -> {
                for (var action : node.values()) {
                    if (action.key().equals("javascript") || action.key().equals("extract")
                            || action.key().equals("cookies") && action.text("command").equals("read")) {
                        target(action.field("variable"), result, invalid);
                    }
                }
            }
            case "receive" -> captures(node.values(), result, invalid);
            case "kubernetes" -> node.entries("execute").forEach(command -> captures(command.children(), result, invalid));
            case "apply-template" -> {
                var bindings = new LinkedHashMap<String, List<Operation>>();
                for (var entry : node.entries("parameters")) {
                    if (entry.field("value").isEmpty()) {
                        continue;
                    }
                    var assignment = variable(entry, assets);
                    if (literal(entry.text("name"))) {
                        assignment.stream().filter(Finding.class::isInstance).forEach(result::add);
                        bindings.put(entry.text("name"), assignment.stream().filter(op -> !(op instanceof Finding)).toList());
                    } else {
                        result.addAll(assignment);
                    }
                }
                result.add(new Operation.Call(node, bindings));
            }
            case "camel" -> node.values().stream()
                    .flatMap(cli -> cli.field("cmd").stream())
                    .flatMap(cmd -> cmd.field("send").stream())
                    .forEach(send -> target(send.field("save-reply"), result, invalid));
            case "testcontainers" -> node.entries("start").forEach(start -> components.startVariables(start.key())
                    .forEach(name -> result.add(new Write(name, start.keySpan(), false, invalid))));
            default -> { }
        }
        if (!node.groups().isEmpty() || loop) {
            var groups = new ArrayList<Branch>();
            for (var group : node.groups()) {
                if (node.kind().equals("parallel")) {
                    group.actions().forEach(action -> groups.add(new Branch(group.name(), read(action, assets))));
                } else {
                    groups.add(new Branch(group.name(), group.actions().stream()
                            .flatMap(action -> read(action, assets).stream()).toList()));
                }
            }
            String index = loop && node.text("index").isBlank() ? "i" : node.text("index");
            result.add(new Operation.Group(node, groups, index, condition));
        }
        return List.copyOf(result);
    }

    private void endpointReference(ValueNode field, CatalogBundle assets, List<Operation> result) {
        result.addAll(inputs(field, assets));
        if (literal(field.text()) && !URI.matcher(field.text()).find()) {
            result.add(new Read(field.text(), field.span(), true));
        }
    }

    private static void target(Optional<ValueNode> variable, List<Operation> result, boolean invalid) {
        variable.filter(name -> literal(name.text())).ifPresent(name ->
                result.add(new Write(name.text(), name.span(), false, invalid)));
    }

    private static void captures(List<ValueNode> fields, List<Operation> result, boolean invalid) {
        for (var field : fields) {
            if (field.key().equals("validate")) {
                var entries = field.field("value").isPresent() ? List.of(field) : field.children();
                for (var entry : entries) {
                    var capture = CAPTURE.matcher(entry.text("value"));
                    if (capture.matches()) {
                        result.add(new Write(capture.group(2), entry.span(), false, invalid));
                    }
                }
            }
        }
    }

    private void collectExtracts(ValueNode part, CatalogBundle assets, List<Operation> inputs, List<ValueNode> outputs) {
        String input = switch (part.key()) {
            case "header" -> "name";
            case "body" -> "path";
            default -> null;
        };
        if (input == null) {
            return;
        }
        // XML has one entry per element, YAML groups entries by extraction kind.
        var entries = part.field("variable").isPresent() ? List.of(part) : part.children();
        for (var entry : entries) {
            entry.field(input).ifPresent(value -> scanScalar(value, assets, inputs));
            entry.field("variable").ifPresent(outputs::add);
        }
    }

    public List<Operation> endpoint(ValueNode entry, CatalogBundle assets) {
        // XML group elements occupy the declaration slot directly. YAML uses an anonymous list item.
        var fields = entry.key().isEmpty() || entry.key().equals("endpoint") ? entry.children() : List.of(entry);
        return read(new ActionNode("create-endpoint", fields, List.of(), entry.keySpan(), false), assets);
    }

    private static Optional<ValueNode> endpointName(List<ValueNode> fields, int depth) {
        var name = fields.stream().filter(field -> field.key().equals("name")).findFirst();
        if (name.isPresent() || depth == 2) {
            return name;
        }
        return fields.stream().filter(field -> !field.key().equals("properties"))
                .flatMap(field -> endpointName(field.children(), depth + 1).stream()).findFirst();
    }

    public List<Operation> variable(ValueNode entry, CatalogBundle assets) {
        return assignment(entry, assets, false);
    }

    private List<Operation> assignment(ValueNode entry, CatalogBundle assets, boolean invalid) {
        scanFailed = false;
        var result = new ArrayList<Operation>();
        entry.field("value").ifPresent(value -> result.addAll(inputs(value, assets)));
        entry.field("name").filter(name -> literal(name.text())).ifPresent(name ->
                result.add(new Write(name.text(), name.span(), false, invalid || failed(result) || scanFailed)));
        return List.copyOf(result);
    }

    private static boolean failed(List<Operation> items) {
        return items.stream().anyMatch(Finding.class::isInstance);
    }

    public List<Operation> inputs(ValueNode value, CatalogBundle assets) {
        var result = new ArrayList<Operation>();
        scan(value, assets, result);
        return List.copyOf(result);
    }

    private void scan(ValueNode value, CatalogBundle assets, List<Operation> result) {
        switch (value.key()) {
            case "script", "description", "actor", "validator", "type", "schema", "name", "ref" -> { return; }
            default -> { }
        }
        scanScalar(value, assets, result);
        value.children().forEach(child -> scan(child, assets, result));
    }

    private void scanScalar(ValueNode value, CatalogBundle assets, List<Operation> result) {
        if (!value.text().isEmpty()) {
            Expressions.variables(value).forEach(variable -> result.add(new Read(variable.name(), variable.span(), false)));
            var expressions = Expressions.scan(value);
            scanData.expressions(expressions);
            for (var expression : expressions) {
                if (!functions.check(expression, assets).isEmpty()) {
                    scanFailed = true;
                }
            }
        }
    }
}
