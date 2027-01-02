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

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.citrusframework.lint.LintRequest;
import org.citrusframework.lint.model.ActionNode;
import org.citrusframework.lint.model.Template;
import org.citrusframework.lint.model.TestCase;
import org.citrusframework.lint.rules.BuiltInRules;
import org.citrusframework.lint.spi.DefaultLintRuleContext;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.citrusframework.lint.analysis.DiscoveryTest.assets;
import static org.citrusframework.lint.analysis.DiscoveryTest.caller;
import static org.citrusframework.lint.analysis.DiscoveryTest.scan;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TemplateAnalysisTest {
    @TempDir
    Path base;

    @BeforeAll
    static void load() throws IOException {
        DiscoveryTest.load();
    }

    @Test
    void evaluatesOverridesAndExtraArgumentsInEffectiveOrder() throws IOException {
        Files.writeString(base.resolve("t.yaml"), """
                name: t
                parameters:
                  - name: first
                    value: ok
                  - name: second
                    value: "${replaced}"
                actions:
                  - echo: {message: "${second}"}
                """);
        var path = caller(base.resolve("test.yaml"), """
                file: t.yaml, parameters: [{name: extra, value: "${second}"}, {name: second, value: "${first}"}, {name: last, value: "${missing}"}]""");
        var inventory = scan(base, List.of(path));
        var result = run(inventory, TemplateAnalysis.build(inventory, assets), path, State.seed(LintRequest.defaults(base)));
        assertEquals(List.of("variable-undefined"), ids(result));
        assertTrue(result.issues().getFirst().message().contains("missing"));
        assertEquals(path, result.issues().getFirst().path());
    }

    @Test
    void preservesConditionalDependencyAcrossNestedCalls() throws IOException {
        Files.writeString(base.resolve("inner.yaml"), """
                name: inner
                actions:
                  - echo: {message: "${id}"}
                """);
        Files.writeString(base.resolve("middle.yaml"), """
                name: middle
                actions:
                  - conditional:
                      when: "true"
                      actions:
                        - apply-template: {file: inner.yaml}
                """);
        Files.writeString(base.resolve("outer.yaml"), """
                name: outer
                parameters: [{name: id}]
                actions:
                  - apply-template: {file: middle.yaml}
                """);
        var path = caller(base.resolve("test.yaml"), "file: outer.yaml");
        var inventory = scan(base, List.of(path));
        var result = run(inventory, TemplateAnalysis.build(inventory, assets), path, State.seed(LintRequest.defaults(base)));
        assertEquals(List.of("variable-undefined"), ids(result));
    }

    @Test
    void requiresInputReadBeforeAssignmentInEveryAlternative() throws IOException {
        var target = Files.writeString(base.resolve("t.yaml"), """
                name: t
                parameters: [{name: id}]
                actions:
                  - echo: {message: "${id}"}
                  - echo: {message: "${id}"}
                """).toRealPath();
        var path = caller(base.resolve("test.yaml"), "file: t.yaml");
        var inventory = scan(base, List.of(path));
        var file = inventory.files().get(target);
        var template = (Template) file.root();
        var reader = new Operations(file.source());
        var first = template.actions().getFirst();
        var choice = new Operation.Group(new ActionNode("choice", List.of(), List.of(), first.span(), false),
                List.of(new Operation.Branch("when", reader.read(first, assets)),
                        new Operation.Branch("otherwise", reader.read(template.actions().getLast(), assets))), "", List.of());
        var calls = TemplateAnalysis.build(inventory, assets);
        var summary = calls.summarize(file.source(), template, Map.of(), List.of(choice));
        var caller = inventory.files().get(path);
        var call = new Operation.Call(((TestCase) caller.root()).actions().getFirst());
        var result = summary.apply(call, caller.source(), State.seed(LintRequest.defaults(base)), calls);
        assertEquals(List.of("template-parameter-missing"), ids(result));
    }

    @Test
    void doesNotCacheCallerBindings() throws IOException {
        var bound = caller(base.resolve("bound.yaml"), "file: t.yaml, parameters: [{name: message, value: hi}, {name: extra, value: ok}, {name: first, value: ok}]");
        var unbound = caller(base.resolve("unbound.yaml"), "file: t.yaml, parameters: [{name: first, value: ok}]");
        for (boolean shared : List.of(true, false)) {
            Files.writeString(base.resolve("t.yaml"), """
                    name: t
                    global-context: %s
                    parameters:
                      - name: message
                      - name: first
                        value: "${overridden}"
                      - name: second
                        value: "${first}"
                    actions:
                      - echo: {message: "${message} ${second}"}
                      - create-variables: {variables: {output: ok}}
                    """.formatted(shared));
            var inventory = scan(base, List.of(bound, unbound));
            assertTrue(inventory.issues().isEmpty(), inventory.issues()::toString);
            var calls = TemplateAnalysis.build(inventory, assets);
            assertTrue(calls.issues().isEmpty());
            var seed = State.seed(LintRequest.defaults(base));
            for (var path : List.of(bound, unbound, unbound, bound)) {
                var result = run(inventory, calls, path, seed);
                if (path.equals(bound)) {
                    assertTrue(result.issues().isEmpty(), result.issues()::toString);
                    for (var name : List.of("output", "message", "extra", "second")) {
                        assertEquals(shared ? State.Status.DEFINITE : State.Status.ABSENT, result.exit().status(name, false));
                    }
                } else {
                    assertEquals(List.of("template-parameter-missing"), ids(result));
                    var issue = result.issues().getFirst();
                    assertEquals(path, issue.path());
                    assertEquals(1, issue.related().size());
                    assertTrue(run(inventory, calls, path, seed.define("message", false)).issues().isEmpty());
                }
            }
        }
    }

    @Test
    void evaluatesUnreplacedDefaultsInOrder() throws IOException {
        var path = caller(base.resolve("test.yaml"), "file: t.yaml");
        Files.writeString(base.resolve("t.yaml"), """
                name: t
                parameters:
                  - name: first
                    value: "${external}"
                  - name: second
                    value: "${first}"
                actions:
                  - echo: {message: "${second}"}
                """);
        var inventory = scan(base, List.of(path));
        var calls = TemplateAnalysis.build(inventory, assets);
        var seed = State.seed(LintRequest.defaults(base));
        var result = run(inventory, calls, path, seed);
        assertEquals(List.of("variable-undefined"), ids(result));
        assertEquals(4, result.issues().getFirst().related().getFirst().start().line());
        assertTrue(run(inventory, calls, path, seed.define("external", false)).issues().isEmpty());
    }

    @Test
    void keepsNestedConditionalEffectsAndParallelDependencies() throws IOException {
        Files.writeString(base.resolve("inner.yaml"), """
                name: inner
                parameters: [{name: id}]
                actions:
                  - conditional:
                      when: "true"
                      actions:
                        - echo: {message: "${id}"}
                        - create-variables: {variables: {out: value}}
                """);
        caller(base.resolve("outer.yaml"), "file: inner.yaml");
        var direct = caller(base.resolve("test.yaml"), "file: outer.yaml");
        var parallel = Files.writeString(base.resolve("parallel.yaml"), """
                name: p
                actions:
                  - parallel:
                      actions:
                        - apply-template: {file: outer.yaml}
                        - create-variables: {variables: {id: value}}
                """).toRealPath();
        var inventory = scan(base, List.of(direct, parallel));
        assertTrue(inventory.issues().isEmpty(), inventory.issues()::toString);
        var calls = TemplateAnalysis.build(inventory, assets);
        var seed = State.seed(LintRequest.defaults(base));
        var result = run(inventory, calls, direct, seed);
        assertEquals(List.of("variable-undefined"), ids(result));
        assertEquals(State.Status.POSSIBLE, result.exit().status("out", false));
        assertEquals(List.of("variable-possibly-undefined"), ids(run(inventory, calls, parallel, seed)));
    }

    @Test
    void checksIndependentFindingsEvenInCyclesAndUnusedTemplates() throws IOException {
        for (var name : List.of("cycle", "unused")) {
            Files.writeString(base.resolve(name + ".citrus.template.yaml"), """
                    name: %s
                    actions:
                      - echo: {message: "citrus:typo(${caller})"}
                      - apply-template: {file: cycle.citrus.template.yaml}
                    """.formatted(name));
        }
        var inventory = scan(base, List.of(base));
        var calls = TemplateAnalysis.build(inventory, assets);
        var builtIn = new BuiltInRules();
        var findings = calls.scans().entrySet().stream().flatMap(entry -> {
            var file = inventory.files().get(entry.getKey());
            var context = new DefaultLintRuleContext(file, assets, List.of(), List.of(), entry.getValue());
            return builtIn.analyze(context).stream();
        }).toList();
        assertEquals(List.of("function-unknown", "function-unknown"),
                findings.stream().map(issue -> issue.rule().id()).toList());
    }

    private static List<String> ids(Flow.Result result) {
        return result.issues().stream().map(issue -> issue.rule().id()).toList();
    }

    private Flow.Result run(Inventory inventory, TemplateAnalysis calls, Path path, State state) {
        var file = inventory.files().get(path);
        var reader = new Operations(file.source());
        var ops = ((TestCase) file.root()).actions().stream().flatMap(action -> reader.read(action, assets).stream()).toList();
        return new Flow(file.source()).run(ops, state, calls);
    }
}
