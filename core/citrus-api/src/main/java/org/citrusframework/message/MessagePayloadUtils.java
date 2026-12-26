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

package org.citrusframework.message;

import org.citrusframework.CitrusSettings;
import org.citrusframework.util.IsJsonPredicate;
import org.citrusframework.util.IsXmlPredicate;
import org.citrusframework.util.IsYamlPredicate;

public class MessagePayloadUtils {

    private static final boolean prettyPrint = CitrusSettings.isPrettyPrintEnabled();

    /**
     * Prevent instantiation of utility class.
     */
    private MessagePayloadUtils() {
    }

    /**
     * Pretty print given message payload. Supports XML payloads.
     * @param payload
     * @return
     */
    public static String prettyPrint(String payload) {
        if (!prettyPrint) {
            return payload;
        }

        if (isXml(payload)) {
            return prettyPrintXml(payload);
        }

        if (isJson(payload)) {
            return prettyPrintJson(payload);
        }

        return payload;
    }

    /**
     * Checks if given message payload is of XML nature.
     * @param payload
     * @return
     */
    public static boolean isXml(String payload) {
        return IsXmlPredicate.getInstance().test(payload);
    }

    /**
     * Check if given message payload is of Json nature.
     * @param payload
     * @return
     */
    public static boolean isJson(String payload) {
        return IsJsonPredicate.getInstance().test(payload);
    }

    /**
     * Check if given message payload is of YAML nature.
     * @param payload
     * @return
     */
    public static boolean isYaml(String payload) {
        return IsYamlPredicate.getInstance().test(payload);
    }

    /**
     * Pretty print given XML payload.
     * @param payload
     * @return
     */
    public static String prettyPrintXml(String payload) {
        boolean singleLine = true;
        int indentNum = 2;
        int indent = 0;

        String s = payload.trim();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char currentChar = s.charAt(i);

            if (currentChar == '<') {
                char nextChar = s.charAt(i + 1);
                if (nextChar == '/') {
                    indent -= indentNum;
                }
                if (!singleLine) {
                    sb.repeat(" ", Math.max(0, indent));
                }
                if (nextChar != '?' && nextChar != '!' && nextChar != '/') {
                    indent += indentNum;
                }
                singleLine = false;
            }
            sb.append(currentChar);
            if (currentChar == '>') {
                if (s.charAt(i - 1) == '/') {
                    indent -= indentNum;
                    sb.append(System.lineSeparator());
                } else {
                    int nextStartElementPos = s.indexOf('<', i);
                    if (nextStartElementPos > i + 1) {
                        String textBetweenElements = s.substring(i + 1, nextStartElementPos);

                        if (textBetweenElements.replaceAll("\\s", "").isEmpty()) {
                            sb.append(System.lineSeparator());
                        } else {
                            sb.append(textBetweenElements.trim());
                            singleLine = true;
                        }
                        i = nextStartElementPos - 1;
                    } else {
                        sb.append(System.lineSeparator());
                    }
                }
            }
        }
        return sb.toString();
    }

    /**
     * Pretty print given Json payload.
     * @param payload
     * @return
     */
    public static String prettyPrintJson(String payload) {
        if (payload == null) {
            return "{}";
        }

        if ("{}".equals(payload.trim()) || "[]".equals(payload.trim())) {
            return payload.trim();
        }

        if (payload.trim().startsWith("[") && payload.trim().endsWith("]") && !payload.contains("\"")) {
            // Array of numbers e.g. bytes array - do not pretty print
            return payload.trim();
        }

        int indentNum = 2;
        int indent = 0;
        boolean inQuote = false;
        boolean escaped = false;
        boolean isKey = true;

        String s = payload.trim();
        StringBuilder sb = new StringBuilder();
        char previousChar = 0;
        for (char currentChar : s.toCharArray()) {
            switch (currentChar) {
                case '"':
                    if (!inQuote && isKey) {
                        sb.repeat(" ", Math.max(0, indent));
                    }
                    if (!escaped) {
                        inQuote = !inQuote;
                    }
                    sb.append(currentChar);
                    break;
                case ':':
                    if (inQuote) {
                        sb.append(currentChar);
                    } else {
                        isKey = false;
                        sb.append(currentChar).append(" ");
                    }
                    break;
                case ' ':
                    if (inQuote) {
                        sb.append(currentChar);
                    }
                    break;
                case '{':
                case '[':
                    if (inQuote) {
                        sb.append(currentChar);
                    } else {
                        if (isKey) {
                            sb.repeat(" ", Math.max(0, indent));
                        } else {
                            isKey = true;
                        }
                        sb.append(currentChar);
                        sb.append(System.lineSeparator());
                        indent += indentNum;
                    }
                    break;
                case '}':
                case ']':
                    if (!inQuote) {
                        if (previousChar == '"' || Character.isDigit(previousChar)) {
                            isKey = true;
                            sb.append(System.lineSeparator());
                        } else if (previousChar == '}' || previousChar == ']') {
                            sb.append(System.lineSeparator());
                        }

                        indent -= indentNum;
                        sb.repeat(" ", Math.max(0, indent));
                    }
                    sb.append(currentChar);
                    break;
                case ',':
                    sb.append(currentChar);
                    if (!inQuote) {
                        isKey = true;
                        sb.append(System.lineSeparator());
                    }
                    break;
                case '\r':
                case '\n':
                    break;
                default:
                    if (inQuote || !System.lineSeparator().equals(String.valueOf(currentChar))) {
                        sb.append(currentChar);
                    }
            }
            if (inQuote || (!System.lineSeparator().equals(String.valueOf(currentChar)) && !(currentChar == ' '))) {
                previousChar = currentChar;
            }
            // A backslash inside a string escapes the next character, unless the backslash is escaped itself
            escaped = inQuote && currentChar == '\\' && !escaped;
        }
        return sb.toString();
    }

    public static String sizeInfo(Message message) {
        String sizeInfo;
        if (message.getHeader("Content-Length") != null) {
            sizeInfo = message.getHeader("Content-Length") + " bytes";
        } else if (message.getPayload() != null) {
            try {
                byte[] bytes = message.getPayload(byte[].class);
                sizeInfo = bytes.length + " bytes";
            } catch (Exception e) {
                sizeInfo = "-1 bytes";
            }
        } else {
            sizeInfo = "empty";
        }

        return sizeInfo;
    }
}
