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

package org.citrusframework.lint.report;

import java.nio.file.Path;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import org.citrusframework.lint.LintRequest;
import org.citrusframework.lint.LintResult;
import org.citrusframework.lint.LintResult.Outcome;
import org.citrusframework.lint.model.Diagnostic;
import org.citrusframework.lint.model.Diagnostic.Location;
import org.citrusframework.lint.model.Source;

public final class Results {
    private Results() {
    }

    public static LintResult finish(LintRequest request, Map<Path, Source.Format> inventory, List<Diagnostic> findings) {
        return finish(request, Collections.frequency(inventory.values(), Source.Format.YAML),
                Collections.frequency(inventory.values(), Source.Format.XML), findings);
    }

    public static LintResult finish(LintRequest request, int yaml, int xml, List<Diagnostic> findings) {
        var diagnostics = findings.stream().distinct().sorted(order(request.base())).toList();
        int errors = 0;
        int warnings = 0;
        boolean incomplete = false;
        for (var diagnostic : diagnostics) {
            switch (diagnostic.severity()) {
                case ERROR -> errors++;
                case WARNING -> warnings++;
                case OPERATIONAL -> incomplete = true;
            }
        }

        Outcome outcome = Outcome.PASS;
        if (incomplete) {
            outcome = Outcome.INCOMPLETE;
        } else if ((request.failOnError() && errors > 0) || (request.failOnWarning() && warnings > 0)) {
            outcome = Outcome.FINDINGS;
        }
        return new LintResult(outcome, diagnostics, errors, warnings, yaml, xml);
    }

    public static String displayPath(Path base, Path path) {
        Path root = base.toAbsolutePath().normalize();
        Path file = root.resolve(path).normalize();
        Path display = root.getRoot().equals(file.getRoot()) ? root.relativize(file) : file;
        return display.toString().isEmpty() ? "." : display.toString().replace(display.getFileSystem().getSeparator(), "/");
    }

    private static Comparator<Diagnostic> order(Path base) {
        var locations = Comparator.comparing((Location loc) -> displayPath(base, loc.span().path()))
                .thenComparingInt(loc -> loc.start().line())
                .thenComparingInt(loc -> loc.start().column())
                .thenComparingInt(loc -> loc.end().line())
                .thenComparingInt(loc -> loc.end().column())
                .thenComparing(loc -> loc.span().path())
                .thenComparingInt(loc -> loc.span().start())
                .thenComparingInt(loc -> loc.span().end());
        return Comparator.comparing((Diagnostic d) -> displayPath(base, d.path()))
                .thenComparingInt(Diagnostic::line)
                .thenComparingInt(Diagnostic::column)
                .thenComparing(d -> d.rule().id())
                .thenComparing(Diagnostic::message)
                .thenComparing(Diagnostic::location, locations)
                .thenComparing(Diagnostic::related, (left, right) -> compareRelated(left, right, locations))
                .thenComparing(d -> d.hint().orElse(null), Comparator.nullsFirst(Comparator.naturalOrder()));
    }

    private static int compareRelated(List<Location> left, List<Location> right, Comparator<Location> locations) {
        for (int i = 0; i < Math.min(left.size(), right.size()); i++) {
            int order = locations.compare(left.get(i), right.get(i));
            if (order != 0) {
                return order;
            }
        }
        return Integer.compare(left.size(), right.size());
    }
}
