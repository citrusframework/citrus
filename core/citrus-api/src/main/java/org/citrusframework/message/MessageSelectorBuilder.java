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

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Map.Entry;

import org.citrusframework.context.TestContext;
import org.citrusframework.exceptions.CitrusRuntimeException;

/**
 * Constructs message selectors either from string value or from key value maps. Currently only AND logical combination
 * of multiple expressions is supported.
 */
public class MessageSelectorBuilder {

    /** Selector string */
    private final String selectorString;

    /**
     * Constructor using fields.
     */
    public MessageSelectorBuilder(String selectorString) {
        this.selectorString = selectorString;
    }

    /**
     * Build message selector from string expression or from key value map. Automatically replaces test variables.
     */
    public static String build(String messageSelector, Map<String, Object> messageSelectorMap, TestContext context) {
        if (messageSelector != null && !messageSelector.isEmpty()) {
            return context.replaceDynamicContentInString(messageSelector);
        } else if (messageSelectorMap != null && !messageSelectorMap.isEmpty()) {
            return MessageSelectorBuilder.fromKeyValueMap(
                    context.resolveDynamicValuesInMap(messageSelectorMap)).build();
        }

        return "";
    }

    /**
     * Static builder method using a selector string.
     */
    public static MessageSelectorBuilder withString(String selectorString) {
        return new MessageSelectorBuilder(selectorString);
    }

    /**
     * Static builder method using a key value map.
     */
    public static MessageSelectorBuilder fromKeyValueMap(Map<String, Object> valueMap) {
        var buf = new StringBuilder();

        Iterator<Entry<String, Object>> iter = valueMap.entrySet().iterator();

        if (iter.hasNext()) {
            Entry<String, Object> entry = iter.next();
            String key = entry.getKey();
            String value = entry.getValue().toString();

            buf.append(key).append(" = '").append(value).append("'");
        }

        while (iter.hasNext()) {
        	Entry<String, Object> entry = iter.next();
        	String key = entry.getKey();
            String value = entry.getValue().toString();

            buf.append(" AND ").append(key).append(" = '").append(value).append("'");
        }

        return new MessageSelectorBuilder(buf.toString());
    }

    /**
     * Constructs a key value map from selector string representation.
     */
    public Map<String, String> toKeyValueMap() {
        Map<String, String> valueMap = new HashMap<>();

        if (selectorString.contains(" AND")) {
            for (String chunk : selectorString.split(" AND")) {
                putSelectorChunk(valueMap, chunk);
            }
        } else if (!selectorString.isEmpty()) {
            putSelectorChunk(valueMap, selectorString);
        }

        return valueMap;
    }

    private void putSelectorChunk(Map<String, String> valueMap, String chunk) {
        String[] tokens = escapeEqualsFromXpathNodeTest(chunk).split("=");

        if (tokens.length != 2) {
            throw invalidSelectorException();
        }

        String key = unescapeEqualsFromXpathNodeTest(tokens[0].trim());
        String value = tokens[1].trim();

        if (key.isEmpty() || value.length() < 2 || !value.startsWith("'") || !value.endsWith("'")) {
            throw invalidSelectorException();
        }

        valueMap.put(key, value.substring(1, value.length() - 1));
    }

    private CitrusRuntimeException invalidSelectorException() {
        return new CitrusRuntimeException(String.format(
                "Invalid message selector \"%s\": expected key = 'value' pairs joined with AND, such as citrus_kafka_messageKey = 'ORD-2002' AND event-lookback-window = 'PT1M'",
                selectorString));
    }

    /**
     * Xpath expression can gold equals characters in node tests. We have to escape those first before evaluating the
     * message selector expression, because equals characters do
     */
    private String escapeEqualsFromXpathNodeTest(String selectorExpression) {
        String nodeTestStart = "[";
        String nodeTestEnd = "]";

        // check presence of Xpath node test first
        if (!selectorExpression.contains(nodeTestStart) || !selectorExpression.contains(nodeTestEnd)) {
            return selectorExpression; //no Xpath node test return initial value - nothing to escape
        }

        StringBuilder selectorBuilder = new StringBuilder();
        int nodeTestStartIndex = selectorExpression.indexOf(nodeTestStart);
        int nodeTestEndIndex = selectorExpression.indexOf(nodeTestEnd);
        boolean escape = false;
        for (int i = 0; i < selectorExpression.length(); i++) {

            if (i == nodeTestStartIndex) {
                escape = true;
            }

            if (escape && selectorExpression.charAt(i) == '=') {
                selectorBuilder.append("@equals@");
            } else {
                selectorBuilder.append(selectorExpression.charAt(i));
            }

            if (i == nodeTestEndIndex) {
                nodeTestStartIndex = selectorExpression.indexOf(nodeTestStart);
                nodeTestEndIndex = selectorExpression.indexOf(nodeTestEnd);
                escape = false;
            }
        }

        return selectorBuilder.toString();
    }

    /**
     * Parses expression string and replaces all equals character escapings with initial
     * equals character
     */
    private String unescapeEqualsFromXpathNodeTest(String expression) {
        return expression.replaceAll("@equals@", "=");
    }

    /**
     * Builds the message selector.
     */
    public String build() {
        return selectorString;
    }
}
