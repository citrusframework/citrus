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

package org.citrusframework.mvn.plugin;

import java.io.File;
import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.citrusframework.lint.LintRequest;
import org.citrusframework.lint.LintResult;
import org.citrusframework.lint.LintRunner;
import org.citrusframework.lint.report.Results;
import org.citrusframework.lint.report.TextReport;

/** Validate Citrus YAML and XML tests without running them. */
@Mojo(name = "lint", defaultPhase = LifecyclePhase.TEST_COMPILE)
public class LintMojo extends AbstractMojo {
    @Parameter(defaultValue = "${project.basedir}", readonly = true, required = true)
    File basedir;

    /** Files or directories to analyze. Defaults to src/test/resources. */
    @Parameter
    List<String> sources = List.of();

    /** Discover all src/test/resources directories under this root instead of specifying sources. */
    @Parameter
    File testSourceTree;

    /** Exact paths relative to the analysis root to omit from directory discovery. */
    @Parameter
    File excludesFile;

    /** Source-specific variable and named template inputs provided by the test harness. */
    @Parameter
    File bindingsFile;

    /** Known error lines from a previous lint report. Unmatched entries fail the build. */
    @Parameter
    File baselineFile;

    /** Additional local directories for template resolution. */
    @Parameter
    List<String> resourceRoots = List.of();

    /** Variables supplied at runtime. */
    @Parameter
    List<String> externalVariables = List.of();

    /** Endpoint names supplied at runtime. */
    @Parameter
    List<String> externalEndpoints = List.of();

    @Parameter(property = "citrus.plugin.skip", defaultValue = "false")
    boolean pluginSkip;

    @Parameter(property = "citrus.lint.skip", defaultValue = "false")
    boolean lintSkip;

    @Parameter(property = "citrus.lint.failOnError", defaultValue = "true")
    boolean failOnError = true;

    @Parameter(property = "citrus.lint.failOnWarning", defaultValue = "false")
    boolean failOnWarning;

    @Override
    public void execute() throws MojoFailureException, MojoExecutionException {
        if (pluginSkip || lintSkip) {
            return;
        }

        LintResult result;
        try {
            Path base = (testSourceTree == null ? basedir : testSourceTree).toPath().toRealPath();
            var inputs = testSourceTree == null ? sources.stream().map(Path::of).toList() : discover(base);
            var request = new LintRequest(base, inputs,
                    resourceRoots.stream().map(Path::of).toList(), externalVariables, externalEndpoints,
                    failOnError, failOnWarning, bindings(base));
            result = new LintRunner().run(request, exclusions(base));
            if (baselineFile != null && result.outcome() != LintResult.Outcome.INCOMPLETE) {
                result = compare(request, result);
            }
        } catch (IOException | InvalidPathException e) {
            throw new MojoExecutionException("Invalid Citrus lint input: " + e.getMessage(), e);
        }

        for (var line : TextReport.lines(result)) {
            switch (line.level()) {
                case INFO -> getLog().info(line.text());
                case WARN -> getLog().warn(line.text());
                case ERROR -> getLog().error(line.text());
            }
        }
        switch (result.outcome()) {
            case FINDINGS -> throw new MojoFailureException("Citrus lint found issues");
            case INCOMPLETE -> throw new MojoExecutionException("Citrus lint could not complete");
            case PASS -> { }
        }
    }

    private List<Path> discover(Path base) throws IOException {
        if (!sources.isEmpty()) {
            throw new IOException("Use either sources or testSourceTree");
        }
        var directories = new ArrayList<Path>();
        Files.walkFileTree(base, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attributes) {
                String name = dir.getFileName().toString();
                if (!dir.equals(base) && (name.startsWith(".") || name.equals("target"))) {
                    return FileVisitResult.SKIP_SUBTREE;
                }
                if (dir.endsWith("src/test/resources")) {
                    directories.add(dir);
                    return FileVisitResult.SKIP_SUBTREE;
                }
                return FileVisitResult.CONTINUE;
            }
        });
        if (directories.isEmpty()) {
            throw new IOException("No test resource directories under " + base);
        }
        getLog().info("Scanning " + directories.size() + " test resource directories");
        return directories.stream().sorted().toList();
    }

    private Map<Path, LintRequest.Bindings> bindings(Path base) throws IOException {
        var inputs = new LinkedHashMap<Path, LintRequest.Bindings>();
        if (bindingsFile == null) {
            return inputs;
        }
        for (String entry : entries(bindingsFile)) {
            String[] fields = entry.strip().split("\\s+");
            Path source = base.resolve(fields[0]).toRealPath();
            if (fields.length < 2 || !source.startsWith(base) || !Files.isRegularFile(source) || inputs.containsKey(source)) {
                throw new IOException("Invalid or duplicate lint binding source: " + fields[0]);
            }
            var variables = new LinkedHashSet<String>();
            var templates = new LinkedHashSet<String>();
            for (int i = 1; i < fields.length; i++) {
                String[] binding = fields[i].split(":", 2);
                var names = switch (binding[0]) {
                    case "variable" -> variables;
                    case "template" -> templates;
                    default -> throw new IOException("Unknown lint binding: " + fields[i]);
                };
                if (binding.length != 2 || binding[1].isBlank() || !names.add(binding[1])) {
                    throw new IOException("Invalid or duplicate lint binding: " + fields[i]);
                }
            }
            inputs.put(source, new LintRequest.Bindings(variables, templates));
        }
        return inputs;
    }

    private Set<Path> exclusions(Path base) throws IOException {
        var paths = new LinkedHashSet<Path>();
        if (excludesFile != null) {
            for (String entry : entries(excludesFile)) {
                Path file = base.resolve(entry).toRealPath();
                if (!file.startsWith(base) || !Files.isRegularFile(file) || !paths.add(file)) {
                    throw new IOException("Invalid or duplicate lint exclusion: " + entry);
                }
            }
            getLog().info("Excluding " + paths.size() + " files from discovery");
        }
        return paths;
    }

    private static Set<String> entries(File file) throws IOException {
        var entries = new LinkedHashSet<String>();
        for (String line : Files.readAllLines(file.toPath())) {
            if (!line.isBlank() && !line.stripLeading().startsWith("#") && !entries.add(line)) {
                throw new IOException("Duplicate entry in " + file + ": " + line);
            }
        }
        return entries;
    }

    private LintResult compare(LintRequest request, LintResult result) throws IOException, MojoFailureException {
        var known = entries(baselineFile);
        int count = known.size();
        var remaining = result.diagnostics().stream()
                .filter(issue -> !known.remove(TextReport.diagnostic(issue).text()))
                .toList();
        if (!known.isEmpty()) {
            known.forEach(line -> getLog().error("Stale lint baseline entry: " + line));
            throw new MojoFailureException("Update the Citrus lint baseline");
        }
        getLog().info("Matched " + count + " known findings in " + baselineFile.getName());
        return Results.finish(request, result.yamlFiles(), result.xmlFiles(), remaining);
    }
}
