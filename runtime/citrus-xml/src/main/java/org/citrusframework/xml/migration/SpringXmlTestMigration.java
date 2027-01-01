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

package org.citrusframework.xml.migration;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.ErrorListener;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Templates;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerConfigurationException;
import javax.xml.transform.TransformerException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMResult;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import javax.xml.transform.stream.StreamSource;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.io.StringWriter;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import org.citrusframework.exceptions.CitrusRuntimeException;
import org.w3c.dom.Attr;
import org.w3c.dom.Comment;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.w3c.dom.Text;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;

/**
 * Migrates Spring bean XML test cases (citrus-spring test case schema) to the plain XML test DSL.
 * <p>
 * The migration uses an XSLT stylesheet to transform the test case. Migrated tests keep the file name of the
 * Spring bean XML test so the default test source lookup of the XML test loader is able to find the test.
 * Templates that are defined in the Spring bean XML test source are migrated to separate template files
 * named after the source file and the template name (e.g. {@code MyTestIT-myTemplate.xml}).
 * <p>
 * The migration runs in one of two modes (see {@link Mode}): the full migration (default) produces plain XML tests,
 * the namespace migration only moves the test case and template elements to the namespace of the plain XML DSL and
 * keeps the Spring bean XML envelope (e.g. beans and endpoints) as is.
 * <p>
 * Elements without a counterpart in the plain XML DSL are copied as is and marked with a migration warning comment so users are able to
 * migrate these elements manually.
 * <p>
 * The class provides a main method so the migration is able to run from the command line:
 * <pre>
 * java org.citrusframework.xml.migration.SpringXmlTestMigration &lt;source&gt; &lt;target-directory&gt; [full|namespace]
 * </pre>
 * The source is either a single Spring bean XML test file or a directory that gets scanned recursively for Spring bean XML tests.
 * The optional third argument selects the migration mode (defaults to full).
 */
public class SpringXmlTestMigration {

    /**
     * Migration modes.
     * <ul>
     *     <li>{@link #FULL}: migrates the test case to the plain XML test DSL.</li>
     *     <li>{@link #NAMESPACE}: migrates only the test case and template elements to the namespace of the plain XML DSL
     *     and keeps the Spring bean XML.</li>
     * </ul>
     */
    public enum Mode {
        FULL, NAMESPACE;

        /**
         * Returns the mode with the given name (case insensitive).
         * @param value the name of the mode.
         * @return the mode.
         */
        public static Mode from(String value) {
            for (Mode mode : values()) {
                if (mode.name().equalsIgnoreCase(value)) {
                    return mode;
                }
            }

            throw new CitrusRuntimeException("Unknown migration mode '%s' (expected 'full' or 'namespace')".formatted(value));
        }
    }

    /** XSLT stylesheet performing the full migration */
    private static final String STYLESHEET = "org/citrusframework/xml/migration/spring-xml-test-migration.xsl";

    /** XSLT stylesheet performing the namespace migration */
    private static final String NAMESPACE_STYLESHEET = "org/citrusframework/xml/migration/spring-xml-namespace-migration.xsl";

    /** Prefix of the test case namespace added to the Spring bean XML root when the source does not declare it */
    private static final String TEST_NAMESPACE_PREFIX = "citrus-test";

    /** Stylesheet parameter selecting a template in the Spring bean XML source */
    private static final String TEMPLATE_PARAM = "template";

    /** Stylesheet parameter enabling the marker attributes that hold the namespace of unprefixed payload elements */
    private static final String NAMESPACE_FIXUP_PARAM = "namespaceFixup";

    /**
     * Namespace of the marker attributes. The JDK built-in XSLT processor generates prefixes for computed element names
     * without prefix and ignores an empty namespace, so the payload element names get fixed after the transformation.
     */
    private static final String NAMESPACE_FIXUP_NS = "urn:citrusframework:migration:namespace-fixup";
    private static final String NAMESPACE_FIXUP_ATTRIBUTE = "namespace";

    private static final String SPRING_BEANS_NS = "http://www.springframework.org/schema/beans";
    private static final String SPRING_TEST_NS = "http://www.citrusframework.org/schema/testcase";
    private static final String CUCUMBER_TESTCASE_NS = "http://www.citrusframework.org/schema/cucumber/testcase";

    private static final String XML_TESTCASE_NS = "http://citrusframework.org/schema/xml/testcase";
    private static final String XML_TESTCASE_SCHEMA = XML_TESTCASE_NS + "/citrus-testcase.xsd";
    private static final String XSI_NS = "http://www.w3.org/2001/XMLSchema-instance";
    private static final String SCHEMA_LOCATION = "schemaLocation";

    private static final String XML_DECLARATION = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>";
    private static final String XML_FILE_EXTENSION = ".xml";

    private static final Pattern WARNING_PATTERN = Pattern.compile("<!-- MIGRATION WARNING: (.*?) -->");
    private static final Pattern INVALID_FILE_NAME_CHARS = Pattern.compile("[^A-Za-z0-9._-]");

    /** Text with these characters is written as CDATA section for better readability */
    private static final Pattern MARKUP_CHARACTERS = Pattern.compile("[<>&]");

    private final Map<Mode, Templates> stylesheets;

    /** Elements that the stylesheet of a mode writes as CDATA sections in expanded name notation, e.g. {namespace}local-name */
    private final Map<Mode, Set<String>> cdataSectionElements;

    public SpringXmlTestMigration() {
        stylesheets = new EnumMap<>(Mode.class);
        cdataSectionElements = new EnumMap<>(Mode.class);
        for (Mode mode : Mode.values()) {
            String stylesheet = mode == Mode.NAMESPACE ? NAMESPACE_STYLESHEET : STYLESHEET;
            stylesheets.put(mode, loadStylesheet(stylesheet));
            cdataSectionElements.put(mode, Stream.of(stylesheets.get(mode).getOutputProperties()
                            .getProperty(OutputKeys.CDATA_SECTION_ELEMENTS, "").trim().split("\\s+"))
                    .filter(name -> !name.isEmpty())
                    .map(SpringXmlTestMigration::toExpandedName)
                    .collect(Collectors.toSet()));
        }
    }

    private static Templates loadStylesheet(String stylesheet) {
        ClassLoader classLoader = SpringXmlTestMigration.class.getClassLoader();
        URL stylesheetUrl = classLoader.getResource(stylesheet);
        if (stylesheetUrl == null) {
            throw new CitrusRuntimeException("Unable to find Spring XML test migration stylesheet: " + stylesheet);
        }

        try (InputStream xsl = stylesheetUrl.openStream()) {
            // use the JDK built-in XSLT processor so the migration output does not depend on other processors on the classpath
            TransformerFactory transformerFactory = TransformerFactory.newDefaultInstance();
            transformerFactory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);

            // secure processing denies access to external stylesheets, so imports get resolved from the classpath
            transformerFactory.setURIResolver((href, base) -> {
                try {
                    String baseLocation = base == null || base.isEmpty() ? stylesheetUrl.toString() : base;
                    URL url = resolveStylesheet(baseLocation, href);
                    try (InputStream imported = url.openStream()) {
                        return new StreamSource(new ByteArrayInputStream(imported.readAllBytes()), url.toString());
                    }
                } catch (IOException | IllegalArgumentException e) {
                    throw new CitrusRuntimeException("Failed to load imported Spring XML test migration stylesheet: " + href, e);
                }
            });
            return transformerFactory.newTemplates(new StreamSource(xsl, stylesheetUrl.toString()));
        } catch (IOException | TransformerConfigurationException e) {
            throw new CitrusRuntimeException("Failed to load Spring XML test migration stylesheet: " + stylesheet, e);
        }
    }

    /**
     * Resolves a stylesheet reference against the given base location.
     * The reference is resolved with plain string arithmetic because the base location of a classpath resource
     * may be an opaque {@code jar:} URI that {@link java.net.URI#resolve(String)} cannot resolve.
     * @param baseLocation the location of the stylesheet that declares the reference.
     * @param href the referenced stylesheet.
     * @return the resolved stylesheet location.
     */
    private static URL resolveStylesheet(String baseLocation, String href) throws MalformedURLException {
        URI reference = URI.create(href);
        if (reference.isAbsolute()) {
            return reference.toURL();
        }

        int separator = baseLocation.lastIndexOf('/');
        String resolved = separator < 0 ? href : baseLocation.substring(0, separator + 1) + href;
        return URI.create(resolved).toURL();
    }

    /**
     * Converts the given element name to the expanded name notation {namespace}local-name.
     * Processors report the CDATA section elements either in this notation or as namespace:local-name.
     */
    private static String toExpandedName(String name) {
        int separator = name.lastIndexOf(':');
        if (name.startsWith("{") || separator < 0) {
            return name;
        }

        return "{%s}%s".formatted(name.substring(0, separator), name.substring(separator + 1));
    }

    /**
     * Parses the command line arguments of the {@link #main(String[])} method.
     * @param args the command line arguments.
     * @return the requested migration mode or {@code null} when the argument count does not match the usage.
     */
    public static Mode cliMode(String[] args) {
        if (args != null && args.length == 2) {
            return Mode.FULL;
        }

        if (args != null && args.length == 3) {
            return Mode.from(args[2]);
        }

        return null;
    }

    /**
     * Main CLI method.
     * @param args the source file or directory, the target directory and optionally the migration mode ({@code full} or {@code namespace}).
     */
    public static void main(String[] args) {
        Mode mode = null;
        try {
            mode = cliMode(args);
        } catch (CitrusRuntimeException e) {
            System.err.println(e.getMessage());
        }

        if (mode == null) {
            System.err.println("Usage: SpringXmlTestMigration <source> <target-directory> [full|namespace]");
            System.err.println("  <source>            Spring bean XML test file or directory to scan recursively for Spring bean XML tests");
            System.err.println("  <target-directory>  directory to write the migrated tests to");
            System.err.println("  <mode>              full (default): migrate to the plain XML test DSL,");
            System.err.println("                      namespace: keep the Spring bean XML and move test cases to the namespace of the plain XML test DSL");
            System.exit(1);
            return;
        }

        MigrationResult result = new SpringXmlTestMigration().migrate(Path.of(args[0]), Path.of(args[1]), mode);

        for (MigratedFile migrated : result.migrated()) {
            System.out.printf("Migrated %s -> %s%n", migrated.source(), migrated.target());
            migrated.warnings().forEach(warning -> System.out.printf("  WARNING: %s%n", warning));
        }

        for (FailedFile failed : result.failed()) {
            System.err.printf("Failed to migrate %s: %s%n", failed.source(), failed.error());
        }

        System.out.printf("Migrated %d file(s), skipped %d file(s), failed %d file(s)%n",
                result.migrated().size(), result.skipped().size(), result.failed().size());

        if (!result.failed().isEmpty()) {
            System.exit(1);
        }
    }

    /**
     * Migrates the given Spring bean XML test file or all Spring bean XML tests in the given directory and its subdirectories.
     * The migrated tests are written to the target directory keeping the relative directory structure of the source directory.
     * XML files that are not Spring bean XML tests or templates (e.g. Spring bean configuration files) are skipped.
     * @param source Spring bean XML test file or directory.
     * @param targetDirectory directory to write the migrated plain XML tests to.
     * @return the migration result.
     */
    public MigrationResult migrate(Path source, Path targetDirectory) {
        return migrate(source, targetDirectory, Mode.FULL);
    }

    /**
     * Migrates the given Spring bean XML test file or all Spring bean XML tests in the given directory and its subdirectories
     * using the given migration mode. The migrated tests are written to the target directory keeping the relative directory
     * structure of the source directory. XML files that are not Spring bean XML tests or templates (e.g. Spring bean
     * configuration files) are skipped.
     * Cucumber step definition files without a test case or template are also skipped in {@link Mode#FULL} mode; migrate them with {@link Mode#NAMESPACE} mode instead.
     * @param source Spring bean XML test file or directory.
     * @param targetDirectory directory to write the migrated tests to.
     * @param mode the migration mode.
     * @return the migration result.
     */
    public MigrationResult migrate(Path source, Path targetDirectory, Mode mode) {
        Objects.requireNonNull(mode, "Missing migration mode");
        if (!Files.exists(source)) {
            throw new CitrusRuntimeException("Spring XML test source does not exist: " + source);
        }

        Path sourcePath = source.toAbsolutePath().normalize();
        Path sourceDirectory = Files.isDirectory(sourcePath) ? sourcePath : sourcePath.getParent();
        if (sourceDirectory.equals(targetDirectory.toAbsolutePath().normalize())) {
            throw new CitrusRuntimeException("Target directory must not be the source directory: " + targetDirectory);
        }

        List<Path> sourceFiles;
        if (Files.isDirectory(sourcePath)) {
            try (Stream<Path> files = Files.walk(sourcePath)) {
                sourceFiles = files.filter(Files::isRegularFile)
                        .filter(file -> file.getFileName().toString().endsWith(XML_FILE_EXTENSION))
                        .sorted(Comparator.comparing(file -> sourcePath.relativize(file).toString().replace(File.separatorChar, '/')))
                        .toList();
            } catch (IOException e) {
                throw new CitrusRuntimeException("Failed to read Spring XML test sources from directory: " + source, e);
            }
        } else {
            sourceFiles = List.of(sourcePath);
        }

        List<MigratedFile> migrated = new ArrayList<>();
        List<Path> skipped = new ArrayList<>();
        List<FailedFile> failed = new ArrayList<>();
        for (Path sourceFile : sourceFiles) {
            Path targetFileDirectory = targetDirectory.resolve(sourceDirectory.relativize(sourceFile.getParent()).toString());
            try {
                Document document;
                try (InputStream sourceStream = Files.newInputStream(sourceFile)) {
                    document = parse(new InputSource(sourceStream));
                }

                if (!isSpringXmlTest(document) || (mode == Mode.FULL && isCucumberStepsOnly(document))) {
                    skipped.add(sourceFile);
                    continue;
                }

                migrated.addAll(migrate(document, sourceFile, targetFileDirectory, mode));
            } catch (IOException | CitrusRuntimeException e) {
                failed.add(new FailedFile(sourceFile, e.getMessage()));
            }
        }

        return new MigrationResult(migrated, skipped, failed);
    }

    /**
     * Migrates the test case in the given Spring bean XML test source to the plain XML test DSL.
     * @param springXmlTest the Spring bean XML test source.
     * @return the plain XML test.
     */
    public String migrateTest(String springXmlTest) {
        return migrateTest(springXmlTest, Mode.FULL);
    }

    /**
     * Migrates the test case in the given Spring bean XML test source using the given migration mode.
     * @param springXmlTest the Spring bean XML test source.
     * @param mode the migration mode.
     * @return the migrated XML test source.
     */
    public String migrateTest(String springXmlTest, Mode mode) {
        return transform(parse(new InputSource(new StringReader(springXmlTest))), null, Objects.requireNonNull(mode, "Missing migration mode"));
    }

    /**
     * Migrates the template with the given name in the Spring bean XML source to the plain XML template DSL.
     * @param springXml the Spring bean XML source defining the template.
     * @param templateName the name of the template to migrate.
     * @return the plain XML template.
     */
    public String migrateTemplate(String springXml, String templateName) {
        return transform(parse(new InputSource(new StringReader(springXml))), Objects.requireNonNull(templateName, "Missing template name"), Mode.FULL);
    }

    /**
     * Extracts the migration warnings from the given migrated plain XML test or template.
     * @param migrated the migrated plain XML source.
     * @return the list of migration warnings.
     */
    public static List<String> getWarnings(String migrated) {
        List<String> warnings = new ArrayList<>();
        Matcher matcher = WARNING_PATTERN.matcher(migrated);
        while (matcher.find()) {
            warnings.add(matcher.group(1));
        }
        return warnings;
    }

    private List<MigratedFile> migrate(Document document, Path sourceFile, Path targetDirectory, Mode mode) throws IOException {
        String fileName = sourceFile.getFileName().toString();
        String baseName = fileName.substring(0, fileName.length() - XML_FILE_EXTENSION.length());

        // the namespace migration keeps the Spring bean XML envelope, so templates stay in the file of their test case
        if (mode == Mode.NAMESPACE) {
            String migratedXml = transform(document, null, mode);
            Path targetFile = targetDirectory.resolve(fileName);
            Files.createDirectories(targetDirectory);
            Files.writeString(targetFile, migratedXml, StandardCharsets.UTF_8);
            return List.of(new MigratedFile(sourceFile, targetFile, getWarnings(migratedXml)));
        }

        // migrate the test and all templates before writing any file, so a failure does not leave a partial migration
        Map<Path, String> migrated = new LinkedHashMap<>();
        if (document.getElementsByTagNameNS(SPRING_TEST_NS, "testcase").getLength() > 0) {
            migrated.put(targetDirectory.resolve(fileName), transform(document, null, Mode.FULL));
        }

        NodeList templates = document.getElementsByTagNameNS(SPRING_TEST_NS, "template");
        for (int i = 0; i < templates.getLength(); i++) {
            String templateName = ((Element) templates.item(i)).getAttribute("name");
            String templateFileName = baseName + "-" + INVALID_FILE_NAME_CHARS.matcher(templateName).replaceAll("_") + XML_FILE_EXTENSION;
            migrated.put(targetDirectory.resolve(templateFileName), transform(document, templateName, Mode.FULL));
        }

        List<MigratedFile> migratedFiles = new ArrayList<>();
        for (Map.Entry<Path, String> entry : migrated.entrySet()) {
            Files.createDirectories(entry.getKey().getParent());
            Files.writeString(entry.getKey(), entry.getValue(), StandardCharsets.UTF_8);
            migratedFiles.add(new MigratedFile(sourceFile, entry.getKey(), getWarnings(entry.getValue())));
        }

        return migratedFiles;
    }

    private String transform(Document document, String templateName, Mode mode) {
        if (templateName == null) {
            int testCases = document.getElementsByTagNameNS(SPRING_TEST_NS, "testcase").getLength();
            if (mode == Mode.NAMESPACE) {
                if (testCases == 0 && document.getElementsByTagNameNS(SPRING_TEST_NS, "template").getLength() == 0
                        && document.getElementsByTagNameNS(CUCUMBER_TESTCASE_NS, "step").getLength() == 0) {
                    throw new CitrusRuntimeException("Spring XML test source must define a test case, a template or a Cucumber step definition");
                }
            } else if (testCases != 1) {
                throw new CitrusRuntimeException("Spring XML test source must define exactly one test case, but found %d".formatted(testCases));
            }
        } else {
            long templates = countTemplates(document, templateName);
            if (templates == 0) {
                throw new CitrusRuntimeException("Unable to find template '%s' in Spring XML test source".formatted(templateName));
            } else if (templates > 1) {
                throw new CitrusRuntimeException("Spring XML test source defines template '%s' more than once".formatted(templateName));
            }
        }

        try {
            Transformer transformer = stylesheets.get(mode).newTransformer();
            transformer.setErrorListener(new MigrationErrorListener());
            transformer.setParameter(NAMESPACE_FIXUP_PARAM, NAMESPACE_FIXUP_NS);
            if (templateName != null) {
                transformer.setParameter(TEMPLATE_PARAM, templateName);
            }

            DOMResult result = new DOMResult();
            transformer.transform(new DOMSource(document), result);
            return serialize((Document) result.getNode(), mode, document.getDocumentElement());
        } catch (TransformerException e) {
            throw new CitrusRuntimeException("Failed to migrate Spring XML test: " + e.getMessage(), e);
        }
    }

    /**
     * Serializes the migrated document with indentation. As the output settings of the stylesheet do not apply to DOM results,
     * the text of the stylesheet's CDATA section elements is converted to CDATA sections before serialization
     * when the text contains markup characters.
     */
    private String serialize(Document migrated, Mode mode, Element sourceRoot) throws TransformerException {
        Element root = migrated.getDocumentElement();
        if (mode == Mode.NAMESPACE) {
            migrateRootNamespace(migrated, root, sourceRoot);
        }
        postProcess(migrated, root, mode);

        StringBuilder xml = new StringBuilder(XML_DECLARATION).append(System.lineSeparator());
        for (Node node = migrated.getFirstChild(); node != root; node = node.getNextSibling()) {
            if (node instanceof Comment comment) {
                xml.append("<!--").append(comment.getData()).append("-->").append(System.lineSeparator());
            }
        }

        Transformer serializer = TransformerFactory.newDefaultInstance().newTransformer();
        serializer.setOutputProperty(OutputKeys.ENCODING, StandardCharsets.UTF_8.name());
        serializer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes");
        serializer.setOutputProperty(OutputKeys.INDENT, "yes");
        serializer.setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "2");

        StringWriter writer = new StringWriter();
        serializer.transform(new DOMSource(root), new StreamResult(writer));
        return xml.append(writer.toString().strip()).append(System.lineSeparator()).toString();
    }

    /**
     * Fixes the names of unprefixed payload elements with the namespace from the marker attribute,
     * removes the marker attributes and creates the CDATA sections.
     */
    private void postProcess(Document document, Element element, Mode mode) {
        Element processed = element;

        Attr fixup = element.getAttributeNodeNS(NAMESPACE_FIXUP_NS, NAMESPACE_FIXUP_ATTRIBUTE);
        if (fixup != null) {
            element.removeAttributeNode(fixup);

            String namespace = fixup.getValue();
            String generatedPrefix = element.getPrefix();
            if (generatedPrefix != null && namespace.equals(element.getAttributeNS(XMLConstants.XMLNS_ATTRIBUTE_NS_URI, generatedPrefix))) {
                element.removeAttributeNS(XMLConstants.XMLNS_ATTRIBUTE_NS_URI, generatedPrefix);
            }

            processed = (Element) document.renameNode(element, namespace.isEmpty() ? null : namespace, element.getLocalName());
        }

        NamedNodeMap attributes = processed.getAttributes();
        for (int i = attributes.getLength() - 1; i >= 0; i--) {
            Attr attribute = (Attr) attributes.item(i);
            if (XMLConstants.XMLNS_ATTRIBUTE_NS_URI.equals(attribute.getNamespaceURI()) && NAMESPACE_FIXUP_NS.equals(attribute.getValue())) {
                processed.removeAttributeNode(attribute);
            }
        }

        if (cdataSectionElements.get(mode).contains("{%s}%s".formatted(processed.getNamespaceURI(), processed.getLocalName()))
                && processed.getChildNodes().getLength() == 1 && processed.getFirstChild() instanceof Text text
                && MARKUP_CHARACTERS.matcher(text.getData()).find()) {
            processed.replaceChild(document.createCDATASection(text.getData()), text);
        }

        for (Node child = processed.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (child instanceof Element childElement) {
                postProcess(document, childElement, mode);
            }
        }
    }

    /**
     * Moves the namespace declarations of the Spring bean XML root to the test case namespace of the plain XML DSL:
     * the declarations of the source root are written again in source order, declarations of the legacy test case namespace
     * keep their prefix and get the new namespace URI, a missing declaration is added with the prefix
     * {@value #TEST_NAMESPACE_PREFIX}. The schema location of the legacy test case namespace gets replaced.
     * Test case elements that the stylesheet created without a prefix get the prefix of the declaration
     * when the test case namespace is not the default namespace of the root.
     * <p>
     * The XSLT processor records namespace declarations as attributes on each element it creates, so the result gets
     * declarations that are redundant to the root declarations removed again. Declarations inside payloads are kept.
     */
    private static void migrateRootNamespace(Document document, Element root, Element sourceRoot) {
        Map<String, String> declarations = new LinkedHashMap<>();
        NamedNodeMap sourceAttributes = sourceRoot.getAttributes();
        for (int i = 0; i < sourceAttributes.getLength(); i++) {
            Attr attribute = (Attr) sourceAttributes.item(i);
            if (isNamespaceDeclaration(attribute)) {
                String prefix = XMLConstants.XMLNS_ATTRIBUTE.equals(attribute.getName()) ? "" : attribute.getName().substring(XMLConstants.XMLNS_ATTRIBUTE.length() + 1);
                String namespace = SPRING_TEST_NS.equals(attribute.getValue()) ? XML_TESTCASE_NS : attribute.getValue();
                declarations.put(prefix, namespace);
            }
        }

        if (!declarations.containsValue(XML_TESTCASE_NS)) {
            declarations.put(TEST_NAMESPACE_PREFIX, XML_TESTCASE_NS);
        }

        boolean defaultNamespace = XML_TESTCASE_NS.equals(declarations.get(""));
        removeRedundantDeclarations(document, root, declarations, true);

        // declarations of legacy module test case namespaces are dropped when no migrated element or attribute uses
        // the namespace anymore (e.g. all module actions got converted), including their schema location entries
        Set<String> usedNamespaces = collectUsedNamespaces(root);
        Set<String> droppedNamespaces = declarations.values().stream()
                .filter(namespace -> isLegacyModuleTestcaseNamespace(namespace) && !usedNamespaces.contains(namespace))
                .collect(Collectors.toSet());
        // the XSLT processor generates a prefix for an unprefixed root element, restore the original name
        if (sourceRoot.getPrefix() == null) {
            document.renameNode(root, root.getNamespaceURI(), root.getLocalName());
        }
        for (Map.Entry<String, String> declaration : declarations.entrySet()) {
            if (droppedNamespaces.contains(declaration.getValue())) {
                continue;
            }
            root.setAttributeNS(XMLConstants.XMLNS_ATTRIBUTE_NS_URI, XMLConstants.XMLNS_ATTRIBUTE + (declaration.getKey().isEmpty() ? "" : ":" + declaration.getKey()), declaration.getValue());
        }

        String testPrefix = null;
        if (!defaultNamespace) {
            for (Map.Entry<String, String> declaration : declarations.entrySet()) {
                if (XML_TESTCASE_NS.equals(declaration.getValue())) {
                    testPrefix = declaration.getKey();
                    break;
                }
            }
            useTestPrefix(document, root, testPrefix);
            if (declarations.get("") != null && !declarations.get("").isEmpty()
                    && !droppedNamespaces.contains(declarations.get(""))) {
                restoreDefaultNamespace(document, root, declarations);
            }
        }

        // the stylesheet does not copy the schema location of the root, so take it from the source
        List<String> entries = new ArrayList<>(Arrays.asList(sourceRoot.getAttributeNS(XSI_NS, SCHEMA_LOCATION).trim().split("\\s+")));
        entries.removeIf(String::isEmpty);
        boolean replaced = false;
        for (int i = 0; i + 1 < entries.size(); i += 2) {
            if (SPRING_TEST_NS.equals(entries.get(i))) {
                entries.set(i, XML_TESTCASE_NS);
                entries.set(i + 1, XML_TESTCASE_SCHEMA);
                replaced = true;
            }
        }
        if (!replaced) {
            entries.add(XML_TESTCASE_NS);
            entries.add(XML_TESTCASE_SCHEMA);
        }
        for (int i = entries.size() - 2; i >= 0; i -= 2) {
            if (droppedNamespaces.contains(entries.get(i))) {
                entries.subList(i, i + 2).clear();
            }
        }

        String xsiPrefix = "xsi";
        for (Map.Entry<String, String> declaration : declarations.entrySet()) {
            if (XSI_NS.equals(declaration.getValue()) && !declaration.getKey().isEmpty()) {
                xsiPrefix = declaration.getKey();
                break;
            }
        }
        if (!declarations.containsValue(XSI_NS)) {
            root.setAttributeNS(XMLConstants.XMLNS_ATTRIBUTE_NS_URI, XMLConstants.XMLNS_ATTRIBUTE + ":xsi", XSI_NS);
        }
        root.setAttributeNS(XSI_NS, xsiPrefix + ":" + SCHEMA_LOCATION, String.join(" ", entries));
    }

    /**
     * Legacy module test case namespaces declared by the module test case handlers
     * (e.g. {@code http://www.citrusframework.org/schema/jms/testcase}), excluding the core test case namespace
     * which gets replaced by the XML test case namespace and the XML test case namespace itself.
     */
    private static boolean isLegacyModuleTestcaseNamespace(String namespace) {
        return namespace != null
                && !SPRING_TEST_NS.equals(namespace)
                && !XML_TESTCASE_NS.equals(namespace)
                && (namespace.startsWith("http://www.citrusframework.org/schema/")
                        || namespace.startsWith("http://citrusframework.org/schema/"))
                && namespace.endsWith("/testcase");
    }

    private static Set<String> collectUsedNamespaces(Element element) {
        Set<String> namespaces = new HashSet<>();
        collectUsedNamespaces(element, namespaces);
        return namespaces;
    }

    private static void collectUsedNamespaces(Element element, Set<String> namespaces) {
        if (element.getNamespaceURI() != null && !element.getNamespaceURI().isEmpty()) {
            namespaces.add(element.getNamespaceURI());
        }
        NamedNodeMap attributes = element.getAttributes();
        for (int i = 0; i < attributes.getLength(); i++) {
            Attr attribute = (Attr) attributes.item(i);
            if (attribute.getNamespaceURI() != null && !attribute.getNamespaceURI().isEmpty()
                    && !XMLConstants.XMLNS_ATTRIBUTE_NS_URI.equals(attribute.getNamespaceURI())) {
                namespaces.add(attribute.getNamespaceURI());
            }
        }
        for (Node child = element.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (child instanceof Element childElement) {
                collectUsedNamespaces(childElement, namespaces);
            }
        }
    }

    private static boolean isNamespaceDeclaration(Attr attribute) {
        return XMLConstants.XMLNS_ATTRIBUTE.equals(attribute.getName()) || attribute.getName().startsWith(XMLConstants.XMLNS_ATTRIBUTE + ":");
    }

    private static void removeRedundantDeclarations(Document document, Element element, Map<String, String> declarations, boolean root) {
        NamedNodeMap attributes = element.getAttributes();
        for (int i = attributes.getLength() - 1; i >= 0; i--) {
            Attr attribute = (Attr) attributes.item(i);
            if (!isNamespaceDeclaration(attribute)) {
                continue;
            }

            String prefix = XMLConstants.XMLNS_ATTRIBUTE.equals(attribute.getName()) ? "" : attribute.getName().substring(XMLConstants.XMLNS_ATTRIBUTE.length() + 1);
            if (root || SPRING_TEST_NS.equals(attribute.getValue()) || declarations.containsValue(attribute.getValue())
                    || declarations.containsKey(prefix)) {
                element.removeAttributeNode(attribute);
            }
        }

        for (Node child = element.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (child instanceof Element childElement) {
                removeRedundantDeclarations(document, childElement, declarations, false);
            }
        }
    }

    private static void useTestPrefix(Document document, Element element, String testPrefix) {
        if (XML_TESTCASE_NS.equals(element.getNamespaceURI()) && element.getPrefix() == null) {
            document.renameNode(element, XML_TESTCASE_NS, testPrefix + ":" + element.getLocalName());
        }

        for (Node child = element.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (child instanceof Element childElement) {
                useTestPrefix(document, childElement, testPrefix);
            }
        }
    }

    /**
     * The XSLT processor generates prefixes for elements without prefix when the default namespace of the source
     * root is not the test case namespace. Restores the unprefixed names of elements in the default namespace.
     */
    private static void restoreDefaultNamespace(Document document, Element element, Map<String, String> declarations) {
        String defaultNamespace = declarations.get("");
        String prefix = element.getPrefix();
        if (prefix != null && !declarations.containsKey(prefix) && defaultNamespace.equals(element.getNamespaceURI())) {
            document.renameNode(element, defaultNamespace, element.getLocalName());
        }
        for (Node child = element.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (child instanceof Element childElement) {
                restoreDefaultNamespace(document, childElement, declarations);
            }
        }
    }

    private static long countTemplates(Document document, String templateName) {
        NodeList templates = document.getElementsByTagNameNS(SPRING_TEST_NS, "template");
        return IntStream.range(0, templates.getLength())
                .mapToObj(i -> (Element) templates.item(i))
                .filter(template -> templateName.equals(template.getAttribute("name")))
                .count();
    }

    private static boolean isCucumberStepsOnly(Document document) {
        return document.getElementsByTagNameNS(SPRING_TEST_NS, "testcase").getLength() == 0
                && document.getElementsByTagNameNS(SPRING_TEST_NS, "template").getLength() == 0
                && document.getElementsByTagNameNS(CUCUMBER_TESTCASE_NS, "step").getLength() > 0;
    }

    private static boolean isSpringXmlTest(Document document) {
        Element root = document.getDocumentElement();
        return SPRING_BEANS_NS.equals(root.getNamespaceURI()) && "beans".equals(root.getLocalName())
                && (root.getElementsByTagNameNS(SPRING_TEST_NS, "testcase").getLength() > 0
                    || root.getElementsByTagNameNS(SPRING_TEST_NS, "template").getLength() > 0
                    || root.getElementsByTagNameNS(CUCUMBER_TESTCASE_NS, "step").getLength() > 0);
    }

    private static Document parse(InputSource source) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newDefaultInstance();
            factory.setNamespaceAware(true);
            factory.setCoalescing(true);
            factory.setExpandEntityReferences(false);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);

            DocumentBuilder builder = factory.newDocumentBuilder();
            builder.setErrorHandler(new DefaultHandler());
            return builder.parse(source);
        } catch (ParserConfigurationException | SAXException | IOException e) {
            throw new CitrusRuntimeException("Failed to parse Spring XML test source: " + e.getMessage(), e);
        }
    }

    /**
     * Error listener raising transformation errors as exceptions instead of printing them to the console.
     */
    private static class MigrationErrorListener implements ErrorListener {
        @Override
        public void warning(TransformerException exception) {
            // ignore warnings
        }

        @Override
        public void error(TransformerException exception) throws TransformerException {
            throw exception;
        }

        @Override
        public void fatalError(TransformerException exception) throws TransformerException {
            throw exception;
        }
    }

    /**
     * Result of a migration run.
     * @param migrated the migrated tests and templates.
     * @param skipped the XML files that are not Spring bean XML tests.
     * @param failed the files that failed to migrate.
     */
    public record MigrationResult(List<MigratedFile> migrated, List<Path> skipped, List<FailedFile> failed) {
        public MigrationResult {
            migrated = List.copyOf(migrated);
            skipped = List.copyOf(skipped);
            failed = List.copyOf(failed);
        }
    }

    /**
     * Migrated test or template.
     * @param source the Spring bean XML source file.
     * @param target the migrated plain XML file.
     * @param warnings the migration warnings for elements that need to be migrated manually.
     */
    public record MigratedFile(Path source, Path target, List<String> warnings) {
        public MigratedFile {
            warnings = List.copyOf(warnings);
        }
    }

    /**
     * Spring bean XML source that failed to migrate.
     * @param source the Spring bean XML source file.
     * @param error the error message.
     */
    public record FailedFile(Path source, String error) {
    }
}
