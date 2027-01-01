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

package org.citrusframework.base.report;

import java.util.Arrays;

import org.citrusframework.config.CitrusConfigProperties;
import org.citrusframework.config.CitrusConfigProperty;

@CitrusConfigProperties(prefix = "citrus.test.flow.report", description = "Test flow report settings")
public class TestFlowReporterSettings {

    private TestFlowReporterSettings() {
        // prevent instantiation
    }

    /** Reporter related settings */
    @CitrusConfigProperty(description = "Report output data format (json, yaml, or comma-separated)", defaultValue = "json")
    private static final String REPORT_OUTPUT_PROPERTY = "citrus.test.flow.report.output";
    private static final String REPORT_OUTPUT_ENV = "CITRUS_TEST_FLOW_REPORT_OUTPUT";
    private static final String REPORT_OUTPUT_DEFAULT = "json";

    @CitrusConfigProperty(description = "Enable or disable the test flow report", type = "java.lang.Boolean", defaultValue = "true")
    private static final String REPORT_ENABLED_PROPERTY = "citrus.test.flow.report.enabled";
    private static final String REPORT_ENABLED_ENV = "CITRUS_TEST_FLOW_REPORT_ENABLED";
    private static final String REPORT_ENABLED_DEFAULT = Boolean.TRUE.toString();

    @CitrusConfigProperty(description = "Keep flow reports of previous test runs by adding a timestamp suffix to the report file names", type = "java.lang.Boolean", defaultValue = "true")
    private static final String REPORT_HISTORY_PROPERTY = "citrus.test.flow.report.history";
    private static final String REPORT_HISTORY_ENV = "CITRUS_TEST_FLOW_REPORT_HISTORY";
    private static final String REPORT_HISTORY_DEFAULT = Boolean.TRUE.toString();

    @CitrusConfigProperty(description = "Mask secrets in the flow reports in the same way as in the log output", type = "java.lang.Boolean", defaultValue = "true")
    private static final String REPORT_MASK_PROPERTY = "citrus.test.flow.report.mask";
    private static final String REPORT_MASK_ENV = "CITRUS_TEST_FLOW_REPORT_MASK";
    private static final String REPORT_MASK_DEFAULT = Boolean.TRUE.toString();

    @CitrusConfigProperty(description = "Add the result rows of SQL queries to the flow reports", type = "java.lang.Boolean", defaultValue = "true")
    private static final String REPORT_SQL_ROWS_PROPERTY = "citrus.test.flow.report.sql.rows";
    private static final String REPORT_SQL_ROWS_ENV = "CITRUS_TEST_FLOW_REPORT_SQL_ROWS";
    private static final String REPORT_SQL_ROWS_DEFAULT = Boolean.TRUE.toString();

    @CitrusConfigProperty(description = "Add the test variables that a test action sets to the flow reports", type = "java.lang.Boolean", defaultValue = "true")
    private static final String REPORT_VARIABLES_PROPERTY = "citrus.test.flow.report.variables";
    private static final String REPORT_VARIABLES_ENV = "CITRUS_TEST_FLOW_REPORT_VARIABLES";
    private static final String REPORT_VARIABLES_DEFAULT = Boolean.TRUE.toString();

    /**
     * Get the report output data format.
     */
    public static String getReportOutput() {
        return System.getProperty(REPORT_OUTPUT_PROPERTY,  System.getenv(REPORT_OUTPUT_ENV) != null ?
                System.getenv(REPORT_OUTPUT_ENV) : REPORT_OUTPUT_DEFAULT);
    }

    /**
     * Is report output data format equal to json.
     */
    public static boolean isJsonReport() {
        return isReportEnabled("json");
    }

    /**
     * Is report output data format equal to yaml.
     */
    public static boolean isYamlReport() {
        return isReportEnabled("yaml");
    }

    /**
     * Get setting to determine if report of given type (json or yaml) is enabled.
     */
    public static boolean isReportEnabled(String type) {
        if (type.equalsIgnoreCase(getReportOutput())) {
            return true;
        }

        if (getReportOutput().contains(",")) {
            return Arrays.stream(getReportOutput().split(",")).anyMatch(s -> s.trim().equals(type));
        }

        return false;
    }

    /**
     * Get setting to determine if report is enabled.
     */
    public static boolean isReportEnabled() {
        return Boolean.parseBoolean(System.getProperty(REPORT_ENABLED_PROPERTY,  System.getenv(REPORT_ENABLED_ENV) != null ?
                System.getenv(REPORT_ENABLED_ENV) : REPORT_ENABLED_DEFAULT));
    }

    /**
     * Get setting to determine if flow reports of previous test runs are preserved.
     */
    public static boolean isHistoryEnabled() {
        return Boolean.parseBoolean(System.getProperty(REPORT_HISTORY_PROPERTY,  System.getenv(REPORT_HISTORY_ENV) != null ?
                System.getenv(REPORT_HISTORY_ENV) : REPORT_HISTORY_DEFAULT));
    }

    /**
     * Get setting to determine if secrets in the flow reports are masked.
     */
    public static boolean isMaskEnabled() {
        return Boolean.parseBoolean(System.getProperty(REPORT_MASK_PROPERTY,  System.getenv(REPORT_MASK_ENV) != null ?
                System.getenv(REPORT_MASK_ENV) : REPORT_MASK_DEFAULT));
    }

    /**
     * Get setting to determine if the flow reports show the result rows of SQL queries.
     */
    public static boolean isSqlRowsEnabled() {
        return Boolean.parseBoolean(System.getProperty(REPORT_SQL_ROWS_PROPERTY,  System.getenv(REPORT_SQL_ROWS_ENV) != null ?
                System.getenv(REPORT_SQL_ROWS_ENV) : REPORT_SQL_ROWS_DEFAULT));
    }

    /**
     * Get setting to determine if the flow reports show the test variables that a test action sets.
     */
    public static boolean isVariablesEnabled() {
        return Boolean.parseBoolean(System.getProperty(REPORT_VARIABLES_PROPERTY,  System.getenv(REPORT_VARIABLES_ENV) != null ?
                System.getenv(REPORT_VARIABLES_ENV) : REPORT_VARIABLES_DEFAULT));
    }
}
