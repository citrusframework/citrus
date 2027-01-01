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
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.citrusframework.lint.analysis.Operation.Read;
import org.citrusframework.lint.catalog.CatalogBundle;
import org.citrusframework.lint.model.Diagnostic;
import org.citrusframework.lint.model.Diagnostic.Location;
import org.citrusframework.lint.model.Source;
import org.citrusframework.lint.model.Span;
import org.citrusframework.lint.model.Template;
import org.citrusframework.lint.rules.Rule;

/** A body analyzed with no caller bindings. Writes are additive, so its exit can be joined
 * with any parameterized entry state. Defaults stay symbolic because overrides can remove reads. */
record TemplateSummary(Source source, boolean shared, Map<String, List<Operation>> defaults,
                       List<Input> inputs, State writes, List<State> cleanup) {

    record Input(Read read, Location origin, boolean required, boolean possible) { }

    static Map<String, List<Operation>> defaults(Template template, Operations reader, CatalogBundle assets) {
        var defaults = new LinkedHashMap<String, List<Operation>>();
        for (var entry : template.parameters()) {
            if (entry.field("value").isPresent()) {
                defaults.put(entry.text("name"), reader.variable(entry, assets));
            }
        }
        return defaults;
    }

    static TemplateSummary of(Source source, Template template, Map<String, List<Operation>> defaults,
                              Flow.Result body, Map<Span, Read> reads, List<Operation> operations) {
        var hints = template.parameters().stream().map(entry -> entry.text("name")).collect(Collectors.toSet());
        var dependencies = new IdentityHashMap<Span, Set<String>>();
        body.pending().forEach((issue, read) -> {
            if (!read.endpoint() && !read.conditional()) {
                dependencies.computeIfAbsent(issue.span(), ignored -> new HashSet<>()).add(read.name());
            }
            if (issue.rule() == Rule.TEMPLATE_PARAMETER_MISSING) {
                hints.add(read.name());
            }
        });
        var unconditional = unconditional(operations, dependencies);
        var inputs = new LinkedHashSet<Input>();
        var requiredNames = new HashSet<String>();
        for (var issue : body.issues()) {
            var origin = issue.related().isEmpty() ? issue.location() : issue.related().getLast();
            var read = body.pending().get(issue);
            boolean possible = read == null;
            if (possible) {
                read = reads.get(origin.span());
            }
            if (read == null) {
                continue;
            }
            boolean required = !read.endpoint() && hints.contains(read.name()) && unconditional.contains(read.name());
            if (required && (possible || read.conditional() || !requiredNames.add(read.name()))) {
                continue;
            }
            if (!unconditional.contains(read.name())) {
                read = new Read(read.name(), read.span(), read.endpoint(), true);
            }
            inputs.add(new Input(read, origin, required, possible));
        }
        // Callers merge all failure paths for cleanup. Collapse them here to avoid
        // expanding a shared dependency once per path through the call graph.
        List<State> failures = body.cleanup().isEmpty() ? List.of() : List.of(State.merge(body.cleanup()));
        return new TemplateSummary(source, template.globalContext(), defaults, List.copyOf(inputs), body.exit(), failures);
    }

    // Only unresolved reads participate, so assignments before a read exclude it from the intersection.
    private static Set<String> unconditional(List<Operation> operations, Map<Span, Set<String>> dependencies) {
        var names = new HashSet<String>();
        for (var operation : operations) {
            if (operation instanceof Operation.Group group) {
                names.addAll(unconditional(group.condition(), dependencies));
                names.addAll(branchRequirements(group, dependencies));
            } else {
                names.addAll(dependencies.getOrDefault(operation.span(), Set.of()));
                if (operation instanceof Operation.Call call) {
                    call.bindings().values().forEach(binding -> names.addAll(unconditional(binding, dependencies)));
                }
            }
        }
        return names;
    }

    private static Set<String> branchRequirements(Operation.Group group, Map<Span, Set<String>> dependencies) {
        var branches = group.groups().stream();
        switch (group.node().kind()) {
            case "conditional", "choice", "choose" -> {
                if (group.groups().stream().noneMatch(b -> Set.of("else", "otherwise", "default").contains(b.name()))) {
                    return Set.of();
                }
                return branches.map(b -> unconditional(b.actions(), dependencies)).reduce((left, right) -> {
                    left.retainAll(right);
                    return left;
                }).orElse(Set.of());
            }
            case "iterate" -> { return Set.of(); }
            case "async" -> branches = branches.filter(b -> b.name().equals("actions"));
            default -> { }
        }
        return branches.flatMap(b -> unconditional(b.actions(), dependencies).stream()).collect(Collectors.toSet());
    }

    Flow.Result apply(Operation.Call call, Source callerSource, State caller, Flow.Calls calls) {
        var site = callerSource.locate(call.span());
        var bindings = new LinkedHashMap<>(defaults);
        bindings.putAll(call.bindings());
        var state = caller;
        var failures = new ArrayList<State>();
        var issues = new ArrayList<Diagnostic>();
        var pending = new IdentityHashMap<Diagnostic, Read>();
        for (var binding : bindings.entrySet()) {
            boolean supplied = call.bindings().containsKey(binding.getKey());
            var operations = binding.getValue().stream().filter(op -> !(op instanceof Operation.Finding)).toList();
            var result = new Flow(supplied ? callerSource : source).run(operations, state, calls);
            state = result.exit();
            failures.addAll(result.cleanup());
            for (var issue : result.issues()) {
                var read = result.pending().get(issue);
                var relocated = supplied ? issue
                        : new Diagnostic(issue.rule(), site, issue.message(), issue.hint(), List.of(issue.location()));
                issues.add(relocated);
                if (read != null) {
                    pending.put(relocated, read);
                }
            }
        }
        for (var input : inputs) {
            var read = input.read();
            var status = state.status(read.name(), read.endpoint());
            if (status == State.Status.DEFINITE || status == State.Status.OPAQUE) {
                continue;
            }
            boolean possible = input.possible() || status == State.Status.POSSIBLE;
            var issue = diagnostic(input, site, possible);
            issues.add(issue);
            if (!possible) {
                pending.put(issue, read);
            }
        }
        if (!shared) {
            return new Flow.Result(caller, List.of(), issues, pending);
        }
        for (var failure : cleanup) {
            failures.add(State.join(List.of(state, failure)));
        }
        return new Flow.Result(State.join(List.of(state, writes)), failures, issues, pending);
    }

    private static Diagnostic diagnostic(Input input, Location site, boolean possible) {
        var read = input.read();
        if (input.required() && !possible) {
            return Diagnostic.at(Rule.TEMPLATE_PARAMETER_MISSING, site,
                    "Missing template parameter '" + read.name() + "'").withRelated(input.origin());
        }
        Rule rule = read.endpoint()
                ? (possible ? Rule.ENDPOINT_POSSIBLY_UNRESOLVED : Rule.ENDPOINT_UNRESOLVED)
                : (possible ? Rule.VARIABLE_POSSIBLY_UNDEFINED : Rule.VARIABLE_UNDEFINED);
        return Diagnostic.at(rule, site, Flow.readMessage(rule, read)).withRelated(input.origin());
    }
}
