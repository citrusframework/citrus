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

package org.citrusframework.report;

/**
 * Text helpers for the free text fields of the test flow report, such as message payloads, errors and log output.
 * The shared JSON and YAML string builders write such values as they are: they do not escape control characters
 * in JSON and they do not indent the continuation lines of a YAML block value.
 */
public final class ReportText {

    private ReportText() {
    }

    /**
     * Escapes a value so that it can be written inside a JSON string.
     * Escapes the backslash, the double quote and every control character (U+0000 to U+001F).
     * @param value the value to escape
     * @return the escaped value
     */
    public static String escapeJson(String value) {
        var builder = new StringBuilder(value.length());

        for (int i = 0; i < value.length(); i++) {
            char current = value.charAt(i);

            if (current == '\\') {
                builder.append("\\\\");
            } else if (current == '"') {
                builder.append("\\\"");
            } else if (current == '\n') {
                builder.append("\\n");
            } else if (current == '\r') {
                builder.append("\\r");
            } else if (current == '\t') {
                builder.append("\\t");
            } else if (current < 0x20) {
                builder.append("\\u%04x".formatted((int) current));
            } else {
                builder.append(current);
            }
        }

        return builder.toString();
    }

    /**
     * Prepares a value for a YAML block scalar.
     * The block style writers indent the first line of a value by two spaces. This method indents every continuation
     * line by the same two spaces, so all lines of the value share the indentation level of the block.
     * @param value the value to write as block
     * @return the value with indented continuation lines
     */
    public static String yamlBlock(String value) {
        return value.replace("\n", "\n  ");
    }
}
