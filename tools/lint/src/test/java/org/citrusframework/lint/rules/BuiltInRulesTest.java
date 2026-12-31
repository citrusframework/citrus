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
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;

import org.citrusframework.lint.analysis.Operations;
import org.citrusframework.lint.catalog.CatalogBundle;
import org.citrusframework.lint.catalog.CatalogLoader;
import org.citrusframework.lint.model.ActionNode;
import org.citrusframework.lint.model.Diagnostic;
import org.citrusframework.lint.model.DslFile;
import org.citrusframework.lint.model.Expression;
import org.citrusframework.lint.model.Source;
import org.citrusframework.lint.model.Span;
import org.citrusframework.lint.model.ValueNode;
import org.citrusframework.lint.parser.Limits;
import org.citrusframework.lint.parser.Lowering;
import org.citrusframework.lint.parser.YamlParser;
import org.citrusframework.lint.spi.BuiltInRuleContext;
import org.citrusframework.lint.spi.DefaultLintRuleContext;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BuiltInRulesTest {
    private static CatalogBundle assets;

    @BeforeAll
    static void load() throws IOException {
        var loader = BuiltInRulesTest.class.getClassLoader();
        try (var input = loader.getResourceAsStream("META-INF/citrus-lint/version.txt")) {
            assets = CatalogLoader.load(loader, new String(input.readAllBytes(), StandardCharsets.UTF_8).strip());
        }
    }

    @Test
    void reportsMovedFindingsFromOneWalk() {
        String text = """
                name: t
                actions:
                  - echho: {message: "${ignored}"}
                  - createEndpoint: {name: a, type: typoo}
                  - receive:
                      endpoint: direct:in
                      message: {body: {data: "@typo()@ citrus:missing(${n})"}}
                  - echo: {message: "citrus:concat(1, 2, 3)"}
                  - echo: {message: "citrus:randomString()"}
                """;
        var source = new Source(Path.of("test.yaml"), Source.Format.YAML, text);
        var file = (DslFile) Lowering.lower(source, YamlParser.parse(source, Limits.defaults()), DslFile.Kind.TEST, List.of());
        var operations = new Operations(source);
        file.actions().forEach(action -> operations.read(action, assets));

        var findings = new BuiltInRules().analyze(context(source, file, operations));

        assertEquals(List.of("action-unknown", "endpoint-type-unknown", "matcher-unknown", "function-unknown",
                "function-arity"), findings.stream().map(issue -> issue.rule().id()).toList(), findings::toString);
        assertEquals("Unknown action 'echho'", findings.getFirst().message());
        assertEquals("Unknown endpoint type 'typoo'", findings.get(1).message());
        assertEquals("Unknown validation matcher 'typo'", findings.get(2).message());
        assertEquals("Unknown function citrus:missing", findings.get(3).message());
        assertEquals("citrus:randomString expects 1 to 4 arguments, got 0", findings.get(4).message());
        assertTrue(findings.stream().allMatch(finding -> finding.path().equals(Path.of("test.yaml"))));
    }

    @Test
    void reportsFailingBuiltInRuleAsLintInternal() {
        var source = new Source(Path.of("test.yaml"), Source.Format.YAML, "name: t");
        var file = new DslFile(source, DslFile.Kind.TEST,
                new org.citrusframework.lint.model.TestCase("t", List.of(), List.of(), List.of(), List.of()));
        var foreign = new Source(Path.of("other.yaml"), Source.Format.YAML, "");
        Expression call = new Expression.Call("missing", List.of(), new Span(foreign.path(), 0, 10));

        var findings = new BuiltInRules().analyze(new BuiltInRuleContext() {
            @Override
            public List<ActionNode> visitedActions() {
                return List.of();
            }

            @Override
            public List<ActionNode> visitedContainers() {
                return List.of();
            }

            @Override
            public List<ValueNode> matcherFields() {
                return List.of();
            }

            @Override
            public Source source() {
                return source;
            }

            @Override
            public DslFile file() {
                return file;
            }

            @Override
            public CatalogBundle catalog() {
                return assets;
            }

            @Override
            public List<Expression> expressions() {
                return List.of(call);
            }

            @Override
            public List<String> externalVariables() {
                return List.of();
            }

            @Override
            public List<String> externalEndpoints() {
                return List.of();
            }

            @Override
            public Diagnostic diagnostic(Rule.Severity severity, String ruleId, Span span, String message) {
                return Diagnostic.at(new CustomRule(ruleId, severity), source(), span, message);
            }
        });

        var failures = findings.stream().filter(issue -> issue.rule() == Rule.LINT_INTERNAL).toList();
        assertEquals(3, failures.size(), findings::toString);
        assertEquals("Built-in lint rule 'function-unknown' failed: java.lang.IllegalArgumentException",
                failures.getFirst().message());
        assertEquals("Built-in lint rule 'function-arity' failed: java.lang.IllegalArgumentException",
                failures.get(1).message());
        assertEquals("Built-in lint rule 'function-argument' failed: java.lang.IllegalArgumentException",
                failures.get(2).message());
    }

    private BuiltInRuleContext context(Source source, DslFile file, Operations operations) {
        return new DefaultLintRuleContext(file, assets, List.of(), List.of(), operations.scanData());
    }
}
