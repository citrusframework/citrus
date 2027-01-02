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

package org.citrusframework.lint.spi;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.citrusframework.lint.LintRequest;
import org.citrusframework.lint.catalog.CatalogBundle;
import org.citrusframework.lint.model.Diagnostic;
import org.citrusframework.lint.model.DslFile;
import org.citrusframework.lint.rules.Rule;
import org.citrusframework.spi.ClasspathResourceResolver;
import org.citrusframework.spi.TypeResolver;
import org.citrusframework.util.ClassLoaderHelper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Loads custom rules from the classpath and runs them. A failing rule never affects other rules. */
public final class CustomRules {
    private static final Logger logger = LoggerFactory.getLogger(CustomRules.class);

    private static final String RESOURCE_PATH = "META-INF/citrus/lint/rule";
    private static final Pattern ID = Pattern.compile("[a-z][a-z0-9]*(?:-[a-z0-9]+)*");

    private final Map<String, LintRule> rules = new LinkedHashMap<>();
    private final List<String> failures = new ArrayList<>();

    private CustomRules() {
    }

    public static CustomRules discover() {
        return discover(null);
    }

    /**
     * Discovers custom rules with the given class loader. A null class loader uses the context class loader and
     * the resolver class loader.
     */
    public static CustomRules discover(ClassLoader loader) {
        var discovered = new CustomRules();
        ClassLoader classLoader = loader != null ? loader : ClassLoaderHelper.getContextClassLoader();
        if (classLoader == null) {
            classLoader = CustomRules.class.getClassLoader();
        }
        List<String> resources;
        try {
            resources = new ClasspathResourceResolver(loader).getResources(RESOURCE_PATH).stream()
                    .map(path -> path.toString().replace('\\', '/')).sorted().toList();
        } catch (IOException | RuntimeException e) {
            logger.debug("Failed to look up custom lint rules", e);
            discovered.failures.add("Cannot look up custom lint rules: " + e.getClass().getName());
            return discovered;
        }
        for (String resource : resources) {
            discovered.load(classLoader, resource);
        }
        return discovered;
    }

    private void load(ClassLoader loader, String resource) {
        String name = resource.substring(resource.lastIndexOf('/') + 1);
        try {
            String type = type(loader, resource);
            if (type == null || type.isBlank()) {
                throw new InvalidRuleException("Missing property '" + TypeResolver.DEFAULT_TYPE_PROPERTY + "'");
            }
            Object instance = ClassLoaderHelper.instantiateType(type.strip(), loader);
            if (!(instance instanceof LintRule rule)) {
                throw new InvalidRuleException("Type '" + type + "' does not implement " + LintRule.class.getName());
            }
            String id = rule.id();
            if (id == null || !ID.matcher(id).matches()) {
                throw new InvalidRuleException("Rule identifier '" + id + "' is not in kebab-case");
            }
            if (Arrays.stream(Rule.values()).anyMatch(builtIn -> builtIn.id().equals(id)) || rules.containsKey(id)) {
                throw new InvalidRuleException("Rule identifier '" + id + "' is already in use");
            }
            String description = rule.description();
            rules.put(id, rule);
            logger.debug("Loaded custom lint rule '{}': {}", id, description);
        } catch (InvalidRuleException e) {
            logger.debug("Failed to load custom lint rule '{}'", name, e);
            failures.add("Cannot load custom lint rule '" + name + "': " + e.getMessage());
        } catch (Throwable e) {
            logger.debug("Failed to load custom lint rule '{}'", name, e);
            // The exception message can include test content.
            failures.add("Cannot load custom lint rule '" + name + "': " + e.getClass().getName());
        }
    }

    private static String type(ClassLoader loader, String resource) throws IOException {
        try (var stream = loader.getResourceAsStream(resource)) {
            if (stream == null) {
                throw new IOException("Cannot find resource");
            }
            var properties = new Properties();
            properties.load(stream);
            return properties.getProperty(TypeResolver.DEFAULT_TYPE_PROPERTY);
        }
    }

    /** Rules that could not be loaded, reported once per run. */
    public List<Diagnostic> failures(Path base) {
        return failures.stream().map(message -> Diagnostic.at(Rule.LINT_CUSTOM_RULE, base, message)).toList();
    }

    /** Identifiers of the rules that loaded successfully. */
    public Set<String> ids() {
        return Set.copyOf(rules.keySet());
    }

    /** Run the rules that loaded and are not turned off for one parsed file. */
    public List<Diagnostic> analyze(DslFile file, CatalogBundle catalog, LintRequest request, Set<String> disabledRules) {
        if (rules.isEmpty()) {
            return List.of();
        }
        var bindings = request.bindings().get(file.path());
        var variables = bindings == null ? request.externalVariables()
                : Stream.concat(request.externalVariables().stream(), bindings.variables().stream()).distinct().toList();
        var context = new DefaultLintRuleContext(file, catalog, variables, request.externalEndpoints());
        var issues = new ArrayList<Diagnostic>();
        rules.forEach((id, rule) -> {
            if (disabledRules.contains(id)) {
                return;
            }
            try {
                List<Diagnostic> findings;
                synchronized (rule) {
                    findings = List.copyOf(rule.analyze(context));
                }
                findings.forEach(finding -> verify(id, finding));
                issues.addAll(findings);
            } catch (Throwable e) {
                logger.debug("Custom lint rule '{}' failed on {}", id, file.path(), e);
                // The exception message can include test content.
                issues.add(Diagnostic.at(Rule.LINT_CUSTOM_RULE, file.path(),
                        "Custom lint rule '" + id + "' failed: " + e.getClass().getName()));
            }
        });
        return issues;
    }

    private static void verify(String id, Diagnostic finding) {
        if (!id.equals(finding.rule().id())) {
            throw new IllegalArgumentException("Finding does not use the rule identifier '" + id + "'");
        }
        Objects.requireNonNull(finding.severity());
        Objects.requireNonNull(finding.message());
        Objects.requireNonNull(finding.path());
    }

    private static final class InvalidRuleException extends Exception {
        private InvalidRuleException(String message) {
            super(message);
        }
    }
}
