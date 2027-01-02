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

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;

import static org.assertj.core.api.Assertions.assertThat;

@Isolated("Sets the JVM-wide flow report system properties")
public class TestFlowReportLocationTest {

    private static final String REPORT_DIRECTORY_PROPERTY = "citrus.report.directory";

    private static final String REPORT_ENABLED_PROPERTY = "citrus.test.flow.report.enabled";

    private static final String REPORT_OUTPUT_PROPERTY = "citrus.test.flow.report.output";

    private static final String REPORT_DIRECTORY = Path.of("target", "test-reports", "flow-report-location").toString();

    /** A test name that no file system accepts as a path. */
    private static final String INVALID_TEST_NAME = "Broken\0Name";

    @Test
    public void returnsJsonPathByDefault() {
        withSettings(null, null, () -> assertThat(TestFlowReportLocation.reportPath("MyTest"))
                .contains(Path.of(REPORT_DIRECTORY, "MyTest-flow.json").toAbsolutePath().toString()));
    }

    @Test
    public void returnsYamlPathWhenOnlyYamlIsEnabled() {
        withSettings(null, "yaml", () -> assertThat(TestFlowReportLocation.reportPath("MyTest"))
                .contains(Path.of(REPORT_DIRECTORY, "MyTest-flow.yaml").toAbsolutePath().toString()));
    }

    @Test
    public void returnsJsonPathBeforeYamlPathWhenBothAreEnabled() {
        withSettings(null, "json,yaml", () -> {
            assertThat(TestFlowReportLocation.reportPaths("MyTest")).containsExactly(
                    Path.of(REPORT_DIRECTORY, "MyTest-flow.json").toAbsolutePath().toString(),
                    Path.of(REPORT_DIRECTORY, "MyTest-flow.yaml").toAbsolutePath().toString());
            assertThat(TestFlowReportLocation.reportPath("MyTest"))
                    .contains(Path.of(REPORT_DIRECTORY, "MyTest-flow.json").toAbsolutePath().toString());
        });
    }

    @Test
    public void returnsEmptyWhenReportIsDisabled() {
        withSettings("false", null, () -> {
            assertThat(TestFlowReportLocation.reportPath("MyTest")).isEmpty();
            assertThat(TestFlowReportLocation.reportPaths("MyTest")).isEmpty();
        });
    }

    @Test
    public void returnsSanitizedPathWhenTheRawNameIsInvalid() {
        withSettings(null, null, () -> {
            assertThat(TestFlowReportLocation.reportPaths(INVALID_TEST_NAME)).singleElement()
                    .satisfies(path -> assertThat(path).contains("Broken_Name-").endsWith("-flow.json"));
            assertThat(TestFlowReportLocation.reportPath(INVALID_TEST_NAME)).isPresent();
        });
    }

    @Test
    public void cutsNamesThatAreTooLongForAFile() {
        assertThat(TestFlowReportLocation.toSafeReportName("x".repeat(230))).isEqualTo("x".repeat(230));
        assertThat(TestFlowReportLocation.toSafeReportName("x".repeat(231))).hasSize(230).matches("x{213}-[0-9a-f]{16}");
        assertThat(TestFlowReportLocation.toSafeReportName("x".repeat(232)))
                .isNotEqualTo(TestFlowReportLocation.toSafeReportName("x".repeat(231)));
        assertThat(TestFlowReportLocation.toSafeReportName("x ".repeat(200))).hasSize(230).matches("(x_)+x?-[0-9a-f]{16}");
    }

    @Test
    public void cutsLogFileNamesThatAreTooLong() {
        assertThat(TestFlowReportLocation.limitFileName("x".repeat(251) + ".log")).isEqualTo("x".repeat(251) + ".log");
        assertThat(TestFlowReportLocation.limitFileName("x".repeat(252) + ".log")).hasSize(255).matches("x+-[0-9a-f]{16}\\.log");
    }

    @Test
    public void returnsEmptyWhenNoFormatIsEnabled() {
        withSettings(null, "xml", () -> {
            assertThat(TestFlowReportLocation.reportPath("MyTest")).isEmpty();
            assertThat(TestFlowReportLocation.reportPaths("MyTest")).isEmpty();
        });
    }

    /**
     * Runs the given assertions with the flow report settings of the given values, null clears the property.
     */
    private static void withSettings(String enabled, String output, Runnable assertions) {
        String previousDirectory = System.getProperty(REPORT_DIRECTORY_PROPERTY);
        String previousEnabled = System.getProperty(REPORT_ENABLED_PROPERTY);
        String previousOutput = System.getProperty(REPORT_OUTPUT_PROPERTY);

        try {
            System.setProperty(REPORT_DIRECTORY_PROPERTY, REPORT_DIRECTORY);
            setOrClear(REPORT_ENABLED_PROPERTY, enabled);
            setOrClear(REPORT_OUTPUT_PROPERTY, output);

            assertions.run();
        } finally {
            TestFlowReporterTest.restoreProperty(REPORT_DIRECTORY_PROPERTY, previousDirectory);
            TestFlowReporterTest.restoreProperty(REPORT_ENABLED_PROPERTY, previousEnabled);
            TestFlowReporterTest.restoreProperty(REPORT_OUTPUT_PROPERTY, previousOutput);
        }
    }

    private static void setOrClear(String propertyName, String value) {
        if (value == null) {
            System.clearProperty(propertyName);
        } else {
            System.setProperty(propertyName, value);
        }
    }
}
