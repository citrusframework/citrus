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

import java.util.ArrayList;
import java.util.List;

import org.citrusframework.lint.LintResult;
import org.citrusframework.lint.model.Diagnostic;
import org.citrusframework.lint.rules.Rule.Severity;

public final class TextReport {
    public enum Level { INFO, WARN, ERROR }

    public record Line(Level level, String text) { }

    private TextReport() {
    }

    public static List<Line> lines(LintResult result) {
        var lines = new ArrayList<Line>();
        lines.add(new Line(Level.INFO, "Analyzing " + result.yamlFiles() + " YAML and " + result.xmlFiles() + " XML test files"));
        lines.add(new Line(Level.INFO, "Validating Citrus DSL semantics"));
        for (var issue : result.diagnostics()) {
            lines.add(diagnostic(issue));
        }
        lines.add(new Line(Level.INFO, "Analyzed " + (result.yamlFiles() + result.xmlFiles()) + " files"));
        String suffix = result.outcome() == LintResult.Outcome.INCOMPLETE ? " (incomplete)" : "";
        lines.add(new Line(Level.INFO, result.errors() + " errors, " + result.warnings() + " warnings" + suffix));
        return List.copyOf(lines);
    }

    public static Line diagnostic(Diagnostic issue) {
        boolean warning = issue.severity() == Severity.WARNING;
        var path = issue.path().toString().replace(issue.path().getFileSystem().getSeparator(), "/");
        var text = path + ":[" + issue.line() + "," + issue.column() + "] " + (warning ? "warning" : "error")
                + " [" + issue.rule().id() + "] " + issue.message();
        return new Line(warning ? Level.WARN : Level.ERROR, text.replaceAll("[\\p{Cc}\\p{Zl}\\p{Zp}]", " "));
    }
}
