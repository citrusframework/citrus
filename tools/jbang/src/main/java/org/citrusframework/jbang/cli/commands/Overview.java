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

package org.citrusframework.jbang.cli.commands;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.aesh.command.CommandDefinition;
import org.aesh.command.CommandResult;
import org.aesh.command.invocation.CommandInvocation;
import org.aesh.command.option.Arguments;
import org.aesh.command.option.Option;
import org.aesh.command.option.ParentCommand;
import org.citrusframework.jbang.cli.CitrusJBangMain;
import org.citrusframework.jbang.cli.overview.OverviewRenderer;
import org.citrusframework.jbang.cli.overview.TestSuiteOverview;
import org.citrusframework.jbang.cli.overview.TestSuiteScanner;

/**
 * Scans Citrus test sources and summarizes the test suite.
 */
@CommandDefinition(name = "overview", description = "Summarize Citrus test suite files, endpoints, validations and dependencies", generateHelp = true)
public class Overview extends CitrusCommand {

    private static final Set<String> SUPPORTED_FORMATS = Set.of("table", "json", "markdown");

    @Option(name = "json", description = "Print overview as JSON", hasValue = false, defaultValue = "false")
    boolean json;

    @Option(name = "markdown", description = "Print overview as Markdown", hasValue = false, defaultValue = "false")
    boolean markdown;

    @Option(name = "format", defaultValue = "table", description = "Output format: table (default), json or markdown")
    String format = "table";

    @Option(name = "recursive", defaultValue = "true", optionalValue = true, fallbackValue = "true",
            description = "Scan subdirectories (default: true)")
    String recursive = "true";

    @Arguments(description = "Directory or test file to scan (default: current directory)", paramLabel = "<directory>")
    List<String> paths;

    @ParentCommand
    CitrusJBangMain parent;

    public Overview() {
        super(null);
    }

    public Overview(CitrusJBangMain main) {
        super(main);
    }

    @Override
    public CitrusJBangMain getMain() {
        if (super.getMain() == null) {
            setMain(parent);
        }
        return super.getMain();
    }

    @Override
    public CommandResult execute(CommandInvocation invocation) {
        try {
            return result(overview());
        } catch (Exception e) {
            printer().println("Error: " + e.getMessage());
            return CommandResult.FAILURE;
        }
    }

    private boolean isBoolean(String token) {
        return "true".equalsIgnoreCase(token) || "false".equalsIgnoreCase(token);
    }

    int overview() throws Exception {
        String selectedFormat = json ? "json" : markdown ? "markdown"
                : format == null ? "table" : format.trim().toLowerCase(Locale.ROOT);

        if (!SUPPORTED_FORMATS.contains(selectedFormat)) {
            throw new IllegalArgumentException(
                    "Unsupported output format '%s'. Use one of: table, json, markdown".formatted(format));
        }

        boolean recursiveScan = !"false".equalsIgnoreCase(recursive);
        List<String> resolvedPaths = paths == null ? new java.util.ArrayList<>() : new java.util.ArrayList<>(paths);
        if (resolvedPaths.size() > 1 || (resolvedPaths.size() == 1 && !java.nio.file.Files.exists(Paths.get(resolvedPaths.getFirst()))
                && isBoolean(resolvedPaths.getFirst()))) {
            java.util.Iterator<String> iterator = resolvedPaths.iterator();
            while (iterator.hasNext()) {
                String token = iterator.next();
                if (isBoolean(token) && !java.nio.file.Files.exists(Paths.get(token))) {
                    recursiveScan = Boolean.parseBoolean(token);
                    iterator.remove();
                }
            }
        }
        if (resolvedPaths.size() > 1) {
            throw new IllegalArgumentException("Only one directory or test file can be scanned at a time");
        }
        Path directory = resolvedPaths.isEmpty() ? Paths.get(".") : Paths.get(resolvedPaths.getFirst());
        TestSuiteOverview overview = new TestSuiteScanner().scan(directory, recursiveScan);
        printer().println(new OverviewRenderer().render(overview, selectedFormat));
        return 0;
    }
}
