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

package org.citrusframework.jbang.cli.export;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.citrusframework.CitrusSettings;
import org.citrusframework.jbang.cli.CitrusJBangMain;
import org.citrusframework.jbang.cli.Printer;
import org.citrusframework.jbang.cli.util.CodeAnalyzer;
import org.citrusframework.jbang.cli.util.DelegatingCodeAnalyzer;
import org.citrusframework.util.FileUtils;
import org.citrusframework.util.StringUtils;

public class ProjectExporter {

    private static final String CITRUS_GROUP = "org.citrusframework";
    private static final String JUNIT_PLATFORM_VERSION = "6.1.3";
    private static final String CUCUMBER_VERSION = "8.1.0";
    private static final String QUARKUS_PLATFORM_VERSION = "3.40.1.2";
    private static final String MAVEN_PLUGIN_VERSION = "3.5.6";
    private static final String QUARKUS_PLUGIN_VERSION = QUARKUS_PLATFORM_VERSION;
    private static final Set<String> UNMANAGED_CITRUS_MODULES = Set.of("citrus-cucumber-core");
    private static final List<String> VALIDATION_MODULES = List.of(
            "citrus-validation-text", "citrus-validation-json", "citrus-validation-yaml", "citrus-validation-xml");
    private static final Set<String> PROJECT_SOURCE_EXTENSIONS = Set.of(
            "java", "kt", "kts", "groovy", "yaml", "yml", "xml", "feature", "properties", "gradle");
    private static final Pattern PACKAGE_PATTERN = Pattern.compile("(?m)^(\\s*)package\\s+[a-zA-Z_][\\w.]*\\s*;.*$");
    private static final Pattern PACKAGE_DETECT_PATTERN = Pattern.compile("(?m)^\\s*package\\s+([a-zA-Z_][\\w.]*)\\s*;");
    private static final Pattern PACKAGE_DECLARATION_PATTERN = Pattern.compile("(?m)^\\s*package\\s+[^;]+;\\s*\\n?");
    private static final Pattern RUN_METHOD_PATTERN = Pattern.compile("(?m)^(\\s*)((?:public\\s+)?void\\s+run\\s*\\()");
    private static final Pattern CLASS_DECLARATION_PATTERN = Pattern.compile(
            "(?m)^(\\s*)((?:public\\s+)?(?:final\\s+)?class\\s+\\w+[^\\{]*\\{)");
    private static final Pattern TEST_ANNOTATION_PATTERN = Pattern.compile("@Test\\b");
    private static final Pattern RUNNABLE_CLASS_PATTERN = Pattern.compile("\\bimplements\\b[^\\{]*\\bRunnable\\b");

    public void export(ExportOptions options, Printer printer) throws IOException {
        Path exportDir = options.exportDir().toAbsolutePath().normalize();
        boolean createMode = options.createMode();
        Path pomPath = exportDir.resolve("pom.xml");

        if (createMode && Files.exists(pomPath)) {
            throw new IllegalArgumentException("Found existing pom.xml in " + exportDir
                    + ". Omit --create to contribute to the existing project or choose another --export-dir.");
        }
        if (createMode && options.clean()) {
            validateCleanTarget(exportDir);
        }

        String existingPom = null;
        PomMerger.ExistingPom existingInfo = null;
        if (!createMode) {
            existingPom = Files.readString(pomPath, StandardCharsets.UTF_8);
            existingInfo = PomMerger.inspect(existingPom);
            if (existingInfo.aggregator()) {
                throw new IllegalArgumentException("Cannot contribute tests to aggregator POM in " + exportDir
                        + ". Point --export-dir at a module instead.");
            }
        }

        Gav gav = parseGav(options.gav());
        Path testJavaDir;
        Path testResourceDir;
        String packageName;
        String projectName;
        List<String> warnings = new ArrayList<>();
        if (createMode) {
            testJavaDir = exportDir.resolve("src/test/java").normalize();
            testResourceDir = exportDir.resolve("src/test/resources").normalize();
            packageName = sanitizePackage(StringUtils.hasText(options.packageName())
                    ? options.packageName().trim()
                    : gav.groupId() + ".tests");
            projectName = StringUtils.hasText(options.name()) ? options.name() : deriveProjectName(exportDir);
        } else {
            testJavaDir = resolveTestDirectory(exportDir, existingInfo.testSourceDirectory(),
                    "src/test/java", "testSourceDirectory", warnings);
            testResourceDir = resolveTestDirectory(exportDir, existingInfo.testResourceDirectory(),
                    "src/test/resources", "testResourceDirectory", warnings);
            packageName = sanitizePackage(StringUtils.hasText(options.packageName())
                    ? options.packageName().trim()
                    : detectExistingPackage(testJavaDir, existingInfo.groupId()));
            projectName = StringUtils.hasText(options.name()) ? options.name() : deriveProjectName(exportDir);
        }

        String effectiveCitrusVersion = options.citrusVersion();
        if (!createMode && StringUtils.hasText(existingInfo.citrusVersion())) {
            effectiveCitrusVersion = existingInfo.citrusVersion();
        }

        Set<String> detectedModules = new LinkedHashSet<>();
        Set<String> detectedDependencies = new LinkedHashSet<>();
        for (String module : CitrusJBangMain.Settings.getModules()) {
            if (StringUtils.hasText(module)) {
                detectedModules.add(module.trim());
            }
        }
        if (options.modules() != null) {
            for (String module : options.modules()) {
                if (StringUtils.hasText(module)) {
                    detectedModules.add(module.trim());
                }
            }
        }
        for (String dependency : CitrusJBangMain.Settings.getDependencies()) {
            if (StringUtils.hasText(dependency)) {
                detectedDependencies.add(dependency.trim());
            }
        }
        scanTestFiles(options.testFiles(), detectedModules, detectedDependencies);

        List<PomMerger.Dependency> dependencies = new ArrayList<>();
        Set<String> dependencyKeys = new LinkedHashSet<>();
        addRuntimeDependencies(options.runtime(), dependencies, dependencyKeys);
        for (String validationModule : VALIDATION_MODULES) {
            addDependency(dependencies, dependencyKeys, citrusDependency(validationModule));
        }
        for (String module : detectedModules) {
            addDependency(dependencies, dependencyKeys, citrusDependency(normalizeModule(module)));
        }
        for (String dependency : detectedDependencies) {
            addDependency(dependencies, dependencyKeys, parseDependency(dependency, effectiveCitrusVersion));
        }
        if (options.dependencies() != null) {
            for (String dependency : options.dependencies()) {
                if (StringUtils.hasText(dependency)) {
                    addDependency(dependencies, dependencyKeys, parseDependency(dependency.trim(), effectiveCitrusVersion));
                }
            }
        }

        List<PlannedFile> testFilePlan = new ArrayList<>();
        List<String> skippedFiles = new ArrayList<>();
        String packagePath = packageName.replace('.', '/');
        List<Path> sourceTargets = new ArrayList<>();
        Map<Path, Path> targetOwners = new LinkedHashMap<>();
        for (Path source : options.testFiles()) {
            String fileName = source.getFileName().toString();
            String extension = FileUtils.getFileExtension(fileName).toLowerCase();
            boolean javaFile = "java".equals(extension);
            Path target = javaFile
                    ? testJavaDir.resolve(packagePath).resolve(fileName).normalize()
                    : testResourceDir.resolve(packagePath).resolve(fileName).normalize();
            Path previous = targetOwners.putIfAbsent(target, source);
            if (previous != null) {
                throw new IllegalArgumentException("Duplicate test file target %s from '%s' and '%s'. Rename one of the files or export them separately."
                        .formatted(displayPath(exportDir, target), previous, source));
            }
            sourceTargets.add(target);
        }

        Set<Path> reservedPaths = new LinkedHashSet<>(sourceTargets);
        for (int index = 0; index < options.testFiles().size(); index++) {
            Path source = options.testFiles().get(index);
            Path target = sourceTargets.get(index);
            String fileName = source.getFileName().toString();
            String extension = FileUtils.getFileExtension(fileName).toLowerCase();
            boolean javaFile = "java".equals(extension);
            String displayPath = displayPath(exportDir, target);
            if (Files.exists(target) && !options.clean()) {
                skippedFiles.add(displayPath);
            } else {
                byte[] content;
                if (javaFile) {
                    String javaSource = Files.readString(source, StandardCharsets.UTF_8);
                    content = prepareJavaSource(javaSource, packageName).getBytes(StandardCharsets.UTF_8);
                } else {
                    content = Files.readAllBytes(source);
                }
                testFilePlan.add(new PlannedFile(target, content, displayPath));
            }
            if (!javaFile) {
                planResourceRunner(source, extension, packageName, packagePath, testJavaDir,
                        options.clean(), testFilePlan, skippedFiles, reservedPaths, exportDir);
            }
        }

        List<PlannedFile> supportingPlan = new ArrayList<>();
        String applicationPropertiesFile = CitrusSettings.getApplicationPropertiesFile();
        planSupportingFile(testResourceDir.resolve(applicationPropertiesFile),
                resolveApplicationProperties(options.testFiles(), applicationPropertiesFile),
                exportDir, options.clean(), supportingPlan);
        planSupportingFile(testResourceDir.resolve("log4j2-test.xml"),
                log4j2Content().getBytes(StandardCharsets.UTF_8),
                exportDir, options.clean(), supportingPlan);
        if ("spring-boot".equals(options.runtime()) || "quarkus".equals(options.runtime())) {
            planSupportingFile(testResourceDir.resolve("application.properties"),
                    "# Citrus %s test configuration\n".formatted(options.runtime()).getBytes(StandardCharsets.UTF_8),
                    exportDir, options.clean(), supportingPlan);
        }

        String pomContent;
        List<String> pomSummaryLines;
        boolean writePom;
        if (createMode) {
            pomContent = generatePom(gav, projectName, effectiveCitrusVersion, dependencies, options.runtime());
            pomSummaryLines = createPomSummary(effectiveCitrusVersion, dependencies, options.runtime());
            writePom = true;
        } else {
            PomMerger merger = new PomMerger(existingPom, dependencies, effectiveCitrusVersion, options.runtime());
            PomMerger.MergeResult mergeResult = merger.merge();
            pomContent = mergeResult.content();
            pomSummaryLines = mergeResult.summaryLines();
            writePom = mergeResult.changed();
        }

        if (!options.dryRun()) {
            Files.createDirectories(exportDir);
            if (createMode && options.clean()) {
                deleteRecursively(testJavaDir);
                deleteRecursively(testResourceDir);
            }
            if (writePom) {
                Files.writeString(pomPath, pomContent, StandardCharsets.UTF_8);
            }
            for (PlannedFile file : testFilePlan) {
                writeFile(file);
            }
            for (PlannedFile file : supportingPlan) {
                writeFile(file);
            }
        }

        StringBuilder summary = new StringBuilder();
        summary.append("Added to pom.xml:\n");
        for (String line : pomSummaryLines) {
            summary.append("  ").append(line).append('\n');
        }
        if (createMode && options.clean()) {
            summary.append("\nClean:\n");
            String prefix = options.dryRun() ? "  - would remove " : "  - removed ";
            summary.append(prefix).append(displayPath(exportDir, testJavaDir)).append('\n');
            summary.append(prefix).append(displayPath(exportDir, testResourceDir)).append('\n');
        }
        if (!testFilePlan.isEmpty()) {
            summary.append("\nTest files placed:\n");
            for (PlannedFile file : testFilePlan) {
                summary.append("  + ").append(file.displayPath()).append('\n');
            }
        }
        if (!supportingPlan.isEmpty()) {
            summary.append("\nCreated:\n");
            for (PlannedFile file : supportingPlan) {
                summary.append("  + ").append(file.displayPath()).append('\n');
            }
        }
        if (!skippedFiles.isEmpty()) {
            summary.append("\nSkipped existing files:\n");
            for (String file : skippedFiles) {
                summary.append("  - ").append(file).append(" (already exists, skipped)\n");
            }
        }
        if (!warnings.isEmpty()) {
            summary.append("\nWarnings:\n");
            for (String warning : warnings) {
                summary.append("  ! ").append(warning).append('\n');
            }
        }
        if (options.dryRun()) {
            summary.append("\nDry run: no files were written.\n");
        }
        printer.println(summary.toString().stripTrailing());
    }

    private void validateCleanTarget(Path exportDir) throws IOException {
        Path currentDir = Paths.get("").toAbsolutePath().normalize();
        if (exportDir.equals(currentDir)) {
            throw new IllegalArgumentException("Refusing to use --clean on the current working directory. Choose a dedicated --export-dir.");
        }
        if (Files.exists(exportDir.resolve(".git"))) {
            throw new IllegalArgumentException("Refusing to use --clean because target contains .git metadata: " + exportDir);
        }
        if (!Files.isDirectory(exportDir)) {
            return;
        }
        Path managedJava = exportDir.resolve("src/test/java").normalize();
        Path managedResources = exportDir.resolve("src/test/resources").normalize();
        try (Stream<Path> stream = Files.walk(exportDir)) {
            Optional<Path> unsafe = stream.filter(Files::isRegularFile)
                    .filter(path -> !path.toAbsolutePath().normalize().startsWith(managedJava))
                    .filter(path -> !path.toAbsolutePath().normalize().startsWith(managedResources))
                    .filter(path -> {
                        String extension = FileUtils.getFileExtension(path.getFileName().toString()).toLowerCase();
                        return PROJECT_SOURCE_EXTENSIONS.contains(extension);
                    })
                    .findFirst();
            if (unsafe.isPresent()) {
                throw new IllegalArgumentException("Refusing to use --clean because target contains project source files: "
                        + displayPath(exportDir, unsafe.get()));
            }
        }
    }

    private void addRuntimeDependencies(String runtime, List<PomMerger.Dependency> dependencies, Set<String> keys) {
        switch (runtime) {
            case "junit5" -> addDependency(dependencies, keys,
                    new PomMerger.Dependency(CITRUS_GROUP, "citrus-junit-jupiter", null, "test"));
            case "spring-boot" -> addDependency(dependencies, keys,
                    new PomMerger.Dependency(CITRUS_GROUP, "citrus-spring-boot-starter-test", null, "test"));
            case "quarkus" -> {
                addDependency(dependencies, keys,
                        new PomMerger.Dependency(CITRUS_GROUP, "citrus-quarkus", null, "test"));
                addDependency(dependencies, keys,
                        new PomMerger.Dependency("io.quarkus", "quarkus-junit5", null, "test"));
            }
            default -> throw new IllegalArgumentException("Unsupported runtime '%s' (supported runtimes are: junit5, spring-boot, quarkus)".formatted(runtime));
        }
    }

    private static void addDependency(List<PomMerger.Dependency> dependencies, Set<String> keys, PomMerger.Dependency dependency) {
        String key = dependency.groupId() + ":" + dependency.artifactId();
        if (keys.add(key)) {
            dependencies.add(dependency);
        }
    }

    private static PomMerger.Dependency citrusDependency(String module) {
        String normalized = normalizeModule(module);
        String version = UNMANAGED_CITRUS_MODULES.contains(normalized) ? "${citrus.version}" : null;
        return new PomMerger.Dependency(CITRUS_GROUP, normalized, version, "test");
    }

    private void scanTestFiles(List<Path> files, Set<String> modules, Set<String> dependencies) {
        CodeAnalyzer analyzer = new DelegatingCodeAnalyzer();
        for (Path file : files) {
            String extension = FileUtils.getFileExtension(file.getFileName().toString()).toLowerCase();
            switch (extension) {
                case "yaml", "yml" -> modules.add("citrus-yaml");
                case "xml" -> modules.add("citrus-xml");
                case "groovy" -> modules.add("citrus-groovy");
                case "feature" -> {
                    modules.add("citrus-cucumber");
                    modules.add("citrus-cucumber-core");
                    dependencies.add("io.cucumber:cucumber-junit-platform-engine:" + CUCUMBER_VERSION);
                    dependencies.add("org.junit.platform:junit-platform-suite:" + JUNIT_PLATFORM_VERSION);
                }
                default -> {
                    // Java tests use the configured runtime and do not require a DSL module.
                }
            }
            try {
                CodeAnalyzer.ScanResult scanResult = analyzer.scan(file);
                for (String module : scanResult.modules()) {
                    if (StringUtils.hasText(module)) {
                        modules.add(module.trim());
                    }
                }
                for (String dependency : scanResult.dependencies()) {
                    if (StringUtils.hasText(dependency)) {
                        dependencies.add(dependency.trim());
                    }
                }
            } catch (Exception ignored) {
                // Analyzer only supports YAML, XML and Groovy sources.
            }
        }
    }

    private static PomMerger.Dependency parseDependency(String gav, String citrusVersion) {
        String resolved = gav
                .replace("${camel.version}", CitrusJBangMain.Settings.getCamelVersion())
                .replace("${citrus.version}", citrusVersion)
                .trim();
        String typeSuffix = null;
        int typeSeparator = resolved.lastIndexOf('@');
        if (typeSeparator > 0) {
            typeSuffix = resolved.substring(typeSeparator + 1).trim();
            resolved = resolved.substring(0, typeSeparator).trim();
            if (!StringUtils.hasText(typeSuffix)) {
                throw new IllegalArgumentException("Invalid Maven dependency type suffix in GAV: " + gav);
            }
        }
        if (!resolved.contains(":")) {
            String normalized = normalizeModule(resolved);
            PomMerger.Dependency dependency = citrusDependency(normalized);
            return typeSuffix == null ? dependency
                    : new PomMerger.Dependency(dependency.groupId(), dependency.artifactId(),
                    dependency.version(), "test", typeSuffix, null);
        }
        String[] parts = resolved.split(":", -1);
        if (parts.length < 2 || parts.length > 5
                || !StringUtils.hasText(parts[0]) || !StringUtils.hasText(parts[1])) {
            throw new IllegalArgumentException("Invalid Maven dependency GAV: " + gav);
        }
        String groupId = parts[0].trim();
        String artifactId = parts[1].trim();
        String type = null;
        String classifier = null;
        String version = null;
        if (parts.length == 3) {
            version = parts[2].trim();
        } else if (parts.length == 4) {
            type = parts[2].trim();
            version = parts[3].trim();
        } else if (parts.length == 5) {
            type = parts[2].trim();
            classifier = parts[3].trim();
            version = parts[4].trim();
        }
        if (parts.length > 2 && !StringUtils.hasText(version)) {
            throw new IllegalArgumentException("Invalid Maven dependency GAV: " + gav);
        }
        if (typeSuffix != null) {
            type = typeSuffix;
        }
        return new PomMerger.Dependency(groupId, artifactId,
                StringUtils.hasText(version) ? version : null, "test", type, classifier);
    }

    private static Gav parseGav(String gav) {
        String[] parts = gav.split(":", -1);
        if (parts.length != 3 || !StringUtils.hasText(parts[0]) || !StringUtils.hasText(parts[1]) || !StringUtils.hasText(parts[2])) {
            throw new IllegalArgumentException("Invalid Maven GAV '%s' (expected groupId:artifactId:version)".formatted(gav));
        }
        return new Gav(parts[0].trim(), parts[1].trim(), parts[2].trim());
    }

    private static String normalizeModule(String module) {
        return module.startsWith("citrus-") ? module : "citrus-" + module;
    }

    private static String sanitizePackage(String pkg) {
        return pkg.replace('-', '_');
    }

    private static String deriveProjectName(Path exportDir) {
        Path fileName = exportDir.getFileName();
        if (fileName == null || !StringUtils.hasText(fileName.toString())) {
            return "citrus-tests";
        }
        return fileName.toString();
    }

    private static Path resolveTestDirectory(Path exportDir, String configured, String defaultRelative,
                                             String label, List<String> warnings) {
        if (!StringUtils.hasText(configured)) {
            return exportDir.resolve(defaultRelative).normalize();
        }
        String value = configured.trim()
                .replace("${project.basedir}", exportDir.toString())
                .replace("${basedir}", exportDir.toString());
        if (value.contains("${")) {
            warnings.add("Could not resolve %s '%s'; falling back to Maven default '%s'"
                    .formatted(label, configured, defaultRelative));
            return exportDir.resolve(defaultRelative).normalize();
        }
        Path path = Paths.get(value);
        return (path.isAbsolute() ? path : exportDir.resolve(path)).normalize();
    }

    private static String detectExistingPackage(Path testJavaDir, String groupId) {
        if (Files.isDirectory(testJavaDir)) {
            try (Stream<Path> stream = Files.walk(testJavaDir)) {
                Optional<String> detected = stream.filter(path -> path.toString().endsWith(".java"))
                        .sorted(Comparator.comparing(Path::toString))
                        .map(ProjectExporter::readPackage)
                        .flatMap(Optional::stream)
                        .findFirst();
                if (detected.isPresent()) {
                    return detected.get();
                }
            } catch (IOException ignored) {
                // Fall back to group id based package.
            }
        }
        return sanitizePackage(StringUtils.hasText(groupId) ? groupId : "org.example");
    }

    private static Optional<String> readPackage(Path javaFile) {
        try {
            Matcher matcher = PACKAGE_DETECT_PATTERN.matcher(Files.readString(javaFile, StandardCharsets.UTF_8));
            return matcher.find() ? Optional.of(matcher.group(1)) : Optional.empty();
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    private static String applyPackage(String content, String packageName) {
        if (!StringUtils.hasText(packageName)) {
            return content;
        }
        Matcher matcher = PACKAGE_PATTERN.matcher(content);
        if (matcher.find()) {
            return content.substring(0, matcher.start())
                    + "package " + packageName + ";"
                    + content.substring(matcher.end());
        }
        Pattern typePattern = Pattern.compile("(?m)^\\s*(import\\s+|public\\s+(?:class|interface|record|enum)\\s+|class\\s+)");
        Matcher typeMatcher = typePattern.matcher(content);
        if (typeMatcher.find()) {
            return content.substring(0, typeMatcher.start())
                    + "package " + packageName + ";\n\n"
                    + content.substring(typeMatcher.start());
        }
        return "package " + packageName + ";\n\n" + content;
    }

    private static String prepareJavaSource(String content, String packageName) {
        String source = applyPackage(content, packageName);
        if (!RUNNABLE_CLASS_PATTERN.matcher(source).find() || TEST_ANNOTATION_PATTERN.matcher(source).find()) {
            return source;
        }
        if (!source.contains("@CitrusSupport")) {
            source = addImport(source, "org.citrusframework.junit.jupiter.CitrusSupport");
            Matcher classMatcher = CLASS_DECLARATION_PATTERN.matcher(source);
            if (classMatcher.find()) {
                source = source.substring(0, classMatcher.start())
                        + classMatcher.group(1) + "@CitrusSupport\n"
                        + source.substring(classMatcher.start());
            }
        }
        source = addImport(source, "org.junit.jupiter.api.Test");
        Matcher runMatcher = RUN_METHOD_PATTERN.matcher(source);
        if (runMatcher.find()) {
            source = source.substring(0, runMatcher.start())
                    + runMatcher.group(1) + "@Test\n"
                    + source.substring(runMatcher.start());
        }
        return source;
    }

    private static String addImport(String source, String fqcn) {
        if (source.contains("import " + fqcn + ";")) {
            return source;
        }
        Matcher packageMatcher = PACKAGE_DECLARATION_PATTERN.matcher(source);
        int position = 0;
        if (packageMatcher.find()) {
            position = packageMatcher.end();
            if (position > 0 && source.charAt(position - 1) != '\n') {
                return source.substring(0, position) + "\nimport " + fqcn + ";\n" + source.substring(position);
            }
            return source.substring(0, position) + "import " + fqcn + ";\n" + source.substring(position);
        }
        Matcher importMatcher = Pattern.compile("(?m)^\\s*import\\s+").matcher(source);
        if (importMatcher.find()) {
            position = importMatcher.start();
        }
        return source.substring(0, position) + "import " + fqcn + ";\n" + source.substring(position);
    }

    private void planResourceRunner(Path source, String extension, String packageName, String packagePath,
                                    Path testJavaDir, boolean clean, List<PlannedFile> testFilePlan,
                                    List<String> skippedFiles, Set<Path> reservedPaths, Path exportDir) throws IOException {
        String fileName = source.getFileName().toString();
        String resourcePath = packagePath.isEmpty() ? fileName : packagePath + "/" + fileName;
        String sourceReference = "feature".equals(extension)
                ? "SelectClasspathResource(\"" + resourcePath + "\")"
                : "classpath:" + resourcePath;
        String baseName = toCamelCase(fileName.substring(0, fileName.lastIndexOf('.')));
        String suffix = switch (extension) {
            case "yaml", "yml" -> "Yaml";
            case "xml" -> "Xml";
            case "groovy" -> "Groovy";
            case "feature" -> "Cucumber";
            default -> "Test";
        };
        int counter = 1;
        while (true) {
            String className = baseName + suffix + (counter == 1 ? "" : String.valueOf(counter)) + "IT";
            Path runnerTarget = testJavaDir.resolve(packagePath).resolve(className + ".java").normalize();
            if (reservedPaths.contains(runnerTarget)) {
                counter++;
                continue;
            }
            if (Files.exists(runnerTarget) && !clean) {
                String existing = Files.readString(runnerTarget, StandardCharsets.UTF_8);
                if (existing.contains(sourceReference)) {
                    skippedFiles.add(displayPath(exportDir, runnerTarget));
                    reservedPaths.add(runnerTarget);
                    return;
                }
                counter++;
                continue;
            }
            reservedPaths.add(runnerTarget);
            String runnerSource = runnerSource(extension, className, packageName, resourcePath);
            testFilePlan.add(new PlannedFile(runnerTarget, runnerSource.getBytes(StandardCharsets.UTF_8),
                    displayPath(exportDir, runnerTarget)));
            return;
        }
    }

    private static String runnerSource(String extension, String className, String packageName, String resourcePath) {
        if ("feature".equals(extension)) {
            return """
                    package %s;

                    import org.junit.platform.suite.api.ConfigurationParameter;
                    import org.junit.platform.suite.api.IncludeEngines;
                    import org.junit.platform.suite.api.SelectClasspathResource;
                    import org.junit.platform.suite.api.Suite;

                    import static io.cucumber.junit.platform.engine.Constants.GLUE_PROPERTY_NAME;
                    import static io.cucumber.junit.platform.engine.Constants.OBJECT_FACTORY_PROPERTY_NAME;
                    import static io.cucumber.junit.platform.engine.Constants.PLUGIN_PROPERTY_NAME;

                    @Suite
                    @IncludeEngines("cucumber")
                    @SelectClasspathResource("%s")
                    @ConfigurationParameter(key = OBJECT_FACTORY_PROPERTY_NAME, value = "org.citrusframework.cucumber.backend.CitrusObjectFactory")
                    @ConfigurationParameter(key = GLUE_PROPERTY_NAME, value = "%s,org.citrusframework.cucumber.steps.core")
                    @ConfigurationParameter(key = PLUGIN_PROPERTY_NAME, value = "pretty,org.citrusframework.cucumber.CitrusReporter")
                    public class %s {
                    }
                    """.formatted(packageName, resourcePath, packageName, className);
        }
        String type = switch (extension) {
            case "yaml", "yml" -> "YAML";
            case "xml" -> "XML";
            case "groovy" -> "GROOVY";
            default -> throw new IllegalArgumentException("Unsupported test source extension: " + extension);
        };
        return """
                package %s;

                import org.citrusframework.annotations.CitrusTestSource;
                import org.citrusframework.api.common.TestLoader;
                import org.citrusframework.junit.jupiter.CitrusSupport;
                import org.junit.jupiter.api.Test;

                @CitrusSupport
                public class %s {
                    @Test
                    @CitrusTestSource(type = TestLoader.%s, sources = "classpath:%s")
                    public void shouldRunTest() {
                    }
                }
                """.formatted(packageName, className, type, resourcePath);
    }

    private static String toCamelCase(String value) {
        StringBuilder result = new StringBuilder();
        for (String token : value.split("[^a-zA-Z0-9]+")) {
            if (token.isEmpty()) {
                continue;
            }
            result.append(Character.toUpperCase(token.charAt(0)));
            if (token.length() > 1) {
                result.append(token.substring(1));
            }
        }
        if (result.isEmpty()) {
            return "Test";
        }
        if (!Character.isJavaIdentifierStart(result.charAt(0))) {
            return "Test" + result;
        }
        return result.toString();
    }

    private static byte[] resolveApplicationProperties(List<Path> testFiles, String fileName) throws IOException {
        Set<Path> candidates = new LinkedHashSet<>();
        candidates.add(Paths.get("").toAbsolutePath().normalize().resolve(fileName));
        for (Path source : testFiles) {
            if (source.getParent() != null) {
                candidates.add(source.getParent().toAbsolutePath().normalize().resolve(fileName));
            }
        }
        for (Path candidate : candidates) {
            if (Files.isRegularFile(candidate)) {
                return Files.readAllBytes(candidate);
            }
        }
        return ("# Citrus test configuration\n"
                + CitrusSettings.DEFAULT_MESSAGE_TYPE_PROPERTY + "=JSON\n").getBytes(StandardCharsets.UTF_8);
    }

    private static void planSupportingFile(Path target, byte[] content, Path exportDir,
                                           boolean clean, List<PlannedFile> plan) {
        if (Files.exists(target) && !clean) {
            return;
        }
        plan.add(new PlannedFile(target, content, displayPath(exportDir, target)));
    }

    private static String log4j2Content() {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <Configuration status="WARN">
                  <Appenders>
                    <Console name="Console" target="SYSTEM_OUT">
                      <PatternLayout pattern="%d{HH:mm:ss.SSS} [%t] %-5level %logger{36} - %msg%n"/>
                    </Console>
                  </Appenders>
                  <Loggers>
                    <Root level="info">
                      <AppenderRef ref="Console"/>
                    </Root>
                  </Loggers>
                </Configuration>
                """;
    }

    private static String displayPath(Path exportDir, Path target) {
        return exportDir.relativize(target.toAbsolutePath().normalize()).toString().replace('\\', '/');
    }

    private static void writeFile(PlannedFile file) throws IOException {
        if (file.target().getParent() != null) {
            Files.createDirectories(file.target().getParent());
        }
        Files.write(file.target(), file.content());
    }

    private static void deleteRecursively(Path directory) throws IOException {
        if (!Files.exists(directory)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(directory)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        }
    }

    private static String generatePom(Gav gav, String projectName, String citrusVersion,
                                      List<PomMerger.Dependency> dependencies, String runtime) {
        StringBuilder pom = new StringBuilder();
        pom.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        pom.append("<project xmlns=\"http://maven.apache.org/POM/4.0.0\"\n");
        pom.append("         xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\"\n");
        pom.append("         xsi:schemaLocation=\"http://maven.apache.org/POM/4.0.0 http://maven.apache.org/xsd/maven-4.0.0.xsd\">\n");
        pom.append("  <modelVersion>4.0.0</modelVersion>\n\n");
        pom.append("  <groupId>").append(xml(gav.groupId())).append("</groupId>\n");
        pom.append("  <artifactId>").append(xml(gav.artifactId())).append("</artifactId>\n");
        pom.append("  <version>").append(xml(gav.version())).append("</version>\n");
        pom.append("  <packaging>jar</packaging>\n");
        pom.append("  <name>").append(xml(projectName)).append("</name>\n\n");
        pom.append("  <properties>\n");
        pom.append("    <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>\n");
        pom.append("    <maven.compiler.release>21</maven.compiler.release>\n");
        pom.append("    <citrus.version>").append(xml(citrusVersion)).append("</citrus.version>\n");
        if ("quarkus".equals(runtime)) {
            pom.append("    <quarkus.platform.version>").append(QUARKUS_PLATFORM_VERSION).append("</quarkus.platform.version>\n");
        }
        pom.append("  </properties>\n\n");
        pom.append("  <dependencyManagement>\n");
        pom.append("    <dependencies>\n");
        pom.append("      <dependency>\n");
        pom.append("        <groupId>org.citrusframework</groupId>\n");
        pom.append("        <artifactId>citrus-bom</artifactId>\n");
        pom.append("        <version>${citrus.version}</version>\n");
        pom.append("        <type>pom</type>\n");
        pom.append("        <scope>import</scope>\n");
        pom.append("      </dependency>\n");
        if ("quarkus".equals(runtime)) {
            pom.append("      <dependency>\n");
            pom.append("        <groupId>io.quarkus</groupId>\n");
            pom.append("        <artifactId>quarkus-bom</artifactId>\n");
            pom.append("        <version>").append(QUARKUS_PLATFORM_VERSION).append("</version>\n");
            pom.append("        <type>pom</type>\n");
            pom.append("        <scope>import</scope>\n");
            pom.append("      </dependency>\n");
        }
        pom.append("    </dependencies>\n");
        pom.append("  </dependencyManagement>\n\n");
        pom.append("  <dependencies>\n");
        for (PomMerger.Dependency dependency : dependencies) {
            pom.append("    <dependency>\n");
            pom.append("      <groupId>").append(xml(dependency.groupId())).append("</groupId>\n");
            pom.append("      <artifactId>").append(xml(dependency.artifactId())).append("</artifactId>\n");
            if (StringUtils.hasText(dependency.version())) {
                pom.append("      <version>").append(xml(dependency.version())).append("</version>\n");
            }
            if (StringUtils.hasText(dependency.type())) {
                pom.append("      <type>").append(xml(dependency.type())).append("</type>\n");
            }
            if (StringUtils.hasText(dependency.classifier())) {
                pom.append("      <classifier>").append(xml(dependency.classifier())).append("</classifier>\n");
            }
            if (StringUtils.hasText(dependency.scope())) {
                pom.append("      <scope>").append(xml(dependency.scope())).append("</scope>\n");
            }
            pom.append("    </dependency>\n");
        }
        pom.append("  </dependencies>\n\n");
        pom.append("  <build>\n");
        pom.append("    <plugins>\n");
        if ("quarkus".equals(runtime)) {
            pom.append("      <plugin>\n");
            pom.append("        <groupId>io.quarkus</groupId>\n");
            pom.append("        <artifactId>quarkus-maven-plugin</artifactId>\n");
            pom.append("        <version>").append(QUARKUS_PLUGIN_VERSION).append("</version>\n");
            pom.append("        <extensions>true</extensions>\n");
            pom.append("        <executions>\n");
            pom.append("          <execution>\n");
            pom.append("            <goals>\n");
            pom.append("              <goal>build</goal>\n");
            pom.append("              <goal>generate-code</goal>\n");
            pom.append("              <goal>generate-code-tests</goal>\n");
            pom.append("            </goals>\n");
            pom.append("          </execution>\n");
            pom.append("        </executions>\n");
            pom.append("      </plugin>\n");
        }
        pom.append("      <plugin>\n");
        pom.append("        <groupId>org.apache.maven.plugins</groupId>\n");
        pom.append("        <artifactId>maven-surefire-plugin</artifactId>\n");
        pom.append("        <version>").append(MAVEN_PLUGIN_VERSION).append("</version>\n");
        pom.append("      </plugin>\n");
        pom.append("      <plugin>\n");
        pom.append("        <groupId>org.apache.maven.plugins</groupId>\n");
        pom.append("        <artifactId>maven-failsafe-plugin</artifactId>\n");
        pom.append("        <version>").append(MAVEN_PLUGIN_VERSION).append("</version>\n");
        pom.append("        <executions>\n");
        pom.append("          <execution>\n");
        pom.append("            <id>integration-tests</id>\n");
        pom.append("            <goals>\n");
        pom.append("              <goal>integration-test</goal>\n");
        pom.append("              <goal>verify</goal>\n");
        pom.append("            </goals>\n");
        pom.append("          </execution>\n");
        pom.append("        </executions>\n");
        pom.append("      </plugin>\n");
        pom.append("    </plugins>\n");
        pom.append("  </build>\n");
        pom.append("</project>\n");
        return pom.toString();
    }

    private static List<String> createPomSummary(String citrusVersion, List<PomMerger.Dependency> dependencies, String runtime) {
        List<String> lines = new ArrayList<>();
        lines.add("+ dependencyManagement: org.citrusframework:citrus-bom:%s".formatted(citrusVersion));
        if ("quarkus".equals(runtime)) {
            lines.add("+ dependencyManagement: io.quarkus:quarkus-bom:%s".formatted(QUARKUS_PLATFORM_VERSION));
        }
        lines.add("+ property: citrus.version=%s".formatted(citrusVersion));
        for (PomMerger.Dependency dependency : dependencies) {
            String scopeSuffix = StringUtils.hasText(dependency.scope()) ? " (%s)".formatted(dependency.scope()) : "";
            lines.add("+ dependency: %s:%s%s".formatted(dependency.groupId(), dependency.artifactId(), scopeSuffix));
        }
        if ("quarkus".equals(runtime)) {
            lines.add("+ plugin: io.quarkus:quarkus-maven-plugin");
        }
        lines.add("+ plugin: maven-failsafe-plugin");
        return lines;
    }

    private static String xml(String value) {
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }

    private record PlannedFile(Path target, byte[] content, String displayPath) {
        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof PlannedFile that)) {
                return false;
            }
            return target.equals(that.target)
                    && Arrays.equals(content, that.content)
                    && displayPath.equals(that.displayPath);
        }

        @Override
        public int hashCode() {
            int result = target.hashCode();
            result = 31 * result + Arrays.hashCode(content);
            result = 31 * result + displayPath.hashCode();
            return result;
        }
    }

    private record Gav(String groupId, String artifactId, String version) {
    }
}
