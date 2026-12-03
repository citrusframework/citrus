/*
 * Copyright 2016 Atlassian Pty Ltd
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
 *
 * Derived from com.atlassian.oai:openapi-request-validator-core 3.0.0
 * (https://github.com/atlassian/openapi-request-validator).
 * Modified by the Citrus project:
 * - moved from package com.atlassian.oai.validator to org.citrusframework.openapi.validator
 */
package org.citrusframework.openapi.validator.util;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.ArrayList;

public class ValidationReportUtils {
    private ValidationReportUtils() {
    }

    /**
     * Walk a JSON object representing a report and replace all instances of the search string
     * in schema pointers or report paths with the given replacement value. This mutates the provided report.
     *
     * @param reportInput A JsonNode representing a validation report from, to be rewritten in place
     * @param searchRegex A valid regular expression to find in the report
     * @param replaceString The target string by which instances of the given pattern will be replaced
     */
    public static void replaceReportOutput(
            final JsonNode reportInput,
            final String searchRegex,
            final String replaceString
    ) {
        if (reportInput.isArray()) {
            reportInput.forEach(it -> {
                replaceReportOutput(it, searchRegex, replaceString);
            });
            return;
        }
        if (!reportInput.isObject()) {
            return;
        }
        if (reportInput.has("reports")) {
            if (reportInput.get("reports").isObject()) {
                final ObjectNode reportsAsJson = (ObjectNode) reportInput.get("reports");

                final ArrayList<String> propertiesToModify = new ArrayList<>();
                reportsAsJson.fields().forEachRemaining(it -> {
                    final String reportFieldName = it.getKey();
                    final JsonNode reportValue = it.getValue();
                    replaceReportOutput(reportValue, searchRegex, replaceString);

                    if (reportFieldName.contains(searchRegex)) {
                        propertiesToModify.add(reportFieldName);
                    }

                });

                propertiesToModify.forEach(reportFieldName -> {
                    final String replacementFieldName = reportFieldName.replaceAll(searchRegex, replaceString);
                    if (!reportsAsJson.has(replacementFieldName)) {
                        reportsAsJson.set(replacementFieldName, reportsAsJson.get(reportFieldName));
                        reportsAsJson.remove(reportFieldName);
                    }
                });
            }
        }
        if (reportInput.has("schema")) {
            if (reportInput.get("schema").isObject()) {
                final ObjectNode schemaObject = (ObjectNode) reportInput.get("schema");
                if (schemaObject.has("pointer")) {
                    schemaObject.put("pointer", schemaObject.get("pointer").textValue().replaceAll(searchRegex, replaceString));
                }
            }
        }
    }

}
