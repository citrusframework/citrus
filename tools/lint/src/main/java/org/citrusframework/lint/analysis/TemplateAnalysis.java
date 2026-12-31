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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import org.citrusframework.lint.LintRequest;
import org.citrusframework.lint.catalog.CatalogBundle;
import org.citrusframework.lint.model.Diagnostic;
import org.citrusframework.lint.model.Source;
import org.citrusframework.lint.model.Span;
import org.citrusframework.lint.model.Template;

/** Resolve calls against summaries compiled in dependency order within a single inventory. */
public final class TemplateAnalysis implements Flow.Calls {
    private final Inventory inventory;
    // Separate reads can share a fallback source position.
    private final Map<Span, Operation.Read> reads = new IdentityHashMap<>();
    private final Map<Path, TemplateSummary> summaries = new HashMap<>();
    private final Map<Path, FileScan> scans = new HashMap<>();
    private final List<Diagnostic> issues = new ArrayList<>();

    private TemplateAnalysis(Inventory inventory) {
        this.inventory = inventory;
    }

    public static TemplateAnalysis build(Inventory inventory, CatalogBundle assets) {
        var analysis = new TemplateAnalysis(inventory);
        var paths = new ArrayList<>(inventory.graph().order());
        paths.addAll(inventory.graph().cyclic().stream().sorted().toList());
        for (var path : paths) {
            var file = inventory.files().get(path);
            var template = (Template) file.root();
            var reader = new Operations(file.source(), inventory.propertyNames());
            var body = template.actions().stream().flatMap(action -> reader.read(action, assets).stream()).toList();

            var defaults = TemplateSummary.defaults(template, reader, assets);
            analysis.index(body);
            defaults.values().forEach(analysis::index);
            if (!inventory.graph().cyclic().contains(path)) {
                analysis.summaries.put(path, analysis.summarize(file.source(), template, defaults, body));
            }
            analysis.scans.put(path, reader.scanData());
        }
        return analysis;
    }

    /** The actions, values and expressions the template analysis visited per file. */
    public Map<Path, FileScan> scans() {
        return Map.copyOf(scans);
    }

    TemplateSummary summarize(Source source, Template template, Map<String, List<Operation>> defaults,
                              List<Operation> body) {
        var result = new Flow(source).run(body, State.seed(LintRequest.defaults(source.path())), this);
        return TemplateSummary.of(source, template, defaults, result, reads, body);
    }

    private void index(List<Operation> operations) {
        for (var operation : operations) {
            switch (operation) {
                case Operation.Finding finding -> issues.add(finding.diagnostic());
                case Operation.Read read -> reads.put(read.span(), read);
                case Operation.Call call -> call.bindings().values().forEach(this::index);
                case Operation.Group group -> {
                    index(group.condition());
                    group.groups().forEach(branch -> index(branch.actions()));
                }
                default -> { }
            }
        }
    }

    public List<Diagnostic> issues() {
        return List.copyOf(issues);
    }

    @Override
    public Flow.Result apply(Operation.Call call, State input) {
        var summary = summaries.get(inventory.graph().edges().get(call.span()));
        var caller = inventory.files().get(call.span().path()).source();
        if (summary == null) {
            var arguments = call.bindings().values().stream().flatMap(List::stream).toList();
            var result = new Flow(caller).run(arguments, input, this);
            return new Flow.Result(input, List.of(), result.issues(), result.pending());
        }
        return summary.apply(call, caller, input, this);
    }
}
