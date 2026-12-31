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

package org.citrusframework.lint.rules;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import org.citrusframework.lint.catalog.CatalogBundle;
import org.citrusframework.lint.model.ActionNode;
import org.citrusframework.lint.model.Diagnostic;
import org.citrusframework.lint.model.Source;
import org.citrusframework.lint.model.ValueNode;
import org.citrusframework.lint.parser.YamlSpelling;
import tools.jackson.databind.JsonNode;

/** Catalog lookups for one source. Ordinary action slots also accept containers. */
public final class ComponentRules {
    private static final Pattern MATCHER = Pattern.compile("@([A-Za-z_][A-Za-z0-9_.-]*)\\(");
    private static final Set<String> ENDPOINT_FIELDS = Set.of("name", "type", "uri", "properties", "auto-close",
            "auto-remove", "description", "actor");
    private final Source source;
    private CatalogBundle loaded;
    private JsonNode actions;
    private JsonNode containers;
    private JsonNode endpoints;
    private JsonNode matchers;
    private Diagnostic catalogError;

    public ComponentRules(Source source) {
        this.source = source;
    }

    /** The finding that reports a catalog which cannot be loaded, or null when the catalog is available. */
    public Diagnostic catalogError(CatalogBundle assets) {
        ensureCatalog(assets);
        return catalogError;
    }

    private boolean ensureCatalog(CatalogBundle assets) {
        if (loaded == assets) {
            return true;
        }
        try {
            actions = assets.entries("actions");
            containers = assets.entries("containers");
            endpoints = assets.entries("endpoints");
            matchers = assets.entries("validationMatcher");
            loaded = assets;
            catalogError = null;
            return true;
        } catch (IOException e) {
            catalogError = Diagnostic.at(Rule.LINT_CATALOG, source.path(), e.getMessage());
            return false;
        }
    }

    /** True when the action or container name of the node is known in the catalog. */
    public boolean known(ActionNode node, CatalogBundle assets, boolean containerOnly) {
        if (!ensureCatalog(assets)) {
            return false;
        }
        String key = YamlSpelling.property(node.kind());
        return !containerOnly && source.format() == Source.Format.XML
                ? assets.isXmlAction(node.kind())
                : containers.has(key) || (!containerOnly && actions.has(key));
    }

    /** The finding for a node in a container slot whose name is not in the catalog. */
    public List<Diagnostic> checkContainer(ActionNode node, CatalogBundle assets) {
        if (known(node, assets, true)) {
            return List.of();
        }
        var error = catalogError(assets);
        if (error != null) {
            return List.of(error);
        }
        return List.of(Diagnostic.at(Rule.CONTAINER_UNKNOWN, source, node.span(),
                "Unknown container '" + node.kind() + "'"));
    }

    /** Findings for endpoint types of the create-endpoint node that are not in the catalog. */
    public List<Diagnostic> endpointTypes(ActionNode node, CatalogBundle assets) {
        if (!node.kind().equals("create-endpoint") || !ensureCatalog(assets)) {
            return List.of();
        }
        var findings = new ArrayList<Diagnostic>();
        var type = node.field("type");
        if (type.isPresent()) {
            var value = type.get();
            String raw = value.text();
            int separator = raw.indexOf(':');
            String name = separator > 0 && separator < raw.length() - 1 ? raw.substring(0, separator) : raw;
            if (literal(name) && !endpoints.has(name) && !source.hasEndpointBuilder(name)) {
                findings.add(Diagnostic.at(Rule.ENDPOINT_TYPE_UNKNOWN, source, value.span(),
                        "Unknown endpoint type '" + raw + "'"));
            }
            return List.copyOf(findings);
        }
        for (var group : node.values()) {
            if (ENDPOINT_FIELDS.contains(group.key())) {
                continue;
            }
            String name = group.key().equals("web-socket") ? "websocket" : group.key();
            if (!endpoints.has(name) && !source.hasEndpointBuilder(name)) {
                findings.add(Diagnostic.at(Rule.ENDPOINT_TYPE_UNKNOWN, source, group.keySpan(),
                        "Unknown endpoint type '" + name + "'"));
            }
        }
        return List.copyOf(findings);
    }

    /** Findings for endpoint properties of the create-endpoint node that conflict with the catalog schema. */
    public List<Diagnostic> endpointProperties(ActionNode node, CatalogBundle assets) {
        if (!node.kind().equals("create-endpoint") || !ensureCatalog(assets)) {
            return List.of();
        }
        var type = node.field("type");
        if (type.isEmpty()) {
            return List.of();
        }
        var value = type.get();
        String raw = value.text();
        int separator = raw.indexOf(':');
        String name = separator > 0 && separator < raw.length() - 1 ? raw.substring(0, separator) : raw;
        if (!endpoints.has(name)) {
            return List.of();
        }
        var findings = new ArrayList<Diagnostic>();
        var schema = endpoints.path(name).path("propertiesSchema").path("properties");
        node.entries("properties").forEach(entry -> entry.field("value").ifPresent(valueNode ->
                checkProperty(schema, entry.text("name"), valueNode, findings)));
        return List.copyOf(findings);
    }

    /** The message and validate values of the receive action whose validation matchers are checked. */
    public List<ValueNode> matcherFields(ActionNode node) {
        if (!node.kind().equals("receive")) {
            return List.of();
        }
        var fields = new ArrayList<ValueNode>();
        for (var field : node.values()) {
            if (field.key().equals("message") || field.key().equals("validate")) {
                fields.add(field);
            }
        }
        return List.copyOf(fields);
    }

    /** Findings for validation matchers in the given values that are not in the catalog. */
    public List<Diagnostic> matchers(List<ValueNode> fields, CatalogBundle assets) {
        if (!ensureCatalog(assets)) {
            return List.of();
        }
        var findings = new ArrayList<Diagnostic>();
        fields.forEach(field -> checkMatchers(field, findings));
        return List.copyOf(findings);
    }

    private void checkMatchers(ValueNode value, List<Diagnostic> findings) {
        switch (value.key()) {
            case "script", "resource" -> { return; }
            case "data", "payload", "value", "body" -> {
                var matcher = MATCHER.matcher(value.text());
                int end = 0;
                while (matcher.find(end)) {
                    end = matcherEnd(value.text(), matcher.end());
                    if (end < 0) {
                        break;
                    }
                    if (!matchers.has(matcher.group(1))) {
                        findings.add(Diagnostic.at(Rule.MATCHER_UNKNOWN, source, value.offset(matcher.start()),
                                value.offset(end), "Unknown validation matcher '" + matcher.group(1) + "'"));
                    }
                }
            }
            default -> { }
        }
        value.children().forEach(child -> checkMatchers(child, findings));
    }

    private static int matcherEnd(String text, int start) {
        char quote = 0;
        for (int i = start; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch == '\\') {
                i++;
            } else if (quote != 0) {
                if (ch == quote) {
                    quote = 0;
                }
            } else if (ch == '\'' || ch == '"') {
                quote = ch;
            } else if (text.startsWith(")@", i)) {
                return i + 2;
            }
        }
        return -1;
    }

    // Generic endpoint properties are strings. Only compare constraints with unambiguous scalar semantics.
    private void checkProperty(JsonNode schema, String name, ValueNode value, List<Diagnostic> findings) {
        var property = schema.path(YamlSpelling.property(name));
        String text = value.text();
        if (!literal(text) || !value.children().isEmpty()) {
            return;
        }
        boolean valid = switch (property.path("type").asString("")) {
            case "integer" -> text.matches("[+-]?[0-9]+");
            case "string" -> !property.has("enum") || property.path("enum").valueStream()
                    .anyMatch(option -> text.equals(option.asString()));
            default -> true;
        };
        if (!valid) {
            findings.add(Diagnostic.at(source.format() == Source.Format.XML ? Rule.XML_SCHEMA_ERROR : Rule.DSL_SCHEMA_ERROR,
                    source, value.span(), "Invalid value for endpoint property '" + name + "'"));
        }
    }

    public static boolean literal(String name) {
        return !name.isBlank() && !name.contains("${") && !name.contains("citrus:");
    }

    /** Only static outputs of the selected start action are guaranteed, never service-specific variants. */
    public List<String> startVariables(String kind) {
        var variables = actions.path("testcontainers:start:" + kind).path("testVariables");
        return variables.valueStream().map(item -> item.path("name").asString())
                .filter(name -> !name.contains("{") && !name.contains("_SERVICE_") && !name.contains("_KUBE_DOCK_"))
                .toList();
    }
}
