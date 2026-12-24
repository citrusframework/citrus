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
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.citrusframework.lint.model.Diagnostic;
import org.citrusframework.lint.model.DslFile;
import org.citrusframework.lint.model.Span;
import org.citrusframework.lint.report.Results;
import org.citrusframework.lint.rules.Rule;

/** Every resolved apply-template action maps to its target. Order excludes cyclic templates. */
public record TemplateGraph(Map<Span, Path> edges, Set<Path> cyclic, List<Path> order) {
    public TemplateGraph {
        edges = Collections.unmodifiableMap(new LinkedHashMap<>(edges));
        cyclic = Set.copyOf(cyclic);
        order = List.copyOf(order);
    }

    static TemplateGraph build(Path base, Map<Path, DslFile> files, Map<Span, Path> edges, List<Diagnostic> issues) {
        var outgoing = new LinkedHashMap<Path, List<Span>>();
        var incoming = new HashMap<Path, List<Path>>();
        var byPath = Comparator.comparing((Path path) -> Results.displayPath(base, path)).thenComparing(Path::compareTo);
        files.values().stream().filter(file -> file.kind() == DslFile.Kind.TEMPLATE)
                .map(DslFile::path).sorted(byPath).forEach(path -> {
                    outgoing.put(path, new ArrayList<>());
                    incoming.put(path, new ArrayList<>());
                });
        edges.forEach((span, target) -> {
            if (outgoing.containsKey(span.path())) {
                outgoing.get(span.path()).add(span);
                incoming.get(target).add(span.path());
            }
        });
        outgoing.values().forEach(calls -> calls.sort(Comparator.comparingInt(Span::start)));

        // Kosaraju's algorithm, with explicit stacks for deep chains of small files.
        var order = postorder(outgoing, edges);
        var cyclic = new HashSet<Path>();
        var visited = new HashSet<Path>();
        for (Path path : order.reversed()) {
            if (!visited.add(path)) {
                continue;
            }
            var component = new HashSet<Path>();
            var stack = new ArrayDeque<Path>();
            stack.push(path);
            while (!stack.isEmpty()) {
                Path member = stack.pop();
                component.add(member);
                incoming.get(member).stream().filter(visited::add).forEach(stack::push);
            }
            Path first = Collections.min(component, byPath);
            outgoing.get(first).stream().filter(call -> component.contains(edges.get(call))).findFirst().ifPresent(call -> {
                cyclic.addAll(component);
                var cycle = cyclePath(call, component, outgoing, edges);
                String message = cycle.stream().map(p -> Results.displayPath(base, p)).collect(Collectors.joining(" -> "));
                issues.add(Diagnostic.at(Rule.TEMPLATE_CYCLE, files.get(first).source(), call, "Template cycle: " + message));
            });
        }
        order.removeIf(cyclic::contains);
        return new TemplateGraph(edges, cyclic, order);
    }

    private static List<Path> postorder(Map<Path, List<Span>> outgoing, Map<Span, Path> edges) {
        record Frame(Path path, Iterator<Span> next) { }
        var order = new ArrayList<Path>();
        var visited = new HashSet<Path>();
        var stack = new ArrayDeque<Frame>();
        for (Path root : outgoing.keySet()) {
            if (visited.add(root)) {
                stack.push(new Frame(root, outgoing.get(root).iterator()));
            }
            while (!stack.isEmpty()) {
                var frame = stack.peek();
                if (!frame.next().hasNext()) {
                    order.add(stack.pop().path());
                } else {
                    Path target = edges.get(frame.next().next());
                    if (visited.add(target)) {
                        stack.push(new Frame(target, outgoing.get(target).iterator()));
                    }
                }
            }
        }
        return order;
    }

    private static List<Path> cyclePath(Span call, Set<Path> component, Map<Path, List<Span>> outgoing,
                                        Map<Span, Path> edges) {
        Path target = edges.get(call);
        var previous = new HashMap<Path, Path>();
        var queue = new ArrayDeque<Path>();
        queue.add(target);
        previous.put(target, target);
        while (!previous.containsKey(call.path())) {
            Path current = queue.remove();
            for (Span step : outgoing.get(current)) {
                Path next = edges.get(step);
                if (component.contains(next) && previous.putIfAbsent(next, current) == null) {
                    queue.add(next);
                }
            }
        }
        var path = new ArrayList<Path>();
        for (Path node = call.path(); !node.equals(target); node = previous.get(node)) {
            path.add(node);
        }
        path.add(target);
        path.add(call.path());
        return path.reversed();
    }
}
