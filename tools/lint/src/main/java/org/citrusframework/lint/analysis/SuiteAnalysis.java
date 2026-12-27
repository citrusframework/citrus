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
import java.util.List;

import org.citrusframework.lint.catalog.CatalogBundle;
import org.citrusframework.lint.model.ActionNode;
import org.citrusframework.lint.model.Diagnostic;
import org.citrusframework.lint.model.DslFile;
import org.citrusframework.lint.model.Suite;
import org.citrusframework.lint.model.TestCase;

/** Analyze each test against a snapshot of file variables and a shared endpoint resolver. */
public final class SuiteAnalysis {
    private final Flow flow;
    private final Operations operations;
    private final Flow.Calls calls;
    private final CatalogBundle assets;
    private final List<Diagnostic> issues = new ArrayList<>();

    private SuiteAnalysis(DslFile file, Flow.Calls calls, CatalogBundle assets, Operations operations) {
        flow = new Flow(file.source());
        this.operations = operations;
        this.calls = calls;
        this.assets = assets;
    }

    public static List<Diagnostic> check(DslFile file, State seed, Flow.Calls calls, CatalogBundle assets) {
        return check(file, seed, calls, assets, new Operations(file.source()));
    }

    public static List<Diagnostic> check(DslFile file, State seed, Flow.Calls calls, CatalogBundle assets,
                                         Operations operations) {
        var analysis = new SuiteAnalysis(file, calls, assets, operations);
        var initial = seed.define("citrus.test.name", false).define("citrus.test.package", false);
        if (file.root() instanceof Suite suite) {
            var snapshot = analysis.run(suite.beforeAll(), initial).exit();
            for (var test : suite.tests()) {
                var exit = analysis.test(test, snapshot, suite.beforeEach(), suite.afterEach());
                // A sibling may be skipped or fail before registering its endpoints.
                snapshot = snapshot.withEndpointsFrom(State.merge(List.of(snapshot, exit)));
            }
            analysis.run(suite.afterAll(), snapshot);
        } else if (file.root() instanceof TestCase test) {
            analysis.test(test, initial, List.of(), List.of());
        }
        return List.copyOf(analysis.issues);
    }

    private State test(TestCase test, State snapshot, List<ActionNode> before, List<ActionNode> after) {
        var variables = test.variables().stream().flatMap(v -> operations.variable(v, assets).stream()).toList();
        var initialized = flow.declarations(variables, snapshot.define("citrus.test.id", false), calls);
        issues.addAll(initialized.issues());
        var endpoints = test.endpoints().stream().flatMap(e -> operations.endpoint(e, assets).stream()).toList();
        var ready = flow.run(endpoints, initialized.exit(), calls);
        issues.addAll(ready.issues());

        var setup = run(before, ready.exit());
        // A top-level finally container registers its actions for test cleanup.
        var actions = new ArrayList<ActionNode>();
        var deferred = new ArrayList<ActionNode>(test.cleanup());
        for (var action : test.actions()) {
            switch (action.kind()) {
                case "finally", "do-finally" -> deferred.add(action);
                default -> actions.add(action);
            }
        }
        var body = run(actions, setup.exit());
        var cleanup = run(deferred, joinExits(setup, body));
        return run(after, joinExits(cleanup)).exit();
    }

    private Flow.Result run(List<ActionNode> actions, State input) {
        var steps = actions.stream().flatMap(action -> operations.read(action, assets).stream()).toList();
        var result = flow.run(steps, input, calls);
        issues.addAll(result.issues());
        return result;
    }

    private static State joinExits(Flow.Result... phases) {
        var paths = new ArrayList<State>();
        for (var phase : phases) {
            paths.addAll(phase.cleanup());
        }
        paths.add(phases[phases.length - 1].exit());
        return State.merge(paths);
    }
}
