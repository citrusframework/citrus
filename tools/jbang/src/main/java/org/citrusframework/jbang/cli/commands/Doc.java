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

package org.citrusframework.jbang.cli.commands;

import java.awt.Desktop;
import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.github.freva.asciitable.AsciiTable;
import com.github.freva.asciitable.Column;
import com.github.freva.asciitable.HorizontalAlign;
import com.github.freva.asciitable.OverflowBehaviour;
import org.aesh.command.CommandDefinition;
import org.aesh.command.CommandResult;
import org.aesh.command.invocation.CommandInvocation;
import org.aesh.command.option.Argument;
import org.aesh.command.option.Option;
import org.aesh.command.option.ParentCommand;
import org.citrusframework.catalog.CatalogSamples;
import org.citrusframework.catalog.CitrusCatalogDocs;
import org.citrusframework.catalog.DocInfo;
import org.citrusframework.catalog.Sample;
import org.citrusframework.jbang.cli.CitrusJBangMain;
import org.citrusframework.jbang.cli.JsonSupport;
import org.citrusframework.jbang.cli.util.CodeAnalyzer;
import org.citrusframework.jbang.cli.util.DelegatingCodeAnalyzer;
import tools.jackson.databind.JsonNode;

@CommandDefinition(name = "doc", description = "Shows documentation for Citrus test actions, endpoints, " +
        "containers, functions, and other resources", generateHelp = true)
public class Doc extends CitrusCommand {

    private static final String DOCS_BASE_URL = "https://citrusframework.org/citrus/reference/html/";

    private static final KindSpec[] KINDS = {
            new KindSpec("action", "Test Action", "actions"),
            new KindSpec("endpoint", "Endpoint", "endpoints"),
            new KindSpec("container", "Container", "containers"),
            new KindSpec("function", "Function", "functions"),
            new KindSpec("validationMatcher", "Validation Matcher", "validationMatchers")
    };

    private static final int WRAP_WIDTH = 80;

    @Argument(description = "Component name. Supports kind prefix: action:, endpoint:, container:, function:, validationMatcher:",
            paramLabel = "<name>", required = false)
    String name;

    @Option(name = "list", hasValue = false,
            description = "List available catalog entries")
    boolean list;

    @Option(name = "url", hasValue = false,
            description = "Print the link to the online documentation")
    boolean url;

    @Option(name = "open-url", hasValue = false,
            description = "Open the online documentation in the web browser")
    boolean openUrl;

    @Option(name = "filter",
            description = "Filter properties by name or description, or kind when used with --list")
    String filter;

    @Option(name = "example", hasValue = false,
            description = "Print YAML DSL examples from the documentation")
    boolean example;

    @Option(name = "limit", defaultValue = "3",
            description = "Maximum number of examples to show (default 3, max 10)")
    int limit;

    @Option(name = "json", hasValue = false,
            description = "Output in JSON format")
    boolean json;

    @ParentCommand
    CitrusJBangMain parent;

    public Doc() {
        super(null);
    }

    public Doc(CitrusJBangMain main) {
        super(main);
    }

    @Override
    public CitrusJBangMain getMain() {
        if (super.getMain() == null) {
            setMain(parent);
        }
        return super.getMain();
    }

    @Override
    public CommandResult execute(CommandInvocation invocation) throws org.aesh.command.CommandException, InterruptedException {
        try {
            return result(call());
        } catch (Exception e) {
            printer().printErr("Failed to show documentation: %s".formatted(e.getMessage()));
            return CommandResult.FAILURE;
        }
    }

    int call() throws Exception {
        if (list) {
            if (example || url || openUrl) {
                printer().printErr("--list cannot be combined with --example, --url, or --open-url");
                return 1;
            }
            if (name != null && !name.isBlank()) {
                printer().printErr("--list does not accept a component name: %s".formatted(name));
                return 1;
            }
            return listEntries();
        }

        if (name == null || name.isBlank()) {
            printer().printErr("Component name is required unless --list is used");
            return 1;
        }

        String kind = null;
        String searchName = name;
        int colonIdx = name.indexOf(':');
        if (colonIdx > 0) {
            KindSpec prefixKind = resolveKind(name.substring(0, colonIdx));
            if (prefixKind != null) {
                kind = prefixKind.key();
                searchName = name.substring(colonIdx + 1);
            }
        }

        CodeAnalyzer analyzer = new DelegatingCodeAnalyzer();
        ComponentMatch match = findComponent(analyzer, kind, searchName);

        if (match == null) {
            printer().printErr("Component not found: " + name);
            suggestAlternatives(analyzer, searchName);
            return 1;
        }

        if (example) {
            return renderExamples(match);
        } else if (json) {
            renderJson(match);
        } else if (url || openUrl) {
            handleUrl(match);
        } else {
            renderTerminal(match);
        }

        return 0;
    }

    private int listEntries() throws Exception {
        KindSpec filterKind = null;
        if (filter != null && !filter.isBlank()) {
            filterKind = resolveKind(filter);
            if (filterKind == null) {
                printer().printErr("Unknown kind: %s. Valid kinds: action, endpoint, container, function, validationMatcher"
                        .formatted(filter));
                return 1;
            }
        }

        CodeAnalyzer analyzer = new DelegatingCodeAnalyzer();
        Map<String, List<String>> entries = new LinkedHashMap<>();
        for (KindSpec spec : KINDS) {
            if (filterKind != null && !filterKind.key().equals(spec.key())) {
                continue;
            }
            Map<String, CodeAnalyzer.ComponentDefinition> components = getComponentsForKind(analyzer, spec.key());
            List<String> names = new ArrayList<>();
            if (components != null) {
                names.addAll(components.keySet());
                Collections.sort(names);
            }
            entries.put(spec.jsonKey(), names);
        }

        if (json) {
            printer().println(JsonSupport.json().writerWithDefaultPrettyPrinter().writeValueAsString(entries));
        } else {
            renderListTerminal(entries);
        }

        return 0;
    }

    private void renderListTerminal(Map<String, List<String>> entries) {
        boolean firstKind = true;
        for (KindSpec spec : KINDS) {
            List<String> names = entries.get(spec.jsonKey());
            if (names == null) {
                continue;
            }
            if (!firstKind) {
                printer().println();
            }
            firstKind = false;
            printer().printf("%s (%d):%n", spec.label(), names.size());
            printWrappedNames(names);
        }
    }

    private void printWrappedNames(List<String> names) {
        if (names.isEmpty()) {
            return;
        }
        StringBuilder line = new StringBuilder("  ");
        for (int i = 0; i < names.size(); i++) {
            String token = names.get(i) + (i < names.size() - 1 ? "," : "");
            if (line.length() > 2 && line.length() + 1 + token.length() > WRAP_WIDTH) {
                printer().println(line.toString());
                line = new StringBuilder("  ");
            } else if (line.length() > 2) {
                line.append(' ');
            }
            line.append(token);
        }
        printer().println(line.toString());
    }

    private KindSpec resolveKind(String filterValue) {
        String normalized = filterValue.trim();
        for (KindSpec spec : KINDS) {
            if (spec.key().equalsIgnoreCase(normalized)
                    || spec.jsonKey().equalsIgnoreCase(normalized)
                    || spec.label().equalsIgnoreCase(normalized)) {
                return spec;
            }
        }
        return null;
    }

    private ComponentMatch findComponent(CodeAnalyzer analyzer, String kind, String searchName) {
        if (kind != null) {
            Map<String, CodeAnalyzer.ComponentDefinition> components = getComponentsForKind(analyzer, kind);
            if (components != null) {
                CodeAnalyzer.ComponentDefinition def = components.get(searchName);
                if (def != null) {
                    return new ComponentMatch(kind, displayKindLabel(kind), searchName, def);
                }
            }
            return null;
        }

        for (KindSpec entry : KINDS) {
            Map<String, CodeAnalyzer.ComponentDefinition> components = getComponentsForKind(analyzer, entry.key());
            if (components != null) {
                CodeAnalyzer.ComponentDefinition def = components.get(searchName);
                if (def != null) {
                    return new ComponentMatch(entry.key(), entry.label(), searchName, def);
                }
            }
        }
        return null;
    }

    private Map<String, CodeAnalyzer.ComponentDefinition> getComponentsForKind(CodeAnalyzer analyzer, String kind) {
        return switch (kind) {
            case "action" -> analyzer.getKnownTestActions();
            case "endpoint" -> analyzer.getKnownEndpoints();
            case "container" -> analyzer.getKnownTestContainers();
            case "function" -> analyzer.getKnownFunctions();
            case "validationMatcher" -> analyzer.getKnownValidationMatcher();
            default -> null;
        };
    }

    private String displayKindLabel(String kind) {
        for (KindSpec entry : KINDS) {
            if (entry.key().equals(kind)) {
                return entry.label();
            }
        }
        return kind;
    }

    private void renderTerminal(ComponentMatch match) {
        CodeAnalyzer.ComponentDefinition def = match.definition();
        String displayName = resolveName(def.name(), def.group());

        printer().printf("Citrus %s: %s (%s)%n",
                match.displayKind(),
                def.title() != null ? def.title() : displayName,
                match.key());

        if (def.version() != null) {
            printer().printf("Since: %s%n", def.version());
        }
        if (def.module() != null) {
            printer().printf("Module: %s%n", def.module());
        }
        if (def.group() != null) {
            printer().printf("Group: %s%n", def.group());
        }

        printer().println();

        if (def.description() != null) {
            printer().println(def.description());
            printer().println();
        }

        if (def.syntax() != null) {
            printer().println("Syntax: " + def.syntax());
        }
        if (def.example() != null) {
            printer().println("Example: " + def.example());
        }
        if (def.syntax() != null || def.example() != null) {
            printer().println();
        }

        if (def.module() != null) {
            printer().println("Maven dependency:");
            printer().printf("  <dependency>%n");
            printer().printf("    <groupId>org.citrusframework</groupId>%n");
            printer().printf("    <artifactId>%s</artifactId>%n", def.module());
            printer().printf("    <version>${citrus.version}</version>%n");
            printer().printf("  </dependency>%n");
            printer().println();
        }

        List<PropertyInfo> properties = extractProperties(def);
        if (filter != null && !filter.isBlank()) {
            String lowerFilter = filter.toLowerCase();
            properties = properties.stream()
                    .filter(p -> (p.name() != null && p.name().toLowerCase().contains(lowerFilter)) ||
                            (p.description() != null && p.description().toLowerCase().contains(lowerFilter)))
                    .toList();
        }

        if (!properties.isEmpty()) {
            printer().printf("Properties (%d):%n", properties.size());
            printer().println(AsciiTable.getTable(AsciiTable.FANCY_ASCII, properties, Arrays.asList(
                    new Column().header("NAME").dataAlign(HorizontalAlign.LEFT).with(PropertyInfo::name),
                    new Column().header("TYPE").dataAlign(HorizontalAlign.LEFT).with(p -> p.type() != null ? p.type() : ""),
                    new Column().header("REQ").dataAlign(HorizontalAlign.CENTER).with(p -> p.required() ? "x" : ""),
                    new Column().header("DEFAULT").dataAlign(HorizontalAlign.LEFT)
                            .maxWidth(20, OverflowBehaviour.ELLIPSIS_RIGHT)
                            .with(p -> p.defaultValue() != null ? p.defaultValue() : ""),
                    new Column().header("DESCRIPTION").dataAlign(HorizontalAlign.LEFT)
                            .maxWidth(50, OverflowBehaviour.NEWLINE)
                            .with(p -> p.description() != null ? p.description() : ""))));
        }

        renderSamples(match);
    }

    private void renderSamples(ComponentMatch match) {
        try {
            CitrusCatalogDocs docs = new CitrusCatalogDocs();
            CatalogSamples catalogSamples = new CatalogSamples(docs);
            List<Sample> samples = catalogSamples.samples(match.kind(), match.key(), CatalogSamples.DEFAULT_MAX_SAMPLES);

            if (!samples.isEmpty()) {
                printer().println();
                printer().printf("YAML Examples (%d):%n", samples.size());
                for (Sample sample : samples) {
                    printer().println();
                    if (sample.context() != null) {
                        printer().printf("  # %s%n", sample.context());
                    }
                    for (String line : sample.yaml().split("\n")) {
                        printer().printf("  %s%n", line);
                    }
                }
            }
        } catch (Exception e) {
            // Docs may not be available on the classpath
        }
    }

    private int renderExamples(ComponentMatch match) throws Exception {
        int effectiveLimit = Math.max(1, Math.min(limit, 10));

        List<Sample> samples;
        try {
            CitrusCatalogDocs docs = new CitrusCatalogDocs();
            CatalogSamples catalogSamples = new CatalogSamples(docs);
            samples = catalogSamples.samples(match.kind(), match.key(), effectiveLimit);
        } catch (Exception e) {
            samples = List.of();
        }

        if (samples.isEmpty()) {
            printer().printErr("No YAML examples found for: " + match.key());
            return 1;
        }

        if (json) {
            renderExamplesJson(match, samples);
        } else {
            renderExamplesTerminal(match, samples);
        }

        return 0;
    }

    private void renderExamplesTerminal(ComponentMatch match, List<Sample> samples) {
        printer().printf("# Examples of the %s %s%n", match.key(), match.displayKind().toLowerCase());
        for (int i = 0; i < samples.size(); i++) {
            Sample sample = samples.get(i);
            if (i > 0) {
                printer().println();
                printer().println("---");
            }
            printer().println();
            if (sample.source() != null) {
                String sourceInfo = "# Source: " + sample.source();
                if (sample.context() != null) {
                    sourceInfo += ", section \"%s\"".formatted(sample.context());
                }
                printer().println(sourceInfo);
            }
            if (sample.generated()) {
                printer().println("# (auto-generated from schema)");
            }
            printer().println();
            printer().println(sample.yaml());
        }
    }

    private void renderExamplesJson(ComponentMatch match, List<Sample> samples) throws Exception {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("name", match.key());
        result.put("kind", match.kind());
        result.put("count", samples.size());
        result.put("samples", samples);

        printer().println(JsonSupport.json().writerWithDefaultPrettyPrinter().writeValueAsString(result));
    }

    private void renderJson(ComponentMatch match) throws Exception {
        CodeAnalyzer.ComponentDefinition def = match.definition();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("kind", match.kind());
        result.put("name", resolveName(def.name(), def.group()));
        result.put("fullName", match.key());
        result.put("version", def.version());
        result.put("group", def.group());
        result.put("module", def.module());
        result.put("title", def.title());
        result.put("description", def.description());
        if (def.syntax() != null) {
            result.put("syntax", def.syntax());
        }
        if (def.example() != null) {
            result.put("example", def.example());
        }
        result.put("properties", extractProperties(def));

        printer().println(JsonSupport.json().writerWithDefaultPrettyPrinter().writeValueAsString(result));
    }

    private void handleUrl(ComponentMatch match) {
        String docUrl = resolveDocUrl(match);

        if (docUrl == null) {
            printer().printErr("No documentation URL found for: " + match.key());
            return;
        }

        if (openUrl) {
            try {
                Desktop.getDesktop().browse(URI.create(docUrl));
                printer().println("Opening: " + docUrl);
            } catch (Exception e) {
                printer().println(docUrl);
            }
        } else {
            printer().println(docUrl);
        }
    }

    private String resolveDocUrl(ComponentMatch match) {
        try {
            CitrusCatalogDocs docs = new CitrusCatalogDocs();
            DocInfo page = docs.getDocsPage(match.kind(), match.key(), null);
            if (page != null) {
                String pageName = page.fileName().replace(".adoc", "");
                return DOCS_BASE_URL + pageName + ".html";
            }
        } catch (IOException e) {
            // fall through
        }
        return null;
    }

    private void suggestAlternatives(CodeAnalyzer analyzer, String searchName) {
        String lowerSearch = searchName.toLowerCase();
        List<String> suggestions = new ArrayList<>();

        for (KindSpec entry : KINDS) {
            Map<String, CodeAnalyzer.ComponentDefinition> components = getComponentsForKind(analyzer, entry.key());
            if (components != null) {
                for (Map.Entry<String, CodeAnalyzer.ComponentDefinition> comp : components.entrySet()) {
                    if (comp.getKey().toLowerCase().contains(lowerSearch) ||
                            (comp.getValue().title() != null && comp.getValue().title().toLowerCase().contains(lowerSearch))) {
                        suggestions.add("%s:%s".formatted(entry.key(), comp.getKey()));
                    }
                }
            }
        }

        if (!suggestions.isEmpty()) {
            printer().println("Did you mean one of:");
            suggestions.stream().limit(10).forEach(s -> printer().printf("  %s%n", s));
        }
    }

    private List<PropertyInfo> extractProperties(CodeAnalyzer.ComponentDefinition definition) {
        List<PropertyInfo> properties = new ArrayList<>();
        JsonNode schema = definition.propertiesSchema();
        if (schema == null) {
            return properties;
        }

        JsonNode propsNode = schema.get("properties");
        if (propsNode == null || !propsNode.isObject()) {
            return properties;
        }

        JsonNode requiredArray = schema.get("required");

        propsNode.properties().forEach(property -> {
            String propName = property.getKey();
            JsonNode propDef = property.getValue();

            boolean required = requiredArray != null &&
                    requiredArray.isArray() &&
                    requiredArray.asArray().valueStream()
                            .anyMatch(node -> propName.equals(node.stringValue()));

            properties.add(new PropertyInfo(
                    propName,
                    Optional.ofNullable(propDef.get("type")).map(JsonNode::stringValue).orElse(null),
                    required,
                    Optional.ofNullable(propDef.get("defaultValue")).map(JsonNode::stringValue).orElse(null),
                    Optional.ofNullable(propDef.get("description")).map(JsonNode::stringValue).orElse(null)));
        });

        return properties;
    }

    private String resolveName(String name, String group) {
        if (group == null) {
            return name;
        }
        if (name.startsWith(group + ":") || name.startsWith(group + "-")) {
            return name.substring(group.length() + 1);
        }
        return name;
    }

    private record KindSpec(String key, String label, String jsonKey) {
    }

    private record ComponentMatch(String kind, String displayKind, String key,
                                  CodeAnalyzer.ComponentDefinition definition) {
    }

    record PropertyInfo(String name, String type, boolean required, String defaultValue, String description) {
    }
}
