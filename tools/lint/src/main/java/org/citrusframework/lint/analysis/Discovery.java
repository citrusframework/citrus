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

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.NotDirectoryException;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.citrusframework.lint.LintRequest;
import org.citrusframework.lint.catalog.CatalogBundle;
import org.citrusframework.lint.model.ActionNode;
import org.citrusframework.lint.model.Diagnostic;
import org.citrusframework.lint.model.DslFile;
import org.citrusframework.lint.model.DslFile.Kind;
import org.citrusframework.lint.model.Source;
import org.citrusframework.lint.model.Source.Format;
import org.citrusframework.lint.model.Span;
import org.citrusframework.lint.model.Suite;
import org.citrusframework.lint.model.Template;
import org.citrusframework.lint.model.TestCase;
import org.citrusframework.lint.parser.Limits;
import org.citrusframework.lint.parser.Lowering;
import org.citrusframework.lint.parser.MarkedNode;
import org.citrusframework.lint.parser.Parsed;
import org.citrusframework.lint.parser.XmlParser;
import org.citrusframework.lint.parser.YamlParser;
import org.citrusframework.lint.parser.YamlSpelling;
import org.citrusframework.lint.rules.Rule;
import org.citrusframework.lint.schema.SchemaChecks;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.error.YAMLException;
import org.yaml.snakeyaml.events.CollectionEndEvent;
import org.yaml.snakeyaml.events.CollectionStartEvent;
import org.yaml.snakeyaml.events.MappingStartEvent;
import org.yaml.snakeyaml.events.NodeEvent;
import org.yaml.snakeyaml.events.ScalarEvent;

public final class Discovery {
    // CitrusSettings defaults, plus the short YAML extension and reserved template suffix.
    private static final Pattern SUFFIX = Pattern.compile(
            "(?:Test|IT)\\.xml$|\\.citrus(?:[.-](?:test|it)|\\.template)?\\.(?:ya?ml|xml)$");
    private static final Pattern XML_ROOT = Pattern.compile(
            "(?s)^\\uFEFF?\\s*+(?:(?:<\\?.*?\\?>|<!--.*?-->)\\s*+)*+<(?:[\\w.-]+:)?(?:test-suite|test|template)(?=[\\s/>])");
    private static final Pattern FUNCTION = Pattern.compile("\\b[a-zA-Z][\\w.-]*+:\\w++\\(");
    private static final Set<String> GROUPS = Set.of("actions", "finally", "beforeAll", "beforeEach", "afterAll",
            "afterEach", "success", "error", "action", "when");
    private static final Limits LIMITS = Limits.defaults();
    private static final int PROBE_BYTES = 65536;

    /** Unsaved content with the logical file it belongs to. */
    public record Inline(Path file, String content) { }

    private record Call(Span span, MarkedNode reference, List<Path> targets) { }

    private final LintRequest request;
    private final Path base;
    private final Map<Span, List<String>> propertyNames = new HashMap<>();
    private final Map<Path, Set<String>> builders = new HashMap<>();
    private final Set<Path> roots = new TreeSet<>();
    private final Map<Path, Format> formats = new TreeMap<>();
    private final Map<Path, Parsed> parsed = new TreeMap<>();
    private final Set<Path> required = new HashSet<>();
    private final Set<Path> referenced = new HashSet<>();
    private final ArrayDeque<Path> pending = new ArrayDeque<>();
    private final List<Call> calls = new ArrayList<>();
    private final List<Diagnostic> issues = new ArrayList<>();

    private final Set<Path> excluded;
    private final Inline inline;
    private Path inlinePath;
    private Map<String, List<Path>> namedTemplates;

    private Discovery(LintRequest request, Set<Path> excluded, Inline inline) {
        this.inline = inline;
        this.excluded = Set.copyOf(excluded);
        this.request = request;
        base = request.base().toAbsolutePath();
    }

    public static Inventory scan(LintRequest request, CatalogBundle assets) {
        return scan(request, assets, Set.of());
    }

    public static Inventory scan(LintRequest request, CatalogBundle assets, Set<Path> excluded) {
        return scan(request, assets, excluded, null);
    }

    public static Inventory scan(LintRequest request, CatalogBundle assets, Set<Path> excluded, Inline inline) {
        return new Discovery(request, excluded, inline).scan(assets);
    }

    private Inventory scan(CatalogBundle assets) {
        Path resources = base.resolve("src/test/resources");
        if (inline != null) {
            root(resources);
            inline(base.resolve(inline.file()).normalize());
        } else if (request.sources().isEmpty()) {
            input(resources, false);
        } else {
            root(resources);
            request.sources().forEach(path -> input(base.resolve(path), true));
        }
        request.resourceRoots().forEach(path -> root(base.resolve(path)));
        while (!pending.isEmpty()) {
            Path path = pending.remove();
            parse(path, formats.get(path));
        }

        // Only now do we know which otherwise flat YAML documents are templates.
        var files = new TreeMap<Path, DslFile>();
        parsed.forEach((path, document) -> {
            if (document.root().isEmpty()) {
                if (!required.contains(path) && document.diagnostics().getFirst().rule() == Rule.DSL_ROOT_ERROR) {
                    // A directory probe recognized the local name, but the namespace is foreign.
                    formats.remove(path);
                } else {
                    issues.addAll(document.diagnostics());
                }
                return;
            }
            Kind kind = kind(path, document.root().orElseThrow());
            var findings = SchemaChecks.validate(document, kind, assets);
            issues.addAll(findings);
            if (findings.stream().noneMatch(d -> d.rule() == Rule.DSL_ROOT_ERROR)) {
                files.put(path, Lowering.lower(document.source(), document, kind, findings));
            }
        });
        var graph = TemplateGraph.build(base, files, resolve(files), issues);
        return new Inventory(formats, files, issues, graph, propertyNames);
    }

    private void root(Path path) {
        try {
            var real = path.toRealPath();
            if (Files.isDirectory(real)) {
                roots.add(real);
            }
        } catch (NoSuchFileException ignored) {
            // Lookup roots aren't selected sources.
        } catch (IOException e) {
            io(path);
        }
    }

    private void inline(Path path) {
        if (format(path) == null) {
            issues.add(Diagnostic.at(Rule.LINT_INPUT, path, "Expected a directory or YAML or XML file"));
            return;
        }
        Path parent = path.getParent();
        root(parent);
        try {
            parent = parent.toRealPath();
        } catch (IOException ignored) {
            // The logical directory does not have to exist.
        }
        inlinePath = parent.resolve(path.getFileName());
        select(inlinePath, true);
    }

    private void input(Path path, boolean explicit) {
        try {
            var real = path.toRealPath();
            var attributes = Files.readAttributes(real, BasicFileAttributes.class);
            if (attributes.isDirectory()) {
                roots.add(real);
                walk(real);
            } else if (explicit && attributes.isRegularFile() && format(real) != null) {
                roots.add(real.getParent());
                select(real, true);
            } else if (explicit) {
                issues.add(Diagnostic.at(Rule.LINT_INPUT, path, "Expected a directory or YAML or XML file"));
            }
        } catch (NoSuchFileException e) {
            if (explicit) {
                issues.add(Diagnostic.at(Rule.LINT_INPUT, path, "Source does not exist"));
            }
        } catch (IOException e) {
            failed(path);
        }
    }

    private void walk(Path directory) throws IOException {
        Files.walkFileTree(directory, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attributes) {
                if (!dir.equals(directory) && dir.getFileName().toString().startsWith(".")) {
                    return FileVisitResult.SKIP_SUBTREE;
                }
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path path, BasicFileAttributes attributes) {
                if (format(path) != null && (attributes.isRegularFile() || attributes.isSymbolicLink())) {
                    try {
                        Path real = path.toRealPath();
                        if (!excluded.contains(real) && real.startsWith(directory) && Files.isRegularFile(real) && format(real) != null
                                && (matches(path) || !formats.containsKey(real) && probe(real))) {
                            select(real, matches(path));
                        }
                    } catch (NoSuchFileException ignored) {
                        // A dangling link is not a candidate.
                    } catch (IOException e) {
                        failed(path);
                    }
                }
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFileFailed(Path file, IOException failure) {
                failed(file);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path dir, IOException failure) {
                if (failure != null) {
                    io(dir);
                }
                return FileVisitResult.CONTINUE;
            }
        });
    }

    private static boolean matches(Path path) {
        return SUFFIX.matcher(path.getFileName().toString()).find();
    }

    private static Format format(Path path) {
        String name = path.getFileName().toString();
        if (name.endsWith(".xml")) {
            return Format.XML;
        }
        return name.endsWith(".yaml") || name.endsWith(".yml") ? Format.YAML : null;
    }

    private static boolean probe(Path path) throws IOException {
        String prefix;
        try (var input = Files.newInputStream(path)) {
            prefix = new String(input.readNBytes(PROBE_BYTES), StandardCharsets.UTF_8);
        }
        if (format(path) == Format.XML) {
            return XML_ROOT.matcher(prefix).find();
        }
        // Inspect mapping keys only. Stop at the signature even if the following value is malformed.
        boolean key = true;
        int depth = 0;
        Set<String> keys = new HashSet<>();
        try {
            for (var event : new Yaml().parse(new StringReader(prefix))) {
                if (event instanceof CollectionEndEvent) {
                    if (--depth == 0) {
                        break;
                    }
                } else if (event instanceof NodeEvent) {
                    if (depth == 0 && !(event instanceof MappingStartEvent)) {
                        return false;
                    }
                    if (depth == 1) {
                        if (key && event instanceof ScalarEvent scalar) {
                            keys.add(scalar.getValue());
                            if (keys.contains("test-suite") || keys.contains("global-context") || keys.contains("globalContext")
                                    || keys.contains("name") && (keys.contains("actions") || keys.contains("parameters"))) {
                                return true;
                            }
                        }
                        key = !key;
                    }
                    if (event instanceof CollectionStartEvent && ++depth > LIMITS.depth()) {
                        break;
                    }
                }
            }
        } catch (YAMLException | IllegalArgumentException ignored) {
            // Malformed before any recognized signature.
        }
        return false;
    }

    private void select(Path path, boolean mandatory) {
        if (mandatory) {
            required.add(path);
        }
        if (formats.putIfAbsent(path, format(path)) == null) {
            pending.add(path);
        }
    }

    private void failed(Path path) {
        if (format(path) != null) {
            formats.putIfAbsent(path.toAbsolutePath().normalize(), format(path));
        }
        io(path);
    }

    private void io(Path path) {
        issues.add(Diagnostic.at(Rule.LINT_IO, path, "Cannot read lint input"));
    }

    private Path resourceRoot(Path path) {
        Path nearest = null;
        for (Path root = path.getParent(); root != null; root = root.getParent()) {
            if (roots.contains(root)) {
                if (root.endsWith("src/test/resources")) {
                    return root;
                }
                if (nearest == null) {
                    nearest = root;
                }
            }
        }
        return nearest;
    }

    // Read only registration metadata in the owning classpath root. Never instantiate project code.
    private Set<String> endpointBuilders(Path path) throws IOException {
        Path root = resourceRoot(path);
        if (root == null) {
            return Set.of();
        }
        if (builders.containsKey(root)) {
            return builders.get(root);
        }
        Path directory = root.resolve("META-INF/citrus/endpoint/builder");
        var names = new HashSet<String>();
        if (Files.isDirectory(directory) && directory.toRealPath().startsWith(root)) {
            try (var entries = Files.newDirectoryStream(directory)) {
                for (Path entry : entries) {
                    if (Files.isRegularFile(entry, LinkOption.NOFOLLOW_LINKS)
                            && !readProperties(entry).getProperty("type", "").isBlank()) {
                        names.add(entry.getFileName().toString());
                    }
                }
            }
        }
        builders.put(root, Set.copyOf(names));
        return builders.get(root);
    }

    private static Properties readProperties(Path path) throws IOException {
        try (var input = Files.newInputStream(path)) {
            byte[] bytes = input.readNBytes(LIMITS.bytes());
            if (input.read() != -1) {
                throw new IOException("Property resource exceeds lint size limit");
            }
            var properties = new Properties();
            properties.load(new ByteArrayInputStream(bytes));
            return properties;
        } catch (IllegalArgumentException e) {
            throw new IOException("Invalid property resource", e);
        }
    }

    private void loadProperties(Span action, String file) {
        Path root = resourceRoot(action.path());
        if (root == null || !file.startsWith("classpath:") || !file.endsWith(".properties")
                || file.contains("${") || FUNCTION.matcher(file).find()) {
            return;
        }
        try {
            Path candidate = root.resolve(file.substring("classpath:".length()).replaceFirst("^/+", "")).normalize();
            if (!candidate.startsWith(root) || !Files.isRegularFile(candidate)) {
                return;
            }
            Path real = candidate.toRealPath();
            if (real.startsWith(root)) {
                propertyNames.put(action, readProperties(real).stringPropertyNames().stream().sorted().toList());
            }
        } catch (IOException | InvalidPathException e) {
            issues.add(Diagnostic.at(Rule.LINT_IO, parsed.get(action.path()).source(),
                    action, "Cannot inspect property resource"));
        }
    }

    private void parse(Path path, Format format) {
        try {
            Source source = path.equals(inlinePath)
                    ? new Source(path, format, inline.content(), endpointBuilders(path))
                    : LIMITS.read(path, format, endpointBuilders(path));
            Parsed document = parse(source);
            parsed.put(path, document);
            document.root().ifPresent(this::discover);
        } catch (Limits.SizeLimitException e) {
            issues.add(Diagnostic.at(Rule.DSL_PARSE_ERROR, path, e.getMessage()));
        } catch (IOException e) {
            io(path);
        }
    }

    private static Parsed parse(Source source) {
        return source.format() == Format.XML ? XmlParser.parse(source, LIMITS) : YamlParser.parse(source, LIMITS);
    }

    /** Inline content does not select the project files, so find named templates in the lookup roots on demand. */
    private List<Path> namedTemplates(String name) {
        if (namedTemplates == null) {
            namedTemplates = new HashMap<>();
            var candidates = new TreeSet<Path>();
            for (Path root : roots) {
                try (var files = Files.walk(root)) {
                    for (Path path : (Iterable<Path>) files.filter(file -> format(file) != null && Files.isRegularFile(file))::iterator) {
                        candidates.add(path.toRealPath());
                    }
                } catch (IOException | UncheckedIOException e) {
                    io(root);
                }
            }
            candidates.remove(inlinePath);
            for (Path path : candidates) {
                try {
                    if (matches(path) || probe(path)) {
                        parse(LIMITS.read(path, format(path))).root()
                                .filter(root -> kind(path, root) == Kind.TEMPLATE)
                                .flatMap(root -> root.field("name"))
                                .ifPresent(field -> namedTemplates.computeIfAbsent(field.text(), ignored -> new ArrayList<>()).add(path));
                    }
                } catch (IOException ignored) {
                    // An unreadable candidate cannot provide the template.
                }
            }
        }
        return namedTemplates.getOrDefault(name, List.of());
    }

    private Kind kind(Path path, MarkedNode root) {
        if (format(path) == Format.XML) {
            return switch (root.name()) {
                case "test-suite" -> Kind.SUITE;
                case "template" -> Kind.TEMPLATE;
                default -> Kind.TEST;
            };
        }
        if (root.field("test-suite").isPresent()) {
            return Kind.SUITE;
        }
        if (referenced.contains(path) || path.getFileName().toString().matches(".*[.]citrus[.]template[.]ya?ml")
                || root.field("parameters").isPresent() || root.field("global-context").isPresent()
                || root.field("globalContext").isPresent()) {
            return Kind.TEMPLATE;
        }
        return Kind.TEST;
    }

    private void discover(MarkedNode node) {
        for (var child : Stream.concat(node.fields().stream(), node.items().stream()).toList()) {
            String key = YamlSpelling.property(child.name());
            if (GROUPS.contains(key)) {
                child.fields().forEach(this::action);
                for (var item : child.items()) {
                    if (item.kind() == MarkedNode.Kind.ELEMENT) {
                        action(item);
                    } else {
                        item.fields().forEach(this::action);
                    }
                }
            } else if (key.equals("testSuite") || key.equals("tests") || key.equals("test") || key.isEmpty()) {
                discover(child);
            }
        }
    }

    private void action(MarkedNode node) {
        if (node.name().equals("load")) {
            Stream.concat(node.fields().stream(), node.items().stream())
                    .filter(child -> child.name().equals("properties")).findFirst()
                    .flatMap(properties -> properties.field("file"))
                    .ifPresent(file -> loadProperties(node.keySpan(), file.text()));
        }
        if (!YamlSpelling.property(node.name()).equals("applyTemplate")) {
            discover(node);
            return;
        }
        var file = node.field("file");
        var reference = file.or(() -> node.field("name"));
        if (reference.isEmpty()) {
            return;
        }
        String literal = reference.get().text();
        if (literal.isBlank() || literal.contains("${") || FUNCTION.matcher(literal).find()) {
            return;
        }
        List<Path> matches = List.of();
        if (file.isPresent()) {
            try {
                matches = lookup(node.keySpan().path().getParent(), literal);
            } catch (IOException e) {
                issues.add(Diagnostic.at(Rule.LINT_IO, parsed.get(node.keySpan().path()).source(),
                        reference.get().span(), "Cannot inspect template target"));
                return;
            }
            if (matches.size() == 1) {
                Path target = matches.getFirst();
                referenced.add(target);
                select(target, true);
            }
        } else if (inline != null) {
            namedTemplates(literal).forEach(target -> select(target, true));
        }
        calls.add(new Call(node.keySpan(), reference.get(), matches));
    }

    private List<Path> lookup(Path directory, String literal) throws IOException {
        try {
            if (literal.startsWith("classpath:")) {
                return matches(roots, Path.of(literal.substring("classpath:".length()).replaceFirst("^/+", "")));
            }
            if (literal.startsWith("file:")) {
                var uri = URI.create(literal);
                if (uri.getAuthority() != null || uri.getQuery() != null || uri.getFragment() != null) {
                    return List.of();
                }
                return matches(Set.of(base), uri.isOpaque() ? Path.of(uri.getSchemeSpecificPart()) : Path.of(uri));
            }
            if (literal.contains(":") || literal.startsWith("//") || literal.startsWith("\\\\")) {
                return List.of();
            }
            Path relative = Path.of(literal);
            var local = matches(Set.of(directory), relative);
            return local.isEmpty() ? matches(roots, relative) : local;
        } catch (IllegalArgumentException e) {
            return List.of();
        }
    }

    private List<Path> matches(Set<Path> directories, Path target) throws IOException {
        Set<Path> matches = new TreeSet<>();
        for (Path directory : directories) {
            Path candidate = directory.resolve(target);
            if (candidate.normalize().equals(inlinePath)) {
                // Inline content might not exist on disk.
                matches.add(inlinePath);
                continue;
            }
            try {
                Path real = candidate.toRealPath();
                if (roots.stream().anyMatch(real::startsWith) && format(real) != null
                        && Files.readAttributes(real, BasicFileAttributes.class).isRegularFile()) {
                    matches.add(real);
                }
            } catch (NoSuchFileException | NotDirectoryException ignored) {
                // Keep trying other roots at this precedence.
            } catch (IOException e) {
                // Some providers report ENOTDIR as a generic FileSystemException.
                if (!hasNonDirectoryParent(candidate)) {
                    throw e;
                }
            }
        }
        return List.copyOf(matches);
    }

    private static boolean hasNonDirectoryParent(Path candidate) {
        for (Path parent = candidate.getParent(); parent != null; parent = parent.getParent()) {
            if (Files.exists(parent)) {
                return !Files.isDirectory(parent);
            }
        }
        return false;
    }

    private static void collectCalls(DslFile.Root root, Set<Span> valid) {
        switch (root) {
            case TestCase test -> {
                collectCalls(test.actions(), valid);
                collectCalls(test.cleanup(), valid);
            }
            case Suite suite -> {
                collectCalls(suite.beforeAll(), valid);
                collectCalls(suite.beforeEach(), valid);
                collectCalls(suite.afterEach(), valid);
                collectCalls(suite.afterAll(), valid);
                suite.tests().forEach(test -> collectCalls(test, valid));
            }
            case Template template -> collectCalls(template.actions(), valid);
        }
    }

    private static void collectCalls(List<ActionNode> actions, Set<Span> valid) {
        for (var action : actions) {
            if (action.kind().equals("apply-template") && !action.invalid()) {
                valid.add(action.span());
            }
            action.groups().forEach(group -> collectCalls(group.actions(), valid));
        }
    }

    private Map<Span, Path> resolve(Map<Path, DslFile> files) {
        var valid = new HashSet<Span>();
        var names = new HashMap<String, List<Path>>();
        for (var file : files.values()) {
            collectCalls(file.root(), valid);
            if (file.kind() == Kind.TEMPLATE) {
                names.computeIfAbsent(file.root().name(), ignored -> new ArrayList<>()).add(file.path());
            }
        }
        Map<Span, Path> edges = new LinkedHashMap<>();
        for (Call call : calls) {
            if (!valid.contains(call.span())) {
                continue;
            }
            var caller = files.get(call.span().path());
            boolean file = call.reference().name().equals("file");
            var bindings = request.bindings().get(caller.path());
            if (!file && bindings != null && bindings.templates().contains(call.reference().text())) {
                // The harness provides this named template. Its call arguments are still analyzed.
                continue;
            }
            var targets = file ? call.targets() : names.getOrDefault(call.reference().text(), List.of());
            if (targets.size() == 1) {
                var target = files.get(targets.getFirst());
                if (target == null) {
                    continue; // Failed target has its own primary diagnostic.
                }
                if (target.kind() == Kind.TEMPLATE && (!file || target.format() == caller.format())) {
                    edges.put(call.span(), target.path());
                    continue;
                }
            }
            boolean ambiguous = targets.size() > 1;
            issues.add(Diagnostic.at(ambiguous ? Rule.TEMPLATE_AMBIGUOUS : Rule.TEMPLATE_UNRESOLVED,
                    caller.source(), call.reference().span(),
                    ambiguous ? "Multiple templates match this reference" : "Cannot resolve template reference"));
        }
        return edges;
    }
}
