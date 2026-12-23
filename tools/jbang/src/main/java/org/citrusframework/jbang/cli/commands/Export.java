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

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import org.aesh.command.CommandDefinition;
import org.aesh.command.CommandResult;
import org.aesh.command.invocation.CommandInvocation;
import org.aesh.command.option.Arguments;
import org.aesh.command.option.Option;
import org.aesh.command.option.OptionList;
import org.aesh.command.option.ParentCommand;
import org.citrusframework.CitrusVersion;
import org.citrusframework.jbang.cli.CitrusJBangMain;
import org.citrusframework.jbang.cli.export.ExportOptions;
import org.citrusframework.jbang.cli.export.ProjectExporter;
import org.citrusframework.util.FileUtils;
import org.citrusframework.util.StringUtils;

@CommandDefinition(name = "export", description = "Export Citrus JBang tests to a Maven project", generateHelp = true)
public class Export extends CitrusCommand {

    private static final Set<String> SUPPORTED_EXTENSIONS = Set.of("java", "yaml", "yml", "xml", "groovy", "feature");

    @Option(name = "runtime", defaultValue = "junit5",
            description = "Target runtime: junit5 (default), spring-boot, quarkus")
    String runtime = "junit5";

    @Option(name = "gav", defaultValue = "org.example:citrus-tests:1.0-SNAPSHOT",
            description = "Maven GAV coordinates for a new project")
    String gav = "org.example:citrus-tests:1.0-SNAPSHOT";

    @Option(name = "name", description = "Project name (derived from directory if omitted)")
    String name;

    @OptionList(name = "dep", aliases = {"dependency"}, valueSeparator = ',',
            description = "Additional Maven dependencies to include")
    List<String> dependencies;

    @OptionList(name = "modules", valueSeparator = ',',
            description = "Additional Citrus modules to include")
    List<String> modules;

    @Option(name = "export-dir", defaultValue = ".",
            description = "Output directory")
    String exportDir = ".";

    @Option(name = "dry-run", description = "Preview changes without writing files",
            hasValue = false, defaultValue = "false")
    boolean dryRun;

    @Option(name = "clean", description = "Clear target directory before exporting (new project mode only)",
            hasValue = false, defaultValue = "false")
    boolean clean;

    @Option(name = "create", description = "Force creation of a new project",
            hasValue = false, defaultValue = "false")
    boolean create;

    @Option(name = "citrus-version", description = "Citrus version for generated dependencies")
    String citrusVersion;

    @Option(name = "package", description = "Java package for generated test classes")
    String packageName;

    @Arguments(description = "The test file(s) to export", paramLabel = "<test-files>")
    List<String> files;

    @ParentCommand
    CitrusJBangMain parent;

    public Export() {
        super(null);
    }

    public Export(CitrusJBangMain main) {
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
            return result(export());
        } catch (Exception e) {
            printer().println("Error: " + e.getMessage());
            return CommandResult.FAILURE;
        }
    }

    int export() throws IOException {
        Path targetDir = Paths.get(exportDir).toAbsolutePath().normalize();
        boolean createMode = create || !Files.exists(targetDir.resolve("pom.xml"));
        if (!createMode && clean) {
            throw new IllegalArgumentException("--clean can only be used in create mode");
        }

        String resolvedVersion = StringUtils.hasText(citrusVersion) ? citrusVersion.trim() : CitrusVersion.version();
        List<Path> testFiles = resolveTestFiles();
        if (testFiles.isEmpty()) {
            throw new IllegalArgumentException("No test files found to export");
        }

        ExportOptions options = new ExportOptions(targetDir, createMode, runtime, gav, name,
                dependencies == null ? List.of() : dependencies,
                modules == null ? List.of() : modules,
                dryRun, clean, resolvedVersion,
                packageName, testFiles);
        new ProjectExporter().export(options, printer());
        return 0;
    }

    private List<Path> resolveTestFiles() throws IOException {
        Set<Path> resolved = new LinkedHashSet<>();
        Path exportTarget = Paths.get(exportDir).toAbsolutePath().normalize();
        if (files != null && !files.isEmpty()) {
            for (String file : files) {
                Path path = Paths.get(file).toAbsolutePath().normalize();
                if (!Files.exists(path)) {
                    throw new IllegalArgumentException("Test file not found: " + file);
                }
                if (Files.isDirectory(path)) {
                    try (Stream<Path> stream = Files.walk(path)) {
                        stream.filter(Files::isRegularFile)
                                .filter(candidate -> !shouldSkipPath(candidate, exportTarget))
                                .filter(this::isSupportedTestFile)
                                .sorted(Comparator.comparing(Path::toString))
                                .forEach(resolved::add);
                    }
                } else if (isSupportedTestFile(path) && !shouldSkipPath(path, exportTarget)) {
                    resolved.add(path);
                } else {
                    throw new IllegalArgumentException("Unsupported test file type: " + file);
                }
            }
        } else {
            try (Stream<Path> stream = Files.list(Paths.get(".").toAbsolutePath().normalize())) {
                stream.filter(Files::isRegularFile)
                        .filter(candidate -> !shouldSkipPath(candidate, exportTarget))
                        .filter(this::isSupportedTestFile)
                        .sorted(Comparator.comparing(Path::toString))
                        .forEach(resolved::add);
            }
        }
        return new ArrayList<>(resolved);
    }

    private boolean isSupportedTestFile(Path path) {
        String fileName = path.getFileName().toString();
        if (isExcludedFileName(fileName, true)) {
            return false;
        }
        String extension = FileUtils.getFileExtension(fileName).toLowerCase();
        if (!SUPPORTED_EXTENSIONS.contains(extension)) {
            return false;
        }
        if (fileName.startsWith(".")) {
            return false;
        }
        if (extension.equals("java") || extension.equals("groovy") || extension.equals("feature")) {
            return true;
        }
        String[] testSourcePatterns = CitrusJBangMain.Settings.getTestSourceFileExt();
        for (String pattern : testSourcePatterns) {
            if (fileName.endsWith(pattern)) {
                return true;
            }
        }
        // Plain YAML/XML files are accepted when they are not common non-test project descriptors.
        return !isExcludedFileName(fileName, false);
    }

    private boolean shouldSkipPath(Path path, Path exportTarget) {
        if (path.toAbsolutePath().normalize().startsWith(exportTarget)) {
            try {
                Path cwd = Paths.get(".").toAbsolutePath().normalize();
                if (!exportTarget.equals(cwd)) {
                    return true;
                }
            } catch (Exception ignored) {
                // Keep checking path segments.
            }
        }
        for (Path segment : path) {
            String value = segment.toString();
            if (value.startsWith(".") || Set.of("target", "build", "out", "node_modules", "dist").contains(value)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isExcludedFileName(String fileName, boolean explicitCheck) {
        String lower = fileName.toLowerCase();
        Set<String> excluded = Set.of("pom.xml", "build.gradle", "build.gradle.kts", "settings.gradle",
                "settings.gradle.kts", "jbang.properties", "ci.yml", "ci.yaml", "docker-compose.yml",
                "docker-compose.yaml", "application.yml", "application.yaml", "application.properties");
        if (excluded.contains(lower) || lower.startsWith("readme")) {
            return true;
        }
        return explicitCheck && lower.equals("citrus-application.properties");
    }
}
