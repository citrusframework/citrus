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

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.citrusframework.report.TestReporterSettings;

/**
 * Location of the flow report of a test. The reporter prints it when a test fails and the test case attaches it to
 * the failure, so the console and the failure of a test always name the same file.
 */
public final class TestFlowReportLocation {

    /** Prefix of the line that names a flow report on the console and in the failure of a test. */
    public static final String MESSAGE_PREFIX = "Flow report: ";

    private TestFlowReportLocation() {
        // prevent instantiation
    }

    /**
     * Absolute paths of the flow reports of the given test, one per enabled output format, json before yaml.
     * The paths carry no history timestamp: they name the report files that the reporter always writes.
     * @return the paths, empty when the flow report is disabled or when no output format is enabled
     */
    public static List<String> reportPaths(String testName) {
        if (!TestFlowReporterSettings.isReportEnabled()) {
            return List.of();
        }

        List<String> paths = new ArrayList<>(2);
        if (TestFlowReporterSettings.isJsonReport()) {
            paths.add(reportPath(testName, "json"));
        }
        if (TestFlowReporterSettings.isYamlReport()) {
            paths.add(reportPath(testName, "yaml"));
        }

        return List.copyOf(paths);
    }

    /**
     * Absolute path of the flow report of the given test for the first enabled output format, json before yaml.
     * @return the path, empty when the flow report is disabled or when no output format is enabled
     */
    public static Optional<String> reportPath(String testName) {
        return reportPaths(testName).stream().findFirst();
    }

    /**
     * The line that names the given flow report on the console and in the failure of a test.
     */
    public static String message(String path) {
        return MESSAGE_PREFIX + path;
    }

    private static String reportPath(String testName, String format) {
        return Path.of(TestReporterSettings.getReportDirectory(), "%s-flow.%s".formatted(testName, format))
                .toAbsolutePath()
                .toString();
    }
}
