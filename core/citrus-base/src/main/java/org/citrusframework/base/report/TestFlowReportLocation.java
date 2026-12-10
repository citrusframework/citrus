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

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.citrusframework.report.TestReporterSettings;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Location of the flow report of a test. The reporter prints it when a test fails and the test case attaches it to
 * the failure, so the console and the failure of a test always name the same file.
 */
public final class TestFlowReportLocation {

    private static final Logger logger = LoggerFactory.getLogger(TestFlowReportLocation.class);

    /** Prefix of the line that names a flow report on the console and in the failure of a test. */
    public static final String MESSAGE_PREFIX = "Flow report: ";

    private TestFlowReportLocation() {
        // prevent instantiation
    }

    /**
     * Absolute paths of the flow reports of the given test, one per enabled output format, json before yaml.
     * The paths carry no history timestamp: they name the report files that the reporter always writes.
     * Never throws: a name or directory that the file system rejects leaves the test without a location.
     * @return the paths, empty when the flow report is disabled, when no output format is enabled or when the paths cannot be determined
     */
    public static List<String> reportPaths(String testName) {
        return reportPaths(testName, TestReporterSettings.getReportDirectory());
    }

    /**
     * Absolute paths in the effective directory of the registered reporter.
     */
    public static List<String> reportPaths(String testName, String reportDirectory) {
        try {
            if (!TestFlowReporterSettings.isReportEnabled()) {
                return List.of();
            }

            List<String> paths = new ArrayList<>(2);
            if (TestFlowReporterSettings.isJsonReport()) {
                paths.add(reportPath(testName, "json", reportDirectory));
            }
            if (TestFlowReporterSettings.isYamlReport()) {
                paths.add(reportPath(testName, "yaml", reportDirectory));
            }

            return List.copyOf(paths);
        } catch (RuntimeException e) {
            // the location must never change the outcome of a test
            logger.warn("Unable to determine the flow report location of test '{}'", testName, e);
            return List.of();
        }
    }

    /**
     * Absolute path of the flow report of the given test for the first enabled output format, json before yaml.
     * @return the path, empty when the flow report is disabled or when no output format is enabled
     */
    public static Optional<String> reportPath(String testName) {
        return reportPaths(testName).stream().findFirst();
    }

    /**
     * Absolute path in the effective directory of the registered reporter.
     */
    public static Optional<String> reportPath(String testName, String reportDirectory) {
        return reportPaths(testName, reportDirectory).stream().findFirst();
    }

    /**
     * The line that names the given flow report on the console and in the failure of a test.
     */
    public static String message(String path) {
        return MESSAGE_PREFIX + path;
    }

    /**
     * Filesystem-safe report name. Lossy sanitization adds a deterministic fingerprint of the raw test name,
     * so distinct raw names cannot collide and the location is predictable before report generation.
     */
    static String toSafeReportName(String name) {
        if (name == null) {
            return "";
        }

        String safeName = name.replaceAll("[^A-Za-z0-9._-]", "_");
        if (safeName.equals(name)) {
            return safeName;
        }

        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(name.getBytes(StandardCharsets.UTF_8));
            return safeName + "-" + HexFormat.of().formatHex(digest, 0, 8);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    private static String reportPath(String testName, String format, String reportDirectory) {
        return Path.of(reportDirectory, "%s-flow.%s".formatted(toSafeReportName(testName), format))
                .toAbsolutePath()
                .toString();
    }
}
