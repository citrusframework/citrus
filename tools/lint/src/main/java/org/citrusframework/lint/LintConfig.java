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
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.citrusframework.lint.model.Diagnostic;
import org.citrusframework.lint.rules.CustomRule;
import org.citrusframework.lint.rules.Rule;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.error.YAMLException;

/**
 * The optional rule configuration file <code>.citrus-lint.yaml</code> in the base directory. The key is the rule
 * identifier as shown in the report, the value is <code>off</code>, <code>warning</code> or <code>error</code>.
 * Invalid configuration is reported as <code>lint-input</code>, so the check is incomplete and fails.
 */
public final class LintConfig {
    private static final String FILE_NAME = ".citrus-lint.yaml";
    private static final Set<String> OPERATIONAL = Set.of("lint-input", "lint-io", "lint-catalog", "lint-internal",
            "lint-custom-rule", "dsl-parse-error");
    private static final Object OFF = new Object();

    private final Map<String, Rule.Severity> severities;
    private final Set<String> disabled;
    private final List<Diagnostic> errors;

    private LintConfig(Map<String, Rule.Severity> severities, Set<String> disabled, List<Diagnostic> errors) {
        this.severities = Map.copyOf(severities);
        this.disabled = Set.copyOf(disabled);
        this.errors = List.copyOf(errors);
    }

    /** A configuration that leaves every rule as it is. */
    public static LintConfig none() {
        return new LintConfig(Map.of(), Set.of(), List.of());
    }

    /** Read <code>.citrus-lint.yaml</code> from the base directory. Unknown identifiers are reported as errors. */
    public static LintConfig read(Path base, Set<String> knownRules) {
        var file = base.resolve(FILE_NAME);
        if (!Files.isRegularFile(file)) {
            return none();
        }
        String text;
        try {
            text = Files.readString(file);
        } catch (IOException | SecurityException e) {
            return new LintConfig(Map.of(), Set.of(), List.of(Diagnostic.at(Rule.LINT_IO, file,
                    "Cannot read the lint rule configuration")));
        }
        return parse(file, text, knownRules);
    }

    private static LintConfig parse(Path file, String text, Set<String> knownRules) {
        Object document;
        try {
            document = new Yaml(new LoaderOptions()).load(text);
        } catch (YAMLException e) {
            return error(file, "Cannot parse the lint rule configuration");
        }
        if (document == null) {
            return none();
        }
        if (!(document instanceof Map<?, ?> root)) {
            return error(file, "The lint rule configuration must be a mapping with a 'rules' key");
        }
        var unknownKey = root.keySet().stream().filter(key -> !"rules".equals(key)).findFirst();
        if (unknownKey.isPresent()) {
            return error(file, "Unknown key '" + unknownKey.get() + "' in the lint rule configuration");
        }
        if (!(root.get("rules") instanceof Map<?, ?> rules)) {
            return error(file, "The 'rules' key must be a mapping of rule identifiers to off, warning or error");
        }
        var errors = new ArrayList<Diagnostic>();
        var severities = new HashMap<String, Rule.Severity>();
        var disabled = new LinkedHashSet<String>();
        for (var entry : rules.entrySet()) {
            if (!(entry.getKey() instanceof String id)) {
                errors.add(Diagnostic.at(Rule.LINT_INPUT, file,
                        "Unknown rule identifier '" + entry.getKey() + "' in the lint rule configuration"));
                continue;
            }
            var severity = severity(entry.getValue());
            if (severity.isEmpty()) {
                errors.add(Diagnostic.at(Rule.LINT_INPUT, file, "Unknown severity '" + entry.getValue()
                        + "' for rule '" + id + "' in the lint rule configuration"));
                continue;
            }
            if (!knownRules.contains(id)) {
                errors.add(Diagnostic.at(Rule.LINT_INPUT, file,
                        "Unknown rule identifier '" + id + "' in the lint rule configuration"));
                continue;
            }
            if (OPERATIONAL.contains(id)) {
                errors.add(Diagnostic.at(Rule.LINT_INPUT, file,
                        "The operational rule '" + id + "' cannot be configured"));
                continue;
            }
            if (severity.get() == OFF) {
                disabled.add(id);
            } else {
                severities.put(id, (Rule.Severity) severity.get());
            }
        }
        if (!errors.isEmpty()) {
            return new LintConfig(Map.of(), Set.of(), errors);
        }
        return new LintConfig(severities, disabled, List.of());
    }

    private static LintConfig error(Path file, String message) {
        return new LintConfig(Map.of(), Set.of(), List.of(Diagnostic.at(Rule.LINT_INPUT, file, message)));
    }

    /** Empty stands for an unknown value, OFF stands for off, so that a plain YAML off loads as the boolean false. */
    private static Optional<Object> severity(Object value) {
        if (Boolean.FALSE.equals(value) || "off".equals(value)) {
            return Optional.of(OFF);
        }
        if ("warning".equals(value)) {
            return Optional.of(Rule.Severity.WARNING);
        }
        if ("error".equals(value)) {
            return Optional.of(Rule.Severity.ERROR);
        }
        return Optional.empty();
    }

    /** Rules that are turned off and do not run. */
    public Set<String> disabledRules() {
        return disabled;
    }

    /** The findings that report an invalid or unreadable configuration. */
    public List<Diagnostic> errors() {
        return errors;
    }

    /** Remove the findings of disabled rules and apply the configured severities to the remaining findings. */
    public List<Diagnostic> apply(List<Diagnostic> findings) {
        if (severities.isEmpty() && disabled.isEmpty()) {
            return findings;
        }
        var configured = new ArrayList<Diagnostic>();
        for (var finding : findings) {
            var id = finding.rule().id();
            if (disabled.contains(id)) {
                continue;
            }
            var severity = severities.get(id);
            if (severity != null && severity != finding.severity()) {
                finding = new Diagnostic(new CustomRule(id, severity), finding.location(), finding.message(),
                        finding.hint(), finding.related());
            }
            configured.add(finding);
        }
        return configured;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof LintConfig config && severities.equals(config.severities)
                && disabled.equals(config.disabled) && errors.equals(config.errors);
    }

    @Override
    public int hashCode() {
        return java.util.Objects.hash(severities, disabled, errors);
    }
}
