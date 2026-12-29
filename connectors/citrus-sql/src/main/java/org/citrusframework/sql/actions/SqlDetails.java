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

package org.citrusframework.sql.actions;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.citrusframework.base.report.TestActionDetails;
import org.citrusframework.base.report.TestFlowReporterSettings;
import org.citrusframework.report.ReportMasker;
import org.citrusframework.report.ReportText;
import org.springframework.core.NestedExceptionUtils;

/**
 * Records the statements of one execution of a SQL action for the flow report. The names of the details have the number
 * of the statement when there are several statements.
 */
final class SqlDetails {

    /** Maximum number of statements and of rows per statement. A failed statement is always recorded. */
    private static final int LIMIT = 20;

    /** The report shows less of a value, so there is no need to keep more of a large column */
    private static final int MAX_COLUMN_LENGTH = 4096;

    private final TestActionDetails.Recording recording;
    private final boolean numbered;

    private int index;
    private int omitted;
    private String statement;

    SqlDetails(TestActionDetails.Recording recording, int statements) {
        this.recording = recording;
        this.numbered = statements > 1;
    }

    /**
     * Starts the next statement. Its text is as written until {@link #resolved(String)} is called.
     */
    void next(String statement) {
        index++;
        this.statement = null;
        resolved(statement);
    }

    /**
     * Sets the text that goes to the database.
     */
    void resolved(String statement) {
        this.statement = statement.trim();
        if (index <= LIMIT) {
            recording.add(statementName(), this.statement);
        }
    }

    void succeeded() {
        if (index > LIMIT) {
            recording.add("statements.omitted", ++omitted);
        }
    }

    void succeeded(List<Map<String, Object>> rows) {
        succeeded();
        if (index > LIMIT || !recording.isEnabled()) {
            return;
        }

        recording.add(name("rowCount"), rows.size());
        if (!TestFlowReporterSettings.isSqlRowsEnabled()) {
            return;
        }

        for (int i = 0; i < Math.min(rows.size(), LIMIT); i++) {
            recording.add(name("rows." + (i + 1)), new Row(rows.get(i), recording.masker()));
        }
        if (rows.size() > LIMIT) {
            recording.add(name("rows.omitted"), rows.size() - LIMIT);
        }
    }

    void failed(Exception e) {
        recording.add(statementName(), statement);
        Throwable cause = NestedExceptionUtils.getMostSpecificCause(e);
        recording.add(name("error"), cause.getMessage() == null ? cause.getClass().getName() : cause.getMessage());
    }

    private String statementName() {
        return numbered ? "statement." + index : "statement";
    }

    private String name(String name) {
        return numbered ? statementName() + "." + name : name;
    }

    /**
     * Writes the columns as JSON object when the recording asks for the text, so a value that can not be written does not
     * fail the test. Columns are masked by their name.
     */
    private record Row(Map<String, Object> columns, ReportMasker masker) {

        @Override
        public String toString() {
            return columns.entrySet().stream()
                    .map(column -> "\"" + ReportText.escapeJson(column.getKey()) + "\": " + text(column.getKey(), column.getValue()))
                    .collect(Collectors.joining(", ", "{ ", " }"));
        }

        private String text(String name, Object value) {
            if (value == null) {
                Object masked = masker.value(name, "");
                return "".equals(masked)
                        ? "null"
                        : "\"" + ReportText.escapeJson(String.valueOf(masked)) + "\"";
            }

            Object masked = masker.value(name, value instanceof byte[] bytes ? bytes.length + " bytes" : value);
            if (masked instanceof Number || masked instanceof Boolean) {
                return masked.toString();
            }

            String text = String.valueOf(masked);
            int end = Math.min(text.length(), MAX_COLUMN_LENGTH);
            if (end < text.length() && end > 0 && Character.isHighSurrogate(text.charAt(end - 1))) {
                end--;
            }
            return "\"" + ReportText.escapeJson(text.substring(0, end)) + "\"";
        }
    }
}
