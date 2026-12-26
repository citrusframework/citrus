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
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.citrusframework.lint.LintRequest;
import org.citrusframework.lint.LintResult;
import org.citrusframework.lint.model.Diagnostic;
import org.citrusframework.lint.model.Source;
import org.citrusframework.lint.model.Span;
import org.citrusframework.lint.rules.Rule;
import org.junit.jupiter.api.Test;

import static org.citrusframework.lint.LintResult.Outcome.FINDINGS;
import static org.citrusframework.lint.LintResult.Outcome.INCOMPLETE;
import static org.citrusframework.lint.LintResult.Outcome.PASS;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ResultsTest {
    private final Path base = Path.of("project").toAbsolutePath();
    private final Source a = new Source(base.resolve("a/test.yaml"), Source.Format.YAML, "a\r\n\t😀x");
    private final Source b = new Source(base.resolve("b/test.yaml"), Source.Format.YAML, "b");
    private final Map<Path, Source.Format> files = Map.of(a.path(), a.format(), b.path(), b.format(),
            base.resolve("test.xml"), Source.Format.XML);

    @Test
    void thresholdsAreIndependentAndIncompleteWins() {
        assertAll(
                () -> checkThresholds(false, false),
                () -> checkThresholds(false, true),
                () -> checkThresholds(true, false),
                () -> checkThresholds(true, true));
    }

    private void checkThresholds(boolean errors, boolean warnings) {
        var request = new LintRequest(base, List.of(), List.of(), List.of(), List.of(), errors, warnings);
        var error = Diagnostic.at(Rule.ACTION_UNKNOWN, b, 0, 1, "unknown action");
        var warning = Diagnostic.at(Rule.VARIABLE_DUPLICATE, a, 6, 7, "duplicate");
        var unreadable = Diagnostic.at(Rule.LINT_IO, base.resolve("test.xml"), "unreadable");
        assertEquals(PASS, Results.finish(request, files, List.of()).outcome());
        assertEquals(errors ? FINDINGS : PASS, Results.finish(request, files, List.of(error)).outcome());
        assertEquals(warnings ? FINDINGS : PASS, Results.finish(request, files, List.of(warning)).outcome());
        var mixed = Results.finish(request, files, List.of(error, warning));
        assertEquals(errors || warnings ? FINDINGS : PASS, mixed.outcome());
        assertEquals(List.of(warning, error), mixed.diagnostics());

        var first = warning.withRelated(a.locate(new Span(a.path(), 0, 1)), error.location());
        var second = warning.withRelated(a.locate(new Span(a.path(), 3, 4)), error.location());
        var ordered = List.of(first, first.withHint("hint"), second, error, unreadable);
        LintResult original = Results.finish(request, files, ordered);
        assertEquals(INCOMPLETE, original.outcome());
        assertEquals(ordered, original.diagnostics());
        assertEquals(1, original.errors());
        assertEquals(3, original.warnings());
        assertEquals(2, original.yamlFiles());
        assertEquals(1, original.xmlFiles());
        var duplicates = new ArrayList<>(ordered);
        duplicates.addAll(ordered);
        Collections.shuffle(duplicates, new Random(42));
        assertEquals(original, Results.finish(request, files, duplicates));
    }

    @Test
    void capturesOriginalCoordinates() {
        var diagnostic = Diagnostic.at(Rule.DSL_PARSE_ERROR, a, 6, 7, "parse");
        assertEquals(new Source.Position(2, 3), diagnostic.location().start());
        assertEquals(new Source.Position(2, 4), diagnostic.location().end());
        assertEquals(new Source.Position(1, 1), Diagnostic.at(Rule.LINT_INPUT, base, "input").location().start());
        assertEquals("dsl-parse-error", diagnostic.rule().id());
        assertThrows(IllegalArgumentException.class, () -> b.locate(new Span(a.path(), 0, 1)));
    }

    @Test
    void defaultsAndInputsAreImmutable() {
        var paths = new ArrayList<Path>();
        var request = new LintRequest(base, paths, paths, List.of(), List.of(), true, false);
        paths.add(base);
        assertEquals(LintRequest.defaults(base), request);
        assertThrows(UnsupportedOperationException.class, () -> request.sources().add(base));
    }
}
