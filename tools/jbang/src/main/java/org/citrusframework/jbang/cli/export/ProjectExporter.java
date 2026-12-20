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
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.citrusframework.jbang.cli.CitrusJBangMain;
import org.citrusframework.jbang.cli.Printer;
import org.citrusframework.jbang.cli.util.CodeAnalyzer;
import org.citrusframework.jbang.cli.util.DelegatingCodeAnalyzer;
import org.citrusframework.util.FileUtils;
import org.citrusframework.util.StringUtils;

public class ProjectExporter {

    private static final String CITRUS_GROUP = "org.citrusframework";
    private static final String JUNIT_JUPITER_VERSION = "6.1.3";
    private static final String MAVEN_PLUGIN_VERSION = "3.5.6";
    private static final Pattern PACKAGE_PATTERN = Pattern.compile("(?m)^(\\s*)package\\s+[a-zA-Z_][\\w.]*\\s*;.*$");
    private static final Pattern PACKAGE_DETECT_PATTERN = Pattern.compile("(?m)^\\s*package\\s+([a-zA-Z_][\\w.]*)\\s*;");

    public void export(ExportOptions options, Printer printer) throws IOException {
        Path exportDir = options.exportDir().toAbsolutePath().normalize();
        boolean createMode = options.createMode();
        Path pomPath = exportDir.resolve("pom.xml");

        String existingPom = null;
        PomMerger.ExistingPom existingInfo = null;
        if (!createMode) {
            existingPom = Files.readString(pomPath, StandardCharsets.UTF_8);
            existingInfo = PomMerger.inspect(existingPom);
        }

        Gav gav = parseGav(options.gav());
        Path testJavaDir;
        Path testResourceDir;
        String packageName;
        String projectName;
        if (createMode) {
            testJavaDir = exportDir.resolve("src/test/java");
            testResourceDir = exportDir.resolve("src/test/resources");
            packageName = StringUtils.hasText(options.packageName())
                    ? options.packageName().trim()
                    : sanitizePackage(gav.groupId() + ".tests");
            projectName = StringUtils.hasText(options.name()) ? options.name() : deriveProjectName(exportDir);
        } else {
            testJavaDir = resolvePath(exportDir, existingInfo.testSourceDirectory());
            testResourceDir = resolvePath(exportDir, existingInfo.testResourceDirectory());
            packageName = StringUtils.hasText(options.packageName())
                    ? options.packageName().trim()
                    : detectExistingPackage(testJavaDir, existingInfo.groupId());
            projectName = StringUtils.hasText(options.name()) ? options.name() : deriveProjectName(exportDir);
        }

        Set<String> detectedModules = new LinkedHashSet<>();
        Set<String> detectedDependencies = new LinkedHashSet<>();
        scanTestFiles(options.testFiles(), detectedModules, detectedDependencies);

        List<PomMerger.Dependency> dependencies = new ArrayList<>();
        Set<String> dependencyKeys = new LinkedHashSet<>();
        addRuntimeDependencies(options.runtime(), dependencies, dependencyKeys);
        for (String module : detectedModules) {
            addDependency(dependencies, dependencyKeys, new PomMerger.Dependency(CITRUS_GROUP, normalizeModule(module), null, "test"));
        }
        for (String dependency : detectedDependencies) {
            addDependency(dependencies, dependencyKeys, parseDependency(dependency, options.citrusVersion()));
        }
        if (options.dependencies() != null) {
            for (String dependency : options.dependencies()) {
                if (StringUtils.hasText(dependency)) {
                    addDependency(dependencies, dependencyKeys, parseDependency(dependency.trim(), options.citrusVersion()));
                }
            }
        }

        List<PlannedFile> testFilePlan = new ArrayList<>();
        List<String> skippedFiles = new ArrayList<>();
        String packagePath = packageName.replace('.', '/');
        Set<Path> plannedTargets = new LinkedHashSet<>();
        for (Path source : options.testFiles()) {
            String fileName = source.getFileName().toString();
            String extension = FileUtils.getFileExtension(fileName).toLowerCase();
            boolean javaFile = "java".equals(extension);
            Path target = javaFile
                    ? testJavaDir.resolve(packagePath).resolve(fileName)
                    : testResourceDir.resolve(packagePath).resolve(fileName);
            if (!plannedTargets.add(target)) {
                continue;
            }
            String displayPath = displayPath(exportDir, target);
            if (Files.exists(target) && !options.clean()) {
                skippedFiles.add(displayPath);
                continue;
            }
            byte[] content;
            if (javaFile) {
                String javaSource = Files.readString(source, StandardCharsets.UTF_8);
                content = applyPackage(javaSource, packageName).getBytes(StandardCharsets.UTF_8);
            } else {
                content = Files.readAllBytes(source);
            }
            testFilePlan.add(new PlannedFile(target, content, displayPath));
        }

        List<PlannedFile> supportingPlan = new ArrayList<>();
        planSupportingFile(testResourceDir.resolve("citrus.properties"), citrusPropertiesContent(packageName),
                exportDir, options.clean(), supportingPlan);
        planSupportingFile(testResourceDir.resolve("log4j2-test.xml"), log4j2Content(),
                exportDir, options.clean(), supportingPlan);
        if ("spring-boot".equals(options.runtime()) || "quarkus".equals(options.runtime())) {
            planSupportingFile(testResourceDir.resolve("application.properties"),
                    "# Citrus %s test configuration\n".formatted(options.runtime()),
                    exportDir, options.clean(), supportingPlan);
        }

        String pomContent;
        List<String> pomSummaryLines;
        boolean writePom;
        if (createMode) {
            pomContent = generatePom(gav, projectName, options.citrusVersion(), dependencies);
            pomSummaryLines = createPomSummary(options.citrusVersion(), dependencies);
            writePom = true;
        } else {
            PomMerger merger = new PomMerger(existingPom, dependencies, options.citrusVersion());
            PomMerger.MergeResult mergeResult = merger.merge();
            pomContent = mergeResult.content();
            pomSummaryLines = mergeResult.summaryLines();
            writePom = mergeResult.changed();
        }

        if (!options.dryRun()) {
            if (createMode && options.clean()) {
                deleteRecursively(exportDir);
            }
            Files.createDirectories(exportDir);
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
        if (options.dryRun()) {
            summary.append("\nDry run: no files were written.\n");
        }
        printer.println(summary.toString().stripTrailing());
    }

    private void addRuntimeDependencies(String runtime, List<PomMerger.Dependency> dependencies, Set<String> keys) {
        switch (runtime) {
            case "junit5" -> {
                addDependency(dependencies, keys, new PomMerger.Dependency(CITRUS_GROUP, "citrus-junit-jupiter", null, "test"));
                addDependency(dependencies, keys, new PomMerger.Dependency("org.junit.jupiter", "junit-jupiter", JUNIT_JUPITER_VERSION, "test"));
            }
            case "spring-boot" -> {
                addDependency(dependencies, keys, new PomMerger.Dependency(CITRUS_GROUP, "citrus-spring-boot-starter-test", null, "test"));
                addDependency(dependencies, keys, new PomMerger.Dependency("org.junit.jupiter", "junit-jupiter", JUNIT_JUPITER_VERSION, "test"));
            }
            case "quarkus" -> {
                addDependency(dependencies, keys, new PomMerger.Dependency(CITRUS_GROUP, "citrus-quarkus", null, "test"));
                addDependency(dependencies, keys, new PomMerger.Dependency("org.junit.jupiter", "junit-jupiter", JUNIT_JUPITER_VERSION, "test"));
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
                .replace("${citrus.version}", citrusVersion);
        if (!resolved.contains(":")) {
            return new PomMerger.Dependency(CITRUS_GROUP, normalizeModule(resolved), null, "test");
        }
        String[] parts = resolved.split(":", -1);
        if (parts.length < 2 || !StringUtils.hasText(parts[0]) || !StringUtils.hasText(parts[1])) {
            throw new IllegalArgumentException("Invalid Maven dependency GAV: " + gav);
        }
        String version = parts.length > 2 && StringUtils.hasText(parts[2]) ? parts[2].trim() : null;
        String scope = parts.length > 3 && StringUtils.hasText(parts[3]) ? parts[3].trim() : "test";
        return new PomMerger.Dependency(parts[0].trim(), parts[1].trim(), version, scope);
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

    private static Path resolvePath(Path baseDir, String path) {
        Path resolved = Paths.get(path);
        return resolved.isAbsolute() ? resolved.normalize() : baseDir.resolve(resolved).normalize();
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

    private static void planSupportingFile(Path target, String content, Path exportDir, boolean clean, List<PlannedFile> plan) {
        if (Files.exists(target) && !clean) {
            return;
        }
        plan.add(new PlannedFile(target, content.getBytes(StandardCharsets.UTF_8), displayPath(exportDir, target)));
    }

    private static String citrusPropertiesContent(String packageName) {
        StringBuilder content = new StringBuilder();
        content.append("# Citrus test configuration\n");
        content.append("default.test.author=Unknown\n");
        if (StringUtils.hasText(packageName)) {
            content.append("default.test.package=").append(packageName).append('\n');
        }
        return content.toString();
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

    private static String generatePom(Gav gav, String projectName, String citrusVersion, List<PomMerger.Dependency> dependencies) {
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
        pom.append("  </properties>\n\n");
        pom.append("  <dependencyManagement>\n");
        pom.append("    <dependencies>\n");
        pom.append("      <dependency>\n");
        pom.append("        <groupId>org.citrusframework</groupId>\n");
        pom.append("        <artifactId>citrus-bom</artifactId>\n");
        pom.append("        <version>").append(xml(citrusVersion)).append("</version>\n");
        pom.append("        <type>pom</type>\n");
        pom.append("        <scope>import</scope>\n");
        pom.append("      </dependency>\n");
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
            if (StringUtils.hasText(dependency.scope())) {
                pom.append("      <scope>").append(xml(dependency.scope())).append("</scope>\n");
            }
            pom.append("    </dependency>\n");
        }
        pom.append("  </dependencies>\n\n");
        pom.append("  <build>\n");
        pom.append("    <plugins>\n");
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

    private static List<String> createPomSummary(String citrusVersion, List<PomMerger.Dependency> dependencies) {
        List<String> lines = new ArrayList<>();
        lines.add("+ dependencyManagement: org.citrusframework:citrus-bom:%s".formatted(citrusVersion));
        lines.add("+ property: citrus.version=%s".formatted(citrusVersion));
        for (PomMerger.Dependency dependency : dependencies) {
            String scopeSuffix = StringUtils.hasText(dependency.scope()) ? " (%s)".formatted(dependency.scope()) : "";
            lines.add("+ dependency: %s:%s%s".formatted(dependency.groupId(), dependency.artifactId(), scopeSuffix));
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
    }

    private record Gav(String groupId, String artifactId, String version) {
    }
}
