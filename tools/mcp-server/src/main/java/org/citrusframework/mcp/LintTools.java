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

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import io.quarkiverse.mcp.server.Tool;
import io.quarkiverse.mcp.server.ToolArg;
import io.quarkiverse.mcp.server.ToolCallException;
import jakarta.enterprise.context.ApplicationScoped;
import org.citrusframework.lint.LintRequest;
import org.citrusframework.lint.LintResult;
import org.citrusframework.lint.LintRunner;

/**
 * MCP Tools for linting Citrus YAML and XML test definitions.
 */
@ApplicationScoped
public class LintTools {

    private static final Path TEST_RESOURCES = Path.of("src/test/resources");

    @Tool(description = "Lint Citrus YAML and XML test files, suites, and templates on disk. " +
            "Checks syntax, schemas, action and function names, variable and endpoint references, and template dependencies. " +
            "Returns structured findings with file, line, column, severity, rule, and message. " +
            "Does not execute tests.")
    public LintResultInfo citrus_lint(
            @ToolArg(required = false, description = "Optional list of YAML or XML test files or directories to lint. " +
                    "Paths may be absolute or relative to baseDir. When omitted or empty, scans <baseDir>/src/test/resources.") List<String> sources,
            @ToolArg(required = false, description = "Base directory for relative source paths, resource roots, and reported file paths. " +
                    "Defaults to the current working directory.") String baseDir,
            @ToolArg(required = false, description = "Optional list of resource root directories used to resolve templates. " +
                    "Relative paths resolve against baseDir.") List<String> resourceRoots,
            @ToolArg(required = false, description = "Optional list of variable names provided by the test harness and allowed without declaration.") List<String> externalVariables,
            @ToolArg(required = false, description = "Optional list of endpoint names or name patterns provided by the test harness and allowed without resolution.") List<String> externalEndpoints,
            @ToolArg(required = false, description = "When true (default), errors make the outcome FINDINGS.") Boolean failOnError,
            @ToolArg(required = false, description = "When true, warnings make the outcome FINDINGS. Defaults to false.") Boolean failOnWarning) {

        try {
            Path base = baseDir(baseDir);
            List<Path> sourcePaths = paths(sources, "Source path must not be blank");
            List<Path> roots = paths(resourceRoots, "Resource root must not be blank");
            LintRequest request = new LintRequest(base, sourcePaths, roots,
                    values(externalVariables), values(externalEndpoints),
                    failOnError == null || failOnError, failOnWarning != null && failOnWarning);
            return toResult(new LintRunner().run(request));
        } catch (ToolCallException e) {
            throw e;
        } catch (Throwable e) {
            throw new ToolCallException("Lint failed: " + e.getMessage(), e);
        }
    }

    @Tool(description = "Lint a Citrus YAML or XML test, suite, or template provided as inline string content. " +
            "Checks syntax, schemas, action and function names, variable and endpoint references, and template dependencies. " +
            "Returns structured findings with file, line, column, severity, rule, and message. " +
            "Does not execute the test.")
    public LintResultInfo citrus_lint_content(
            @ToolArg(description = "The Citrus YAML or XML test, suite, or template content to lint") String content,
            @ToolArg(required = false, description = "Optional file name for the inline content. " +
                    "Must end with .yaml, .yml, or .xml. Defaults to Test.xml for XML content and Test.citrus.yaml for YAML content. " +
                    "Use names such as Order.citrus.template.yaml or Order.citrus.it.yaml for templates or suites.") String fileName,
            @ToolArg(required = false, description = "Optional project base directory. The content is linted as if fileName were stored in its src/test/resources directory. " +
                    "Defaults to the current working directory.") String baseDir,
            @ToolArg(required = false, description = "Optional list of resource root directories used to resolve templates. " +
                    "Relative paths resolve against baseDir. The src/test/resources directory is also included when present.") List<String> resourceRoots,
            @ToolArg(required = false, description = "Optional list of variable names provided by the test harness and allowed without declaration.") List<String> externalVariables,
            @ToolArg(required = false, description = "Optional list of endpoint names or name patterns provided by the test harness and allowed without resolution.") List<String> externalEndpoints,
            @ToolArg(required = false, description = "When true (default), errors make the outcome FINDINGS.") Boolean failOnError,
            @ToolArg(required = false, description = "When true, warnings make the outcome FINDINGS. Defaults to false.") Boolean failOnWarning) {

        if (content == null || content.isBlank()) {
            throw new ToolCallException("Content is required", null);
        }

        try {
            Path relativeFile = inlineFileName(content, fileName);
            // Lint the content as a member of the test resources, so lookups behave as they do for a stored file.
            Path logicalFile = relativeFile.startsWith(TEST_RESOURCES) ? relativeFile : TEST_RESOURCES.resolve(relativeFile);
            LintRequest request = new LintRequest(baseDir(baseDir), List.of(),
                    paths(resourceRoots, "Resource root must not be blank"),
                    values(externalVariables), values(externalEndpoints),
                    failOnError == null || failOnError, failOnWarning != null && failOnWarning);
            LintResultInfo result = toResult(new LintRunner().runInline(request, logicalFile, content));
            // Report the inline content with the name that the caller knows.
            return result.withFile(displayPath(logicalFile), displayPath(relativeFile));
        } catch (ToolCallException e) {
            throw e;
        } catch (Throwable e) {
            throw new ToolCallException("Lint failed: " + e.getMessage(), e);
        }
    }

    private static LintResultInfo toResult(LintResult result) {
        List<Finding> findings = result.diagnostics().stream()
                .map(diagnostic -> new Finding(
                        displayPath(diagnostic.path()),
                        diagnostic.line(),
                        diagnostic.column(),
                        diagnostic.severity().name().toLowerCase(Locale.ROOT),
                        diagnostic.rule().id(),
                        diagnostic.message()))
                .toList();
        return new LintResultInfo(
                result.outcome().name(),
                result.errors(),
                result.warnings(),
                result.yamlFiles(),
                result.xmlFiles(),
                findings);
    }

    private static String displayPath(Path path) {
        var separator = path.getFileSystem().getSeparator();
        return path.toString().replace(separator, "/");
    }

    private static Path baseDir(String baseDir) {
        if (baseDir == null || baseDir.isBlank()) {
            return Path.of("");
        }
        Path base = Path.of(baseDir);
        if (!Files.isDirectory(base)) {
            throw new ToolCallException("Base directory does not exist or is not a directory: " + baseDir, null);
        }
        return base;
    }

    private static List<Path> paths(List<String> values, String blankMessage) {
        if (values == null || values.isEmpty()) {
            return List.of();
        }
        List<Path> result = new ArrayList<>(values.size());
        for (String value : values) {
            if (value == null || value.isBlank()) {
                throw new ToolCallException(blankMessage, null);
            }
            result.add(Path.of(value));
        }
        return result;
    }

    private static List<String> values(List<String> values) {
        if (values == null || values.isEmpty()) {
            return List.of();
        }
        List<String> result = new ArrayList<>(values.size());
        for (String value : values) {
            if (value == null) {
                throw new ToolCallException("External name must not be null", null);
            }
            result.add(value);
        }
        return result;
    }

    private static Path inlineFileName(String content, String fileName) {
        String name = fileName;
        if (name == null || name.isBlank()) {
            String leading = content.stripLeading();
            if (leading.startsWith("\uFEFF")) {
                leading = leading.substring(1).stripLeading();
            }
            name = leading.startsWith("<") ? "Test.xml" : "Test.citrus.yaml";
        }
        Path path = Path.of(name);
        String lower = name.toLowerCase(Locale.ROOT);
        if (path.isAbsolute() || !(lower.endsWith(".yaml") || lower.endsWith(".yml") || lower.endsWith(".xml"))) {
            throw new ToolCallException("File name must be a relative path ending with .yaml, .yml, or .xml", null);
        }
        Path normalized = path.normalize();
        if (normalized.startsWith("..")) {
            throw new ToolCallException("File name must stay inside the lint workspace", null);
        }
        return normalized;
    }

    public record LintResultInfo(
            String outcome,
            int errors,
            int warnings,
            int yamlFiles,
            int xmlFiles,
            List<Finding> findings) {

        private LintResultInfo withFile(String file, String name) {
            return new LintResultInfo(outcome, errors, warnings, yamlFiles, xmlFiles, findings.stream()
                    .map(finding -> finding.file().equals(file) ? new Finding(name, finding.line(), finding.column(),
                            finding.severity(), finding.rule(), finding.message()) : finding)
                    .toList());
        }
    }

    public record Finding(
            String file,
            int line,
            int column,
            String severity,
            String rule,
            String message) {
    }
}
