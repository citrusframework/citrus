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
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.citrusframework.lint.analysis.Operation.Group;
import org.citrusframework.lint.analysis.Operation.Read;
import org.citrusframework.lint.analysis.Operation.Write;
import org.citrusframework.lint.analysis.State.Status;
import org.citrusframework.lint.analysis.State.Symbol;
import org.citrusframework.lint.model.Diagnostic;
import org.citrusframework.lint.model.Source;
import org.citrusframework.lint.rules.Rule;

/** Transfer ordered operations against the success path while retaining cleanup inputs. */
public final class Flow {
    /** Preserve unresolved reads across calls, including diagnostics relocated to a call site. */
    public record Result(State exit, List<State> cleanup, List<Diagnostic> issues, Map<Diagnostic, Read> pending) {
        public Result {
            cleanup = List.copyOf(cleanup);
            issues = List.copyOf(issues);
            pending = Collections.unmodifiableMap(new IdentityHashMap<>(pending));
        }

        public Result(State exit, List<State> cleanup, List<Diagnostic> issues) {
            this(exit, cleanup, issues, Map.of());
        }
    }

    private static final class Findings {
        private final List<Diagnostic> issues = new ArrayList<>();
        private final Map<Diagnostic, Read> pending = new IdentityHashMap<>();

        void add(Result result) {
            issues.addAll(result.issues());
            pending.putAll(result.pending());
        }

        Result finish(State exit, List<State> cleanup) {
            return new Result(exit, cleanup, issues, pending);
        }
    }

    @FunctionalInterface
    public interface Calls {
        Result apply(Operation.Call call, State input);
    }

    private final Source source;

    public Flow(Source source) {
        this.source = source;
    }

    public Result declarations(List<Operation> operations, State input, Calls calls) {
        var names = new HashSet<String>();
        var findings = new Findings();
        for (Operation op : operations) {
            if (op instanceof Write write && !write.endpoint() && !names.add(write.name())) {
                findings.issues.add(Diagnostic.at(Rule.VARIABLE_DUPLICATE, source, write.span(),
                        "Duplicate variable '" + write.name() + "'"));
            }
        }
        var result = run(operations, input, calls);
        findings.add(result);
        return findings.finish(result.exit(), result.cleanup());
    }

    public Result run(List<Operation> operations, State input, Calls calls) {
        var lastValid = new HashMap<Symbol, Integer>();
        var lastInvalid = new HashMap<Symbol, Integer>();
        for (int i = 0; i < operations.size(); i++) {
            if (operations.get(i) instanceof Write write) {
                (write.invalid() ? lastInvalid : lastValid).put(new Symbol(write.name(), write.endpoint()), i);
            }
        }
        var findings = new Findings();
        var cleanup = new ArrayList<State>();
        State state = input;
        for (int i = 0; i < operations.size(); i++) {
            var op = operations.get(i);
            switch (op) {
                case Operation.Finding finding -> findings.issues.add(finding.diagnostic());
                case Read read -> {
                    var symbol = new Symbol(read.name(), read.endpoint());
                    boolean later = lastValid.getOrDefault(symbol, -1) > i;
                    if (later || lastInvalid.getOrDefault(symbol, -1) <= i) {
                        check(read, state, later, findings);
                    }
                }
                case Write write -> {
                    cleanup.add(state);
                    if (!write.invalid()) {
                        state = state.define(write.name(), write.endpoint());
                    } else if (state.status(write.name(), write.endpoint()) == Status.ABSENT) {
                        state = state.with(new Symbol(write.name(), write.endpoint()), Status.OPAQUE);
                    }
                }
                case Operation.Call call -> {
                    cleanup.add(state);
                    Result result = calls.apply(call, state);
                    state = result.exit();
                    cleanup.addAll(result.cleanup());
                    findings.add(result);
                }
                case Group group -> {
                    cleanup.add(state);
                    Result result = group(group, state, calls);
                    state = result.exit();
                    cleanup.addAll(result.cleanup());
                    findings.add(result);
                }
            }
        }
        return findings.finish(state, cleanup);
    }

    private void check(Read read, State state, boolean later, Findings findings) {
        boolean endpoint = read.endpoint();
        Rule rule = switch (state.status(read.name(), endpoint)) {
            case DEFINITE, OPAQUE -> null;
            case POSSIBLE -> endpoint ? Rule.ENDPOINT_POSSIBLY_UNRESOLVED : Rule.VARIABLE_POSSIBLY_UNDEFINED;
            case ABSENT -> {
                if (later) {
                    yield endpoint ? Rule.ENDPOINT_USE_BEFORE_DECLARATION : Rule.VARIABLE_USE_BEFORE_DECLARATION;
                }
                yield endpoint ? Rule.ENDPOINT_UNRESOLVED : Rule.VARIABLE_UNDEFINED;
            }
        };
        if (rule != null) {
            var issue = Diagnostic.at(rule, source, read.span(), readMessage(rule, read));
            if (state.status(read.name(), endpoint) == Status.ABSENT) {
                findings.pending.put(issue, read);
            }
            findings.issues.add(issue);
        }
    }

    private Result group(Group group, State input, Calls calls) {
        return switch (group.node().kind()) {
            case "conditional", "choice", "choose" -> alternatives(group, input, calls);
            case "parallel" -> parallel(group, input, calls);
            case "iterate", "repeat", "repeat-on-error" -> loop(group, input, calls);
            case "async" -> detached(group, input, calls);
            case "timer" -> {
                String id = group.node().text("id");
                State tick = id.isBlank() ? input : input.define(id + "-index", false);
                var result = run(actions(group), tick, calls);
                yield Boolean.parseBoolean(group.node().text("fork"))
                        ? new Result(State.merge(List.of(input, result.exit())), List.of(input), result.issues(), result.pending())
                        : result;
            }
            default -> run(actions(group), input, calls);
        };
    }

    private Result detached(Group group, State input, Calls calls) {
        var body = group.groups().stream().filter(branch -> branch.name().equals("actions"))
                .flatMap(branch -> branch.actions().stream()).toList();
        var result = run(body, input, calls);
        var exits = new ArrayList<>(List.of(input, result.exit()));
        var findings = new Findings();
        findings.add(result);
        for (var branch : group.groups()) {
            if (!branch.name().equals("actions")) {
                var start = branch.name().equals("success") ? result.exit() : State.merge(List.of(input, result.exit()));
                var callback = run(branch.actions(), start, calls);
                exits.add(callback.exit());
                findings.add(callback);
            }
        }
        return findings.finish(State.merge(exits), List.of(input));
    }

    private static List<Operation> actions(Group group) {
        return group.groups().stream().flatMap(branch -> branch.actions().stream()).toList();
    }

    private Result loop(Group group, State input, Calls calls) {
        boolean preTest = group.node().kind().equals("iterate");
        var index = new Symbol(group.index(), false);
        var original = input.status(group.index(), false);
        State local = input.define(group.index(), false);
        var first = run(preTest ? group.condition() : actions(group), local, calls);
        var second = run(preTest ? actions(group) : group.condition(), first.exit(), calls);
        var findings = new Findings();
        findings.add(first);
        findings.add(second);
        var cleanup = new ArrayList<>(first.cleanup());
        cleanup.addAll(second.cleanup());
        State exit = second.exit().with(index, original);
        return findings.finish(preTest ? State.merge(List.of(input, exit)) : exit,
                cleanup.stream().map(state -> state.with(index, original)).toList());
    }

    private Result alternatives(Group group, State input, Calls calls) {
        var exits = new ArrayList<State>();
        var cleanup = new ArrayList<State>();
        var findings = new Findings();
        if (group.groups().stream().noneMatch(branch -> Set.of("else", "otherwise", "default").contains(branch.name()))) {
            exits.add(input);
        }
        for (var branch : group.groups()) {
            var result = run(branch.actions(), input, calls);
            cleanup.addAll(result.cleanup());
            exits.add(result.exit());
            findings.add(result);
        }
        return findings.finish(State.merge(exits), cleanup);
    }

    private Result parallel(Group group, State input, Calls calls) {
        // Defer missing reads until all siblings (including template calls) have returned.
        // Preserve identity because separate references may have identical source spans.
        var branches = group.groups().stream().map(branch -> run(branch.actions(), input, calls)).toList();
        var findings = new Findings();
        var cleanup = new ArrayList<State>();
        for (var branch : branches) {
            cleanup.addAll(branch.cleanup());
            for (var issue : branch.issues()) {
                Read read = branch.pending().get(issue);
                if (read == null) {
                    findings.issues.add(issue);
                    continue;
                }
                var status = branches.stream().filter(other -> other != branch)
                        .map(other -> other.exit().status(read.name(), read.endpoint()))
                        .max(Status::compareTo).orElse(Status.ABSENT);
                switch (status) {
                    case ABSENT -> {
                        findings.issues.add(issue);
                        findings.pending.put(issue, read);
                    }
                    case OPAQUE -> { }
                    case POSSIBLE, DEFINITE -> {
                        var rule = read.endpoint() ? Rule.ENDPOINT_POSSIBLY_UNRESOLVED : Rule.VARIABLE_POSSIBLY_UNDEFINED;
                        String message = readMessage(rule, read);
                        findings.issues.add(new Diagnostic(rule, issue.location(), message, issue.hint(), issue.related()));
                    }
                }
            }
        }
        var exit = branches.isEmpty() ? input : State.join(branches.stream().map(Result::exit).toList());
        return findings.finish(exit, cleanup);
    }

    static String readMessage(Rule rule, Read read) {
        String symbol = (read.endpoint() ? "Endpoint '" : "Variable '") + read.name() + "'";
        return switch (rule) {
            case VARIABLE_UNDEFINED -> "Undefined variable '" + read.name() + "'";
            case ENDPOINT_UNRESOLVED -> "Unresolved endpoint '" + read.name() + "'";
            case VARIABLE_USE_BEFORE_DECLARATION, ENDPOINT_USE_BEFORE_DECLARATION -> symbol + " used before declaration";
            default -> symbol + " may be unavailable";
        };
    }
}
