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

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import org.aesh.command.CommandDefinition;
import org.aesh.command.CommandResult;
import org.aesh.command.invocation.CommandInvocation;
import org.aesh.command.option.Arguments;
import org.aesh.command.option.Option;
import org.aesh.command.option.ParentCommand;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.jbang.cli.CitrusJBangMain;
import org.citrusframework.jbang.cli.transform.DslConverter;
import org.citrusframework.jbang.cli.transform.JavaCodeGenerator;

/**
 * Converts Citrus test definitions between the XML, YAML and Java DSLs.
 */
@CommandDefinition(name = "transform", description = "Transform Citrus tests between XML, YAML and Java DSL", generateHelp = true)
public class Transform extends CitrusCommand {

    @Option(name = "to", description = "Target DSL: xml, yaml or java", required = true)
    String to;

    @Option(name = "output", description = "Output file or directory (defaults to stdout for one file, otherwise next to source)")
    String output;

    @Option(name = "overwrite", description = "Overwrite existing output files", hasValue = false, defaultValue = "false")
    boolean overwrite;

    @Option(name = "dry-run", description = "Preview converted output without writing files", hasValue = false, defaultValue = "false")
    boolean dryRun;

    @Arguments(description = "The test file(s) or directories to transform", paramLabel = "<test-files>")
    List<String> files;

    @ParentCommand
    CitrusJBangMain parent;

    public Transform() {
        super(null);
    }

    public Transform(CitrusJBangMain main) {
        super(main);
    }

    @Override
    public CitrusJBangMain getMain() {
        CitrusJBangMain main = super.getMain();
        if (main == null) {
            main = parent;
        }
        return main == null ? new CitrusJBangMain() : main;
    }

    @Override
    public CommandResult execute(CommandInvocation invocation) {
        try {
            return result(transform());
        } catch (Exception e) {
            printer().println("Error: " + e.getMessage());
            return CommandResult.FAILURE;
        }
    }

    private int transform() throws IOException {
        String target = to == null ? "" : to.trim().toLowerCase(Locale.ROOT);
        if (!List.of("xml", "yaml", "java").contains(target)) {
            throw new CitrusRuntimeException("Unsupported target DSL '%s'. Use one of: xml, yaml, java".formatted(to));
        }
        if (files == null || files.isEmpty()) {
            throw new CitrusRuntimeException("No test files specified");
        }

        List<Path> sourceFiles = resolveFiles();
        if (sourceFiles.isEmpty()) {
            throw new CitrusRuntimeException("No XML or YAML test files found to transform");
        }

        boolean single = sourceFiles.size() == 1;
        Path outputPath = output == null || output.isBlank()
                ? null : Paths.get(output).toAbsolutePath().normalize();
        boolean outputIsDirectory = outputPath != null && (Files.isDirectory(outputPath)
                || !single
                || output.endsWith(File.separator)
                || !outputPath.getFileName().toString().contains("."));

        List<PlannedConversion> conversions = new ArrayList<>();
        for (Path source : sourceFiles) {
            String sourceType = sourceDsl(source);
            if (sourceType.equals(target) || ("yaml".equals(target) && "yaml".equals(sourceType))) {
                if (single) {
                    throw new CitrusRuntimeException("Source and target DSL are both %s: %s".formatted(target, source));
                }
                continue;
            }

            String converted;
            boolean template = isTemplate(source);
            if ("java".equals(target)) {
                if (template) {
                    throw new CitrusRuntimeException("Cannot transform template '%s' to Java source".formatted(source));
                }
                String yaml = "xml".equals(sourceType)
                        ? DslConverter.xmlToYaml(Files.readString(source))
                        : Files.readString(source);
                Path destination = destinationFor(source, target, outputPath, outputIsDirectory, single);
                String className = destination != null
                        ? destination.getFileName().toString()
                        : stripExtension(source.getFileName().toString()) + "IT";
                converted = JavaCodeGenerator.generate(yaml, className);
                conversions.add(new PlannedConversion(source, destination, converted));
            } else if ("yaml".equals(target)) {
                converted = DslConverter.xmlToYaml(Files.readString(source));
                Path destination = destinationFor(source, target, outputPath, outputIsDirectory, single);
                conversions.add(new PlannedConversion(source, destination, converted));
            } else {
                converted = DslConverter.yamlToXml(Files.readString(source), template);
                Path destination = destinationFor(source, target, outputPath, outputIsDirectory, single);
                conversions.add(new PlannedConversion(source, destination, converted));
            }
        }

        if (conversions.isEmpty()) {
            throw new CitrusRuntimeException("No test files found to transform");
        }

        for (PlannedConversion conversion : conversions) {
            if (conversion.destination() == null) {
                printer().println(conversion.content().stripTrailing());
                continue;
            }

            if (dryRun) {
                printer().println("--- " + conversion.source() + " -> " + conversion.destination() + " ---");
                printer().println(conversion.content().stripTrailing());
                continue;
            }

            if (Files.exists(conversion.destination()) && !overwrite) {
                throw new CitrusRuntimeException("Output file already exists: %s. Use --overwrite to replace it."
                        .formatted(conversion.destination()));
            }
            Path parentDirectory = conversion.destination().getParent();
            if (parentDirectory != null) {
                Files.createDirectories(parentDirectory);
            }
            Files.writeString(conversion.destination(), conversion.content());
            printer().println("Converted %s -> %s".formatted(conversion.source(), conversion.destination()));
        }
        return 0;
    }

    private Path destinationFor(Path source, String target, Path outputPath, boolean outputIsDirectory, boolean single) {
        String extension = "java".equals(target) ? ".java" : "." + target;
        if (outputPath == null) {
            if (single) {
                return null;
            }
            return replaceExtension(source, extension);
        }
        if (outputIsDirectory) {
            return outputPath.resolve(replaceExtension(source.getFileName(), extension).getFileName());
        }
        return outputPath;
    }

    private List<Path> resolveFiles() throws IOException {
        List<Path> result = new ArrayList<>();
        for (String file : files) {
            Path path = Paths.get(file).toAbsolutePath().normalize();
            if (!Files.exists(path)) {
                throw new CitrusRuntimeException("Test file not found: %s".formatted(file));
            }
            if (Files.isDirectory(path)) {
                try (Stream<Path> walk = Files.walk(path)) {
                    walk.filter(Files::isRegularFile)
                            .filter(this::isSupportedSource)
                            .sorted(Comparator.comparing(Path::toString))
                            .forEach(result::add);
                }
            } else {
                if (!isSupportedSource(path)) {
                    throw new CitrusRuntimeException("Unsupported test file extension: %s".formatted(file));
                }
                result.add(path);
            }
        }
        return result;
    }

    private boolean isSupportedSource(Path path) {
        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
        return name.endsWith(".xml") || name.endsWith(".yaml") || name.endsWith(".yml");
    }

    private static String sourceDsl(Path source) {
        String name = source.getFileName().toString().toLowerCase(Locale.ROOT);
        return name.endsWith(".xml") ? "xml" : "yaml";
    }

    private static boolean isTemplate(Path source) {
        String name = source.getFileName().toString().toLowerCase(Locale.ROOT);
        return name.contains(".template.") || name.startsWith("template.");
    }

    private static Path replaceExtension(Path source, String extension) {
        String fileName = source.getFileName().toString();
        int dot = fileName.lastIndexOf('.');
        String base = dot > 0 ? fileName.substring(0, dot) : fileName;
        String next = base + extension;
        Path parent = source.getParent();
        return parent == null ? Paths.get(next) : parent.resolve(next);
    }

    private static String stripExtension(String fileName) {
        String name = fileName;
        for (String suffix : List.of(".xml", ".yaml", ".yml")) {
            if (name.toLowerCase(Locale.ROOT).endsWith(suffix)) {
                name = name.substring(0, name.length() - suffix.length());
                break;
            }
        }
        return name;
    }

    private record PlannedConversion(Path source, Path destination, String content) {
    }
}
