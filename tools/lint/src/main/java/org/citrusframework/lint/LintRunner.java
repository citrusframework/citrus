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

package org.citrusframework.lint;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.citrusframework.lint.analysis.Discovery;
import org.citrusframework.lint.analysis.Operations;
import org.citrusframework.lint.analysis.State;
import org.citrusframework.lint.analysis.SuiteAnalysis;
import org.citrusframework.lint.analysis.TemplateAnalysis;
import org.citrusframework.lint.catalog.CatalogBundle;
import org.citrusframework.lint.catalog.CatalogLoader;
import org.citrusframework.lint.model.Diagnostic;
import org.citrusframework.lint.model.Diagnostic.Location;
import org.citrusframework.lint.model.DslFile;
import org.citrusframework.lint.model.Source;
import org.citrusframework.lint.model.Span;
import org.citrusframework.lint.report.Results;
import org.citrusframework.lint.rules.Rule;
import org.citrusframework.lint.spi.CustomRules;
import org.citrusframework.util.ClassLoaderHelper;

/** The shared entry point for local, offline DSL analysis. */
public final class LintRunner {
    private final ClassLoader loader;
    private final CustomRules customRules;

    public LintRunner() {
        this(LintRunner.class.getClassLoader(), ClassLoaderHelper.getContextClassLoader());
    }

    LintRunner(ClassLoader loader) {
        this(loader, loader);
    }

    private LintRunner(ClassLoader loader, ClassLoader customRulesLoader) {
        this.loader = loader;
        this.customRules = CustomRules.discover(customRulesLoader);
    }

    public LintResult run(LintRequest request) {
        return run(request, Set.of());
    }

    /** Exclude canonical files from directory discovery. Explicit and referenced inputs remain mandatory. */
    public LintResult run(LintRequest request, Set<Path> excluded) {
        return run(request, excluded, null);
    }

    /**
     * Lint content that is not on disk as if it were stored in given file. The file resolves against the base and
     * takes precedence over an existing file. Files in the resource roots are only used as lookup targets.
     */
    public LintResult runInline(LintRequest request, Path file, String content) {
        return run(request, Set.of(), new Discovery.Inline(file, content));
    }

    private LintResult run(LintRequest request, Set<Path> excluded, Discovery.Inline inline) {
        var issues = new ArrayList<Diagnostic>();
        Map<Path, Source.Format> formats = Map.of();
        var base = canonicalBase(request.base());
        var inputs = new LintRequest(base, request.sources(), request.resourceRoots(), request.externalVariables(),
                request.externalEndpoints(), request.failOnError(), request.failOnWarning(), request.bindings());
        issues.addAll(customRules.failures(base));
        var config = LintConfig.none();
        try {
            config = LintConfig.read(base, knownRules());
            issues.addAll(config.errors());
            var seed = State.seed(inputs);
            var assets = loadCatalog();
            var inventory = Discovery.scan(inputs, assets, excluded, inline);
            formats = inventory.formats();
            issues.addAll(inventory.issues());
            var templates = TemplateAnalysis.build(inventory, assets);
            issues.addAll(templates.issues());
            for (var file : inventory.files().values()) {
                if (file.kind() != DslFile.Kind.TEMPLATE) {
                    try {
                        var initial = seed;
                        var bindings = inputs.bindings().get(file.path());
                        if (bindings != null) {
                            for (String variable : bindings.variables()) {
                                initial = initial.define(variable, false);
                            }
                        }
                        issues.addAll(SuiteAnalysis.check(file, initial, templates, assets,
                                new Operations(file.source(), inventory.propertyNames())));
                    } catch (RuntimeException e) {
                        issues.add(Diagnostic.at(Rule.LINT_INTERNAL, file.path(), "Cannot analyze test"));
                    }
                }
            }
            for (var file : inventory.files().values()) {
                issues.addAll(customRules.analyze(file, assets, inputs, config.disabledRules()));
            }
        } catch (IllegalArgumentException e) {
            issues.add(Diagnostic.at(Rule.LINT_INPUT, base, "Invalid lint input or blank external allowance"));
        } catch (IOException e) {
            issues.add(Diagnostic.at(Rule.LINT_CATALOG, base, "Cannot load bundled Citrus lint catalog"));
        } catch (UncheckedIOException | SecurityException e) {
            issues.add(Diagnostic.at(Rule.LINT_IO, base, "Cannot read lint input"));
        } catch (RuntimeException e) {
            issues.add(Diagnostic.at(Rule.LINT_INTERNAL, base, "Cannot complete lint analysis"));
        }

        var configured = config.apply(issues);
        preferSpecificRules(configured);
        return Results.finish(inputs, formats, configured.stream().map(issue -> relative(base, issue)).toList());
    }

    private Set<String> knownRules() {
        var ids = new HashSet<String>();
        for (var rule : Rule.values()) {
            ids.add(rule.id());
        }
        ids.addAll(customRules.ids());
        return ids;
    }

    private static Path canonicalBase(Path base) {
        try {
            return base.toRealPath();
        } catch (IOException | SecurityException e) {
            // Discovery handles missing implicit roots and reports failures for explicit inputs.
            return base.toAbsolutePath();
        }
    }

    private CatalogBundle loadCatalog() throws IOException {
        try (var stream = loader.getResourceAsStream("META-INF/citrus-lint/version.txt")) {
            if (stream == null) {
                throw new IOException("Missing lint catalog version");
            }
            return CatalogLoader.load(loader, new String(stream.readAllBytes(), StandardCharsets.UTF_8).strip());
        } catch (RuntimeException e) {
            throw new IOException("Cannot load lint catalog", e);
        }
    }

    private static void preferSpecificRules(List<Diagnostic> issues) {
        record Start(Path path, int offset) {
            Start(Diagnostic issue) {
                this(issue.path(), issue.span().start());
            }
        }
        var specific = new HashSet<Start>();
        for (var issue : issues) {
            switch (issue.rule().id()) {
                case "dsl-root-error", "action-unknown", "container-unknown", "endpoint-type-unknown",
                     "function-unknown", "matcher-unknown" -> specific.add(new Start(issue));
                default -> { }
            }
        }
        issues.removeIf(issue -> (issue.rule().id().equals("dsl-schema-error") || issue.rule().id().equals("xml-schema-error"))
                && specific.contains(new Start(issue)));
    }

    // Parser and schema validator exceptions can include input snippets and localized messages.
    private static String safeMessage(Diagnostic issue) {
        return switch (issue.rule().id()) {
            case "dsl-parse-error" -> issue.message().startsWith("Duplicate YAML key:")
                    ? "Duplicate YAML key" : "Cannot parse Citrus DSL document";
            case "dsl-schema-error", "xml-schema-error" -> {
                String message = issue.message();
                if (message.equals("Expected a template name or file")
                        || message.startsWith("Invalid value for endpoint property '")
                        || message.startsWith("Conflicting spellings for '")) {
                    yield message;
                }
                yield "Element or value does not conform to the Citrus schema";
            }
            case "lint-internal" -> "Cannot complete lint analysis";
            case "lint-catalog" -> "Cannot load bundled Citrus lint catalog";
            default -> issue.message();
        };
    }

    private static Diagnostic relative(Path base, Diagnostic issue) {
        return new Diagnostic(issue.rule(), relative(base, issue.location()), safeMessage(issue), issue.hint(),
                issue.related().stream().map(location -> relative(base, location)).toList());
    }

    private static Location relative(Path base, Location location) {
        var span = location.span();
        var path = base.getFileSystem().getPath(Results.displayPath(base, span.path()));
        return new Location(new Span(path, span.start(), span.end()), location.start(), location.end());
    }
}
