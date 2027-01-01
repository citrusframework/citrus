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

package org.citrusframework.jbang.cli.overview;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.github.freva.asciitable.AsciiTable;
import com.github.freva.asciitable.Column;
import com.github.freva.asciitable.ColumnData;
import com.github.freva.asciitable.HorizontalAlign;
import org.citrusframework.jbang.cli.JsonSupport;
import org.citrusframework.jbang.cli.overview.TestSuiteOverview.EndpointSummary;
import org.citrusframework.jbang.cli.overview.TestSuiteOverview.ExternalDependencySummary;
import org.citrusframework.message.MessagePayloadUtils;

/**
 * Renders a test suite overview as a table, JSON or Markdown document.
 */
public class OverviewRenderer {

    public String render(TestSuiteOverview overview, String format) throws Exception {
        return switch (format) {
            case "json" -> renderJson(overview);
            case "markdown" -> renderMarkdown(overview);
            case "table" -> renderTable(overview);
            default -> throw new IllegalArgumentException("Unsupported output format: " + format);
        };
    }

    public String renderJson(TestSuiteOverview overview) throws Exception {
        return MessagePayloadUtils.prettyPrintJson(JsonSupport.json().writeValueAsString(overview));
    }

    public String renderTable(TestSuiteOverview overview) {
        StringBuilder output = new StringBuilder();
        output.append("Citrus Test Suite Overview — ").append(overview.directory()).append("\n\n");

        List<List<String>> metricRows = new ArrayList<>();
        metricRows.add(List.of("Total test files", String.valueOf(overview.totalTestFiles())));
        metricRows.add(List.of("Test DSLs", formatDsls(overview.testFilesByDsl())));
        metricRows.add(List.of("Protocols", overview.protocols().isEmpty() ? "(none)"
                : String.join(", ", overview.protocols().keySet())));
        appendTable(output, List.of("METRIC", "VALUE"), metricRows);

        List<List<String>> endpointRows = new ArrayList<>();
        for (EndpointSummary endpoint : overview.endpoints()) {
            endpointRows.add(List.of(endpoint.name(), String.valueOf(endpoint.count()), endpoint.protocol()));
        }
        output.append("ENDPOINTS\n");
        appendTable(output, List.of("ENDPOINT", "COUNT", "PROTOCOL"), endpointRows);

        output.append("VALIDATION TYPES\n");
        appendTable(output, List.of("VALIDATION TYPE", "COUNT"), countRows(overview.validations()));

        output.append("TEST ACTIONS\n");
        appendTable(output, List.of("ACTION", "COUNT"), countRows(overview.testActions()));

        List<List<String>> dependencyRows = new ArrayList<>();
        for (ExternalDependencySummary dependency : overview.externalDependencies()) {
            dependencyRows.add(List.of(dependency.name(), String.valueOf(dependency.count()),
                    String.join(", ", dependency.details())));
        }
        output.append("EXTERNAL DEPENDENCIES\n");
        appendTable(output, List.of("DEPENDENCY", "COUNT", "DETAILS"), dependencyRows);

        if (!overview.warnings().isEmpty()) {
            output.append("WARNINGS\n");
            for (String warning : overview.warnings()) {
                output.append("- ").append(warning).append("\n");
            }
        }
        return output.toString().stripTrailing();
    }

    public String renderMarkdown(TestSuiteOverview overview) {
        StringBuilder output = new StringBuilder();
        output.append("# Citrus Test Suite Overview — ").append(overview.directory()).append("\n\n");

        output.append("## Metrics\n\n");
        output.append("| Metric | Value |\n| --- | --- |\n");
        output.append("| Total test files | ").append(overview.totalTestFiles()).append(" |\n");
        output.append("| Test DSLs | ").append(escapeMarkdown(formatDsls(overview.testFilesByDsl()))).append(" |\n\n");

        output.append("## Endpoints\n\n");
        if (overview.endpoints().isEmpty()) {
            output.append("_None found._\n\n");
        } else {
            output.append("| Endpoint | Count | Protocol |\n| --- | ---: | --- |\n");
            for (EndpointSummary endpoint : overview.endpoints()) {
                output.append("| ").append(escapeMarkdown(endpoint.name())).append(" | ")
                        .append(endpoint.count()).append(" | ")
                        .append(escapeMarkdown(endpoint.protocol())).append(" |\n");
            }
            output.append("\n");
        }

        output.append("## Validation Types\n\n");
        appendMarkdownCounts(output, "Validation Type", overview.validations());

        output.append("## Test Actions\n\n");
        appendMarkdownCounts(output, "Action", overview.testActions());

        output.append("## External Dependencies\n\n");
        if (overview.externalDependencies().isEmpty()) {
            output.append("_None found._\n\n");
        } else {
            output.append("| Dependency | Count | Details |\n| --- | ---: | --- |\n");
            for (ExternalDependencySummary dependency : overview.externalDependencies()) {
                output.append("| ").append(escapeMarkdown(dependency.name())).append(" | ")
                        .append(dependency.count()).append(" | ")
                        .append(escapeMarkdown(String.join(", ", dependency.details()))).append(" |\n");
            }
            output.append("\n");
        }

        if (!overview.warnings().isEmpty()) {
            output.append("## Warnings\n\n");
            for (String warning : overview.warnings()) {
                output.append("- ").append(warning).append("\n");
            }
        }
        return output.toString().stripTrailing();
    }

    private void appendMarkdownCounts(StringBuilder output, String header, Map<String, Integer> counts) {
        if (counts.isEmpty()) {
            output.append("_None found._\n\n");
            return;
        }
        output.append("| ").append(header).append(" | Count |\n| --- | ---: |\n");
        counts.forEach((name, count) -> output.append("| ").append(escapeMarkdown(name)).append(" | ")
                .append(count).append(" |\n"));
        output.append("\n");
    }

    private void appendTable(StringBuilder output, List<String> headers, List<List<String>> rows) {
        if (rows.isEmpty()) {
            output.append(String.join("  ", headers)).append("\n");
            output.append("(none)\n\n");
            return;
        }
        List<ColumnData<List<String>>> columns = new ArrayList<>();
        for (int i = 0; i < headers.size(); i++) {
            final int index = i;
            Column column = new Column().header(headers.get(i));
            if (i == 0) {
                column.dataAlign(HorizontalAlign.LEFT);
            }
            columns.add(column.with(row -> row.get(index)));
        }
        output.append(AsciiTable.getTable(AsciiTable.NO_BORDERS, rows, columns)).append("\n\n");
    }

    private List<List<String>> countRows(Map<String, Integer> counts) {
        List<List<String>> rows = new ArrayList<>();
        counts.forEach((name, count) -> rows.add(List.of(name, String.valueOf(count))));
        return rows;
    }

    private String formatDsls(Map<String, Integer> dslCounts) {
        if (dslCounts.isEmpty()) {
            return "(none)";
        }
        return dslCounts.entrySet().stream()
                .map(e -> "%s (%d)".formatted(e.getKey(), e.getValue()))
                .collect(Collectors.joining(", "));
    }

    private String escapeMarkdown(String value) {
        return value == null ? "" : value.replace("|", "\\|").replace("\n", " ");
    }
}
