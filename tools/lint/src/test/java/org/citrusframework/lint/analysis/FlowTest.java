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

import java.nio.file.Path;
import java.util.List;

import org.citrusframework.lint.LintRequest;
import org.citrusframework.lint.analysis.Operation.Branch;
import org.citrusframework.lint.analysis.Operation.Group;
import org.citrusframework.lint.analysis.Operation.Read;
import org.citrusframework.lint.analysis.Operation.Write;
import org.citrusframework.lint.model.ActionNode;
import org.citrusframework.lint.model.Source;
import org.citrusframework.lint.model.Span;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlowTest {
    private final Source source = new Source(Path.of("test.yaml"), Source.Format.YAML, "x");
    private final Span span = new Span(source.path(), 0, 1);
    private final Flow flow = new Flow(source);
    private final State seed = State.seed(LintRequest.defaults(Path.of(".")));
    private final Read read = new Read("x", span, false);
    private final Read endpoint = new Read("x", span, true);
    private final Write write = new Write("x", span, false, false);
    private final Write create = new Write("x", span, true, false);
    private final Read index = new Read("i", span, false);
    private final Flow.Calls noCalls = (call, input) -> { throw new AssertionError(); };

    @Test
    void separatesMissingConditionalAndLateWrites() {
        assertEquals(List.of("variable-possibly-undefined"), rules(group("conditional", branch(write)), read));
        assertTrue(rules(group("choice", branch(write), new Branch("otherwise", List.of(write))), read).isEmpty());
        assertEquals(List.of("variable-use-before-declaration"), rules(read, write));
        assertEquals(List.of("endpoint-use-before-declaration"), rules(endpoint, create));
        assertEquals(List.of("endpoint-possibly-unresolved"), rules(group("conditional", branch(create)), endpoint));
        assertEquals(List.of("variable-duplicate"), ids(flow.declarations(List.of(write, write), seed, noCalls)));
        assertTrue(rules(write, write, read).isEmpty());
        assertEquals(List.of("endpoint-unresolved"), rules(write, endpoint));
        assertEquals(List.of("variable-undefined"), rules(create, read));
        assertEquals(List.of("endpoint-unresolved"), rules(new Write("x", span, false, true), read, endpoint));
    }

    @Test
    void invalidWriteDoesNotHideAnIndependentLaterDeclaration() {
        var invalid = new Write("x", span, false, true);
        assertEquals(List.of("variable-use-before-declaration"), rules(read, write, invalid));
        assertEquals(List.of("variable-use-before-declaration"), rules(read, invalid, write));
        assertTrue(rules(read, invalid).isEmpty());
        assertEquals(List.of("endpoint-use-before-declaration"),
                rules(endpoint, create, new Write("x", span, true, true)));
    }

    @Test
    void handlesLoopOrderBypassAndIndexScope() {
        var body = List.of(branch(index, write));
        assertEquals(List.of("variable-undefined", "variable-possibly-undefined", "variable-undefined"),
                rules(new Group(node("iterate"), body, "i", List.of(read, index)), read, index));
        assertEquals(List.of("variable-undefined"),
                rules(new Group(node("repeat"), body, "i", List.of(read, index)), read, index));
        assertTrue(rules(new Write("i", span, false, false), group("iterate", branch(index)), index).isEmpty());
    }

    @Test
    void joinsParallelButNotDetachedWrites() {
        assertEquals(List.of("variable-possibly-undefined"),
                rules(group("parallel", branch(read, create), branch(write)), read, endpoint));
        assertEquals(List.of("variable-possibly-undefined"), rules(group("async", branch(write)), read));
        assertEquals(List.of("variable-use-before-declaration"), rules(group("parallel", branch(read, write), branch(create))));
    }

    @Test
    void comparesParallelReadsWithTemplateOutputsWithoutSharingState() {
        var apply = new Operation.Call(node("apply-template"));
        var result = flow.run(List.of(group("parallel", branch(read), branch(apply), branch(create))), seed,
                (call, input) -> {
                    assertEquals(State.Status.ABSENT, input.status("x", true));
                    return flow.run(List.of(write), input, noCalls);
                });
        assertEquals(List.of("variable-possibly-undefined"), ids(result));
    }

    @Test
    void comparesReadsInsideTemplateWithParallelSiblingWrites() {
        var apply = new Operation.Call(node("apply-template"));
        var template = new Source(Path.of("template.yaml"), Source.Format.YAML, "x");
        var reference = new Read("x", new Span(template.path(), 0, 1), false);
        var result = flow.run(List.of(group("parallel", branch(apply), branch(write, create))), seed,
                (call, input) -> new Flow(template).run(List.of(reference), input, noCalls));
        assertEquals(List.of("variable-possibly-undefined"), ids(result));
        assertEquals(template.path(), result.issues().getFirst().path());
        var sameSource = flow.run(List.of(group("parallel", branch(apply), branch(create))), seed,
                (call, input) -> flow.run(List.of(endpoint), input, noCalls));
        assertEquals(List.of("endpoint-possibly-unresolved"), ids(sameSource));
    }

    @Test
    void invokesCallsAndRetainsEarlyFailureState() {
        var result = flow.run(List.of(write, new Operation.Call(node("apply-template")), endpoint), seed,
                (call, input) -> flow.run(List.of(read, create), input, noCalls));
        assertTrue(result.issues().isEmpty());
        assertTrue(result.cleanup().contains(seed));
        assertEquals(State.Status.DEFINITE, result.exit().status("x", true));
    }

    @Test
    void matchesOnlyEndpointStarsAndRejectsBlankAllowances() {
        State state = State.seed(request(List.of("a.*"), List.of("a.b", "order*Queue", "a[1]")));
        for (String name : List.of("a.b", "orderQueue", "order.in.Queue", "a[1]")) {
            assertEquals(State.Status.DEFINITE, state.status(name, true));
        }
        for (String name : List.of("acb", "OrderQueue", "orderQueueX", "a1")) {
            assertEquals(State.Status.ABSENT, state.status(name, true));
        }
        assertEquals(State.Status.ABSENT, state.status("a.b", false));
        assertEquals(State.Status.DEFINITE, state.status("a.*", false));
        assertThrows(IllegalArgumentException.class, () -> State.seed(request(List.of(" "), List.of())));
        assertThrows(IllegalArgumentException.class, () -> State.seed(request(List.of(), List.of(""))));
    }

    private LintRequest request(List<String> variables, List<String> endpoints) {
        return new LintRequest(Path.of("."), List.of(), List.of(), variables, endpoints, true, false);
    }

    private ActionNode node(String kind) {
        return new ActionNode(kind, List.of(), List.of(), span, false);
    }

    private Branch branch(Operation... actions) {
        return new Branch("actions", List.of(actions));
    }

    private Group group(String kind, Branch... branches) {
        return new Group(node(kind), List.of(branches), "i", List.of());
    }

    private List<String> rules(Operation... operations) {
        return ids(flow.run(List.of(operations), seed, noCalls));
    }

    private List<String> ids(Flow.Result result) {
        return result.issues().stream().map(issue -> issue.rule().id()).toList();
    }
}
