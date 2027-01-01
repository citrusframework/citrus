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
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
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

        boolean inputHasDirectory = false;
        for (String file : files) {
            if (Files.isDirectory(Paths.get(file))) {
                inputHasDirectory = true;
                break;
            }
        }

        List<Path> sourceFiles = resolveFiles(files);
        if (sourceFiles.isEmpty()) {
            throw new CitrusRuntimeException("No XML or YAML test files found to transform");
        }

        boolean single = sourceFiles.size() == 1;
        boolean batch = !single || inputHasDirectory;
        Path outputPath = output == null || output.isBlank() ? null : Paths.get(output).toAbsolutePath().normalize();
        boolean outputIsDirectory = outputPath != null
                && (Files.isDirectory(outputPath)
                        || !single
                        || output.endsWith(File.separator)
                        || !outputPath.getFileName().toString().contains("."));

        List<PlannedConversion> conversions = new ArrayList<>();
        List<Path> skippedNonTests = new ArrayList<>();
        List<Path> skippedTemplates = new ArrayList<>();

        for (Path source : sourceFiles) {
            String sourceType = sourceDsl(source);
            if (sourceType.equals(target)) {
                if (batch) {
                    continue;
                }
                throw new CitrusRuntimeException(
                        "Source and target DSL are both %s: %s".formatted(sourceType, source));
            }

            String content = Files.readString(source);
            if (!DslConverter.isTestSource(content, sourceType)) {
                if (inputHasDirectory) {
                    skippedNonTests.add(source);
                    continue;
                }
                throw new CitrusRuntimeException("Source file is not a Citrus test: " + source);
            }

            boolean template = isTemplate(source) || DslConverter.isTemplateSource(content, sourceType);
            if ("java".equals(target)) {
                if (template) {
                    if (batch) {
                        skippedTemplates.add(source);
                        continue;
                    }
                    throw new CitrusRuntimeException("Cannot transform template '%s' to Java source".formatted(source));
                }

                String yaml = "xml".equals(sourceType) ? DslConverter.xmlToYaml(content) : content;
                String className = javaClassNameFor(source, target, outputPath, outputIsDirectory, single);
                Path destination = javaDestinationFor(source, className, target, outputPath,
                        outputIsDirectory, single);
                String converted = JavaCodeGenerator.generate(yaml, className);
                conversions.add(new PlannedConversion(source, destination, converted));
            } else if ("yaml".equals(target)) {
                Path destination = destinationFor(source, target, outputPath, outputIsDirectory, single);
                conversions.add(new PlannedConversion(source, destination, DslConverter.xmlToYaml(content)));
            } else {
                Path destination = destinationFor(source, target, outputPath, outputIsDirectory, single);
                conversions.add(new PlannedConversion(source, destination, DslConverter.yamlToXml(content, template)));
            }
        }

        for (Path skipped : skippedNonTests) {
            printer().println("Skipped non-test file: " + skipped);
        }
        for (Path skipped : skippedTemplates) {
            printer().println("Skipped template for Java generation: " + skipped);
        }

        if (conversions.isEmpty()) {
            if (!skippedNonTests.isEmpty() || !skippedTemplates.isEmpty()) {
                return 0;
            }
            throw new CitrusRuntimeException("No test files found to transform");
        }

        if (!dryRun) {
            Set<Path> destinations = new HashSet<>();
            for (PlannedConversion conversion : conversions) {
                Path destination = conversion.destination();
                if (destination == null) {
                    continue;
                }
                destination = destination.toAbsolutePath().normalize();
                if (!destinations.add(destination)) {
                    throw new CitrusRuntimeException("Multiple inputs map to the same output file: " + destination);
                }
                if (Files.exists(destination) && !overwrite) {
                    throw new CitrusRuntimeException(
                            "Output file already exists: %s. Use --overwrite to replace it.".formatted(destination));
                }
            }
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
            Path parent = conversion.destination().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(conversion.destination(), conversion.content());
            printer().println("Converted " + conversion.source() + " -> " + conversion.destination());
        }
        return 0;
    }

    private static Path destinationFor(Path source, String target, Path outputPath,
            boolean outputIsDirectory, boolean single) {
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

    private static String javaClassNameFor(Path source, String target, Path outputPath,
            boolean outputIsDirectory, boolean single) {
        if (outputPath != null && !outputIsDirectory) {
            String fileName = outputPath.getFileName().toString();
            if (!fileName.endsWith(".java")) {
                throw new CitrusRuntimeException("Java output file must use the .java extension: " + outputPath);
            }
            String className = fileName.substring(0, fileName.length() - ".java".length());
            if (!isValidJavaClassName(className)) {
                throw new CitrusRuntimeException(
                        "Java output file name does not match a valid public class name: " + fileName);
            }
            return className;
        }
        String base = stripExtension(source.getFileName().toString());
        String className = toClassName(base);
        return className.endsWith("IT") ? className : className + "IT";
    }

    private static Path javaDestinationFor(Path source, String className, String target, Path outputPath,
            boolean outputIsDirectory, boolean single) {
        if (outputPath != null && !outputIsDirectory) {
            return outputPath;
        }
        if (outputPath != null) {
            return outputPath.resolve(className + ".java");
        }
        if (single) {
            return null;
        }
        return source.resolveSibling(className + ".java");
    }

    private static String toClassName(String value) {
        StringBuilder builder = new StringBuilder();
        boolean capitalize = true;
        for (int i = 0; i < value.length(); i++) {
            char character = value.charAt(i);
            if (Character.isLetterOrDigit(character)) {
                if (capitalize) {
                    builder.append(Character.toUpperCase(character));
                    capitalize = false;
                } else {
                    builder.append(character);
                }
            } else {
                capitalize = true;
            }
        }
        if (builder.isEmpty()) {
            builder.append("GeneratedTest");
        }
        if (!Character.isJavaIdentifierStart(builder.charAt(0))) {
            builder.insert(0, "Test");
        }
        return builder.toString();
    }

    private static boolean isValidJavaClassName(String name) {
        if (name.isEmpty() || !Character.isJavaIdentifierStart(name.charAt(0))) {
            return false;
        }
        for (int i = 1; i < name.length(); i++) {
            if (!Character.isJavaIdentifierPart(name.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    private static List<Path> resolveFiles(List<String> files) throws IOException {
        List<Path> sourceFiles = new ArrayList<>();
        for (String file : files) {
            Path source = Paths.get(file).toAbsolutePath().normalize();
            if (!Files.exists(source)) {
                throw new CitrusRuntimeException("Test file not found: " + file);
            }
            if (Files.isDirectory(source)) {
                try (Stream<Path> stream = Files.walk(source)) {
                    stream.filter(Files::isRegularFile)
                            .filter(Transform::isSupportedSource)
                            .sorted(Comparator.comparing(Path::toString))
                            .forEach(sourceFiles::add);
                }
            } else {
                if (!isSupportedSource(source)) {
                    throw new CitrusRuntimeException("Unsupported test file extension: " + file);
                }
                sourceFiles.add(source);
            }
        }
        return sourceFiles;
    }

    private static boolean isSupportedSource(Path source) {
        String name = source.getFileName().toString().toLowerCase(Locale.ROOT);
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
        String name = source.getFileName().toString();
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        return source.resolveSibling(base + extension);
    }

    private static String stripExtension(String fileName) {
        String lower = fileName.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".xml") || lower.endsWith(".yaml") || lower.endsWith(".yml")) {
            int dot = fileName.lastIndexOf('.');
            return fileName.substring(0, dot);
        }
        return fileName;
    }

    private record PlannedConversion(Path source, Path destination, String content) {
    }
}
