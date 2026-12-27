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

package org.citrusframework.mcp;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import io.quarkiverse.mcp.server.ToolCallException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LintToolsTest {

    private final LintTools lintTools = new LintTools();

    private static final String VALID_YAML = """
            name: hello
            description: Say hello

            actions:
              - echo:
                  message: Hello Citrus
            """;

    private static final String UNDEFINED_VARIABLE_YAML = """
            name: order
            description: Report an order after processing

            actions:
              - echo:
                  message: Starting order processing

              - echo:
                  message: Processing complete

              - echo:
                  message:   ${orderNumber}
            """;

    private static final String UNRESOLVED_ENDPOINT_XML = """
            <test name="payment">
              <description>Wait for a payment confirmation</description>

              <actions>
                <echo>
                  <message>Starting checkout</message>
                </echo>

                <echo>
                  <message>Preparing payment</message>
                </echo>

                <echo>
                  <message>Submitting payment</message>
                </echo>

                <echo>
                  <message>Waiting for confirmation</message>
                </echo>

                <receive
                  timeout="5000"
                  endpoint=
                   "paymentEndpoint"/>
              </actions>
            </test>
            """;

    @Test
    void shouldLintValidInlineYamlContent() {
        LintTools.LintResultInfo result = lintTools.citrus_lint_content(
                VALID_YAML, "HelloTest.citrus.yaml", null, null, null, null, null, null);

        assertThat(result.outcome()).isEqualTo("PASS");
        assertThat(result.errors()).isZero();
        assertThat(result.warnings()).isZero();
        assertThat(result.yamlFiles()).isEqualTo(1);
        assertThat(result.xmlFiles()).isZero();
        assertThat(result.findings()).isEmpty();
    }

    @Test
    void shouldReportStructuredFindingsForInlineYamlContent() {
        LintTools.LintResultInfo result = lintTools.citrus_lint_content(
                UNDEFINED_VARIABLE_YAML, "OrderTest.citrus.yaml", null, null, null, null, null, null);

        assertThat(result.outcome()).isEqualTo("FINDINGS");
        assertThat(result.errors()).isEqualTo(1);
        assertThat(result.findings()).singleElement().satisfies(finding -> {
            assertThat(finding.file()).isEqualTo("OrderTest.citrus.yaml");
            assertThat(finding.line()).isEqualTo(12);
            assertThat(finding.column()).isEqualTo(18);
            assertThat(finding.severity()).isEqualTo("error");
            assertThat(finding.rule()).isEqualTo("variable-undefined");
            assertThat(finding.message()).contains("orderNumber");
        });
    }

    @Test
    void shouldInferXmlFileNameForInlineContent() {
        LintTools.LintResultInfo result = lintTools.citrus_lint_content(
                UNRESOLVED_ENDPOINT_XML, null, null, null, null, null, null, null);

        assertThat(result.outcome()).isEqualTo("FINDINGS");
        assertThat(result.yamlFiles()).isZero();
        assertThat(result.xmlFiles()).isEqualTo(1);
        assertThat(result.findings()).singleElement().satisfies(finding -> {
            assertThat(finding.file()).isEqualTo("Test.xml");
            assertThat(finding.line()).isEqualTo(24);
            assertThat(finding.column()).isEqualTo(9);
            assertThat(finding.severity()).isEqualTo("error");
            assertThat(finding.rule()).isEqualTo("endpoint-unresolved");
            assertThat(finding.message()).contains("paymentEndpoint");
        });
    }

    @Test
    void shouldAllowExternalVariablesAndEndpointsForInlineContent() {
        LintTools.LintResultInfo result = lintTools.citrus_lint_content(
                UNDEFINED_VARIABLE_YAML, "OrderTest.citrus.yaml", null, null,
                List.of("orderNumber"), null, null, null);

        assertThat(result.outcome()).isEqualTo("PASS");
        assertThat(result.findings()).isEmpty();

        LintTools.LintResultInfo endpointResult = lintTools.citrus_lint_content(
                UNRESOLVED_ENDPOINT_XML, null, null, null, null, List.of("paymentEndpoint"), null, null);

        assertThat(endpointResult.outcome()).isEqualTo("PASS");
        assertThat(endpointResult.findings()).isEmpty();
    }

    @Test
    void shouldLintFilesAndDirectoriesOnDisk(@TempDir Path project) throws IOException {
        Path resources = project.resolve("src/test/resources");
        Files.createDirectories(resources);
        Files.writeString(resources.resolve("HelloTest.citrus.yaml"), VALID_YAML, StandardCharsets.UTF_8);

        LintTools.LintResultInfo defaultResult = lintTools.citrus_lint(
                null, project.toString(), null, null, null, null, null);

        assertThat(defaultResult.outcome()).isEqualTo("PASS");
        assertThat(defaultResult.yamlFiles()).isEqualTo(1);

        LintTools.LintResultInfo explicitResult = lintTools.citrus_lint(
                List.of("src/test/resources/HelloTest.citrus.yaml"), project.toString(),
                null, null, null, null, null);

        assertThat(explicitResult.outcome()).isEqualTo("PASS");
        assertThat(explicitResult.yamlFiles()).isEqualTo(1);
    }

    @Test
    void shouldReportRelativeFileForDiskSources(@TempDir Path project) throws IOException {
        Files.writeString(project.resolve("OrderTest.citrus.yaml"), UNDEFINED_VARIABLE_YAML, StandardCharsets.UTF_8);

        LintTools.LintResultInfo result = lintTools.citrus_lint(
                List.of("OrderTest.citrus.yaml"), project.toString(), null, null, null, null, null);

        assertThat(result.outcome()).isEqualTo("FINDINGS");
        assertThat(result.findings()).singleElement()
                .extracting(LintTools.Finding::file)
                .isEqualTo("OrderTest.citrus.yaml");
    }

    @Test
    void shouldResolveTemplatesFromProjectResourcesForInlineContent(@TempDir Path project) throws IOException {
        Path templates = project.resolve("src/test/resources/templates");
        Files.createDirectories(templates);
        Files.writeString(templates.resolve("item.citrus.template.yaml"),
                "name: item\nactions:\n  - echo:\n      message: Hello\n", StandardCharsets.UTF_8);

        String caller = """
                name: caller
                actions:
                  - apply-template: {file: templates/item.citrus.template.yaml}
                """;

        LintTools.LintResultInfo result = lintTools.citrus_lint_content(
                caller, "CallerTest.citrus.yaml", project.toString(), null, null, null, null, null);

        assertThat(result.outcome()).isEqualTo("PASS");
        assertThat(result.findings()).isEmpty();
    }

    @Test
    void shouldRespectFailOnErrorThreshold() {
        LintTools.LintResultInfo result = lintTools.citrus_lint_content(
                UNDEFINED_VARIABLE_YAML, "OrderTest.citrus.yaml", null, null, null, null, false, null);

        assertThat(result.outcome()).isEqualTo("PASS");
        assertThat(result.errors()).isEqualTo(1);
        assertThat(result.findings()).hasSize(1);
    }

    @Test
    void shouldReportOperationalFindingForMissingSource(@TempDir Path project) {
        LintTools.LintResultInfo result = lintTools.citrus_lint(
                List.of("missing.yaml"), project.toString(), null, null, null, null, null);

        assertThat(result.outcome()).isEqualTo("INCOMPLETE");
        assertThat(result.errors()).isZero();
        assertThat(result.warnings()).isZero();
        assertThat(result.findings()).singleElement().satisfies(finding -> {
            assertThat(finding.severity()).isEqualTo("operational");
            assertThat(finding.rule()).isEqualTo("lint-input");
        });
    }

    @Test
    void shouldRejectBlankInputsAndInvalidFileNames() {
        assertThatThrownBy(() -> lintTools.citrus_lint_content(
                " ", null, null, null, null, null, null, null))
                .isInstanceOf(ToolCallException.class)
                .hasMessage("Content is required");

        assertThatThrownBy(() -> lintTools.citrus_lint_content(
                "name: hello\n", "test.txt", null, null, null, null, null, null))
                .isInstanceOf(ToolCallException.class)
                .hasMessageContaining("File name must be a relative path");

        assertThatThrownBy(() -> lintTools.citrus_lint_content(
                "name: hello\n", "../test.yaml", null, null, null, null, null, null))
                .isInstanceOf(ToolCallException.class)
                .hasMessageContaining("lint workspace");

        assertThatThrownBy(() -> lintTools.citrus_lint(
                List.of(" "), null, null, null, null, null, null))
                .isInstanceOf(ToolCallException.class)
                .hasMessage("Source path must not be blank");
    }
}
