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

import java.io.StringReader;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;

import org.citrusframework.util.StringUtils;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

public class PomMerger {

    private static final String CITRUS_GROUP = "org.citrusframework";
    private static final String BOM_ARTIFACT = "citrus-bom";
    private static final String FAILSAFE_ARTIFACT = "maven-failsafe-plugin";
    private static final String QUARKUS_GROUP = "io.quarkus";
    private static final String QUARKUS_BOM_ARTIFACT = "quarkus-bom";
    private static final String QUARKUS_PLUGIN_ARTIFACT = "quarkus-maven-plugin";
    private static final String QUARKUS_PLATFORM_VERSION = "3.40.1.2";

    private final Document document;
    private final Element project;
    private final String namespace;
    private final List<Dependency> dependenciesToAdd;
    private final String citrusVersion;
    private final String runtime;
    private final List<String> summaryLines = new ArrayList<>();
    private boolean changed;
    private boolean failsafeAlreadyPresent;

    public PomMerger(String pomContent, List<Dependency> dependenciesToAdd, String citrusVersion) {
        this(pomContent, dependenciesToAdd, citrusVersion, "junit5");
    }

    public PomMerger(String pomContent, List<Dependency> dependenciesToAdd, String citrusVersion, String runtime) {
        this.dependenciesToAdd = dependenciesToAdd;
        this.citrusVersion = citrusVersion;
        this.runtime = runtime;
        this.document = parse(pomContent);
        this.project = document.getDocumentElement();
        this.namespace = project.getNamespaceURI();
    }

    public MergeResult merge() {
        mergeBom();
        if ("quarkus".equals(runtime)) {
            mergeQuarkusBom();
        }
        mergeProperties();
        mergeDependencies();
        mergeFailsafePlugin();
        if ("quarkus".equals(runtime)) {
            mergeQuarkusPlugin();
        }

        if (!changed) {
            return new MergeResult(false, null, summaryLines, failsafeAlreadyPresent);
        }

        return new MergeResult(true, serialize(document), summaryLines, failsafeAlreadyPresent);
    }

    private void mergeBom() {
        Element dependencyManagement = findDirectChild(project, "dependencyManagement");
        Element dependencies = dependencyManagement == null ? null : findDirectChild(dependencyManagement, "dependencies");
        if (dependencies != null) {
            for (Element dependency : findDirectChildren(dependencies, "dependency")) {
                if (CITRUS_GROUP.equals(childText(dependency, "groupId"))
                        && BOM_ARTIFACT.equals(childText(dependency, "artifactId"))) {
                    summaryLines.add("- dependencyManagement: %s:%s (already present, skipped)"
                            .formatted(CITRUS_GROUP, BOM_ARTIFACT));
                    return;
                }
            }
        }

        if (dependencyManagement == null) {
            dependencyManagement = createElement("dependencyManagement");
            addFormattedChild(project, dependencyManagement, childIndent(project, "  "));
        }
        if (dependencies == null) {
            dependencies = createElement("dependencies");
            addFormattedChild(dependencyManagement, dependencies, childIndent(dependencyManagement, "    "));
        }

        Element bom = createDependencyElement(
                new Dependency(CITRUS_GROUP, BOM_ARTIFACT, "${citrus.version}", "import", "pom", null),
                childIndent(dependencies, "      "));
        addFormattedChild(dependencies, bom, childIndent(dependencies, "      "));
        summaryLines.add("+ dependencyManagement: %s:%s:%s".formatted(CITRUS_GROUP, BOM_ARTIFACT, citrusVersion));
        changed = true;
    }

    private void mergeQuarkusBom() {
        Element dependencyManagement = findDirectChild(project, "dependencyManagement");
        Element dependencies = dependencyManagement == null ? null : findDirectChild(dependencyManagement, "dependencies");
        if (dependencies != null) {
            for (Element dependency : findDirectChildren(dependencies, "dependency")) {
                if (QUARKUS_GROUP.equals(childText(dependency, "groupId"))
                        && QUARKUS_BOM_ARTIFACT.equals(childText(dependency, "artifactId"))) {
                    summaryLines.add("- dependencyManagement: %s:%s (already present, skipped)"
                            .formatted(QUARKUS_GROUP, QUARKUS_BOM_ARTIFACT));
                    return;
                }
            }
        }
        if (dependencyManagement == null) {
            dependencyManagement = createElement("dependencyManagement");
            addFormattedChild(project, dependencyManagement, childIndent(project, "  "));
        }
        if (dependencies == null) {
            dependencies = createElement("dependencies");
            addFormattedChild(dependencyManagement, dependencies, childIndent(dependencyManagement, "    "));
        }
        String indent = childIndent(dependencies, "      ");
        Element bom = createDependencyElement(
                new Dependency(QUARKUS_GROUP, QUARKUS_BOM_ARTIFACT, QUARKUS_PLATFORM_VERSION, "import", "pom", null),
                indent);
        addFormattedChild(dependencies, bom, indent);
        summaryLines.add("+ dependencyManagement: %s:%s:%s".formatted(QUARKUS_GROUP, QUARKUS_BOM_ARTIFACT, QUARKUS_PLATFORM_VERSION));
        changed = true;
    }

    private void mergeProperties() {
        Element properties = findDirectChild(project, "properties");
        if (properties != null && findDirectChild(properties, "citrus.version") != null) {
            return;
        }
        if (properties == null) {
            properties = createElement("properties");
            addFormattedChild(project, properties, childIndent(project, "  "));
        }
        Element version = createElement("citrus.version", citrusVersion);
        addFormattedChild(properties, version, childIndent(properties, "    "));
        summaryLines.add("+ property: citrus.version=%s".formatted(citrusVersion));
        changed = true;
    }

    private void mergeDependencies() {
        Element dependencies = findDirectChild(project, "dependencies");
        Set<String> existing = new LinkedHashSet<>();
        if (dependencies != null) {
            for (Element dependency : findDirectChildren(dependencies, "dependency")) {
                existing.add(childText(dependency, "groupId") + ":" + childText(dependency, "artifactId"));
            }
        }

        Element unsavedDependencies = dependencies;
        for (Dependency dependency : dependenciesToAdd) {
            String key = dependency.groupId() + ":" + dependency.artifactId();
            if (existing.contains(key)) {
                summaryLines.add("- dependency: %s (already present, skipped)".formatted(key));
                continue;
            }
            if (unsavedDependencies == null) {
                unsavedDependencies = createElement("dependencies");
                addFormattedChild(project, unsavedDependencies, childIndent(project, "  "));
            }
            String dependencyIndent = childIndent(unsavedDependencies, "    ");
            Element dep = createDependencyElement(dependency, dependencyIndent);
            addFormattedChild(unsavedDependencies, dep, dependencyIndent);
            existing.add(key);
            String scopeSuffix = StringUtils.hasText(dependency.scope()) ? " (%s)".formatted(dependency.scope()) : "";
            summaryLines.add("+ dependency: %s%s".formatted(key, scopeSuffix));
            changed = true;
        }
    }

    private void mergeFailsafePlugin() {
        Element build = findDirectChild(project, "build");
        Element plugins = build == null ? null : findDirectChild(build, "plugins");
        if (plugins != null) {
            for (Element plugin : findDirectChildren(plugins, "plugin")) {
                if (FAILSAFE_ARTIFACT.equals(childText(plugin, "artifactId"))) {
                    failsafeAlreadyPresent = true;
                    summaryLines.add("- plugin: %s (already present, skipped)".formatted(FAILSAFE_ARTIFACT));
                    return;
                }
            }
        }

        if (build == null) {
            build = createElement("build");
            addFormattedChild(project, build, childIndent(project, "  "));
        }
        if (plugins == null) {
            plugins = createElement("plugins");
            addFormattedChild(build, plugins, childIndent(build, "    "));
        }
        String pluginIndent = childIndent(plugins, "      ");
        addFormattedChild(plugins, createFailsafePlugin(pluginIndent), pluginIndent);
        summaryLines.add("+ plugin: %s".formatted(FAILSAFE_ARTIFACT));
        changed = true;
    }

    private void mergeQuarkusPlugin() {
        Element build = findDirectChild(project, "build");
        Element plugins = build == null ? null : findDirectChild(build, "plugins");
        if (plugins != null) {
            for (Element plugin : findDirectChildren(plugins, "plugin")) {
                if (QUARKUS_PLUGIN_ARTIFACT.equals(childText(plugin, "artifactId"))) {
                    summaryLines.add("- plugin: %s (already present, skipped)".formatted(QUARKUS_PLUGIN_ARTIFACT));
                    return;
                }
            }
        }
        if (build == null) {
            build = createElement("build");
            addFormattedChild(project, build, childIndent(project, "  "));
        }
        if (plugins == null) {
            plugins = createElement("plugins");
            addFormattedChild(build, plugins, childIndent(build, "    "));
        }
        String pluginIndent = childIndent(plugins, "      ");
        addFormattedChild(plugins, createQuarkusPlugin(pluginIndent), pluginIndent);
        summaryLines.add("+ plugin: %s".formatted(QUARKUS_PLUGIN_ARTIFACT));
        changed = true;
    }

    public Element createFailsafePlugin(String indentation) {
        Element plugin = createElement("plugin");
        addTextElement(plugin, "groupId", "org.apache.maven.plugins", indentation + "  ");
        addTextElement(plugin, "artifactId", FAILSAFE_ARTIFACT, indentation + "  ");
        addTextElement(plugin, "version", "3.5.6", indentation + "  ");
        Element executions = createElement("executions");
        addFormattedChild(plugin, executions, indentation + "  ");

        Element execution = createElement("execution");
        addFormattedChild(executions, execution, indentation + "    ");
        addTextElement(execution, "id", "integration-tests", indentation + "      ");
        Element goals = createElement("goals");
        addFormattedChild(execution, goals, indentation + "      ");
        addTextElement(goals, "goal", "integration-test", indentation + "        ");
        addTextElement(goals, "goal", "verify", indentation + "        ");
        appendClosingWhitespace(goals, indentation + "      ");
        appendClosingWhitespace(execution, indentation + "    ");
        appendClosingWhitespace(executions, indentation + "  ");
        appendClosingWhitespace(plugin, indentation);
        return plugin;
    }

    private Element createQuarkusPlugin(String indentation) {
        Element plugin = createElement("plugin");
        addTextElement(plugin, "groupId", QUARKUS_GROUP, indentation + "  ");
        addTextElement(plugin, "artifactId", QUARKUS_PLUGIN_ARTIFACT, indentation + "  ");
        addTextElement(plugin, "version", QUARKUS_PLATFORM_VERSION, indentation + "  ");
        addTextElement(plugin, "extensions", "true", indentation + "  ");
        Element executions = createElement("executions");
        addFormattedChild(plugin, executions, indentation + "  ");
        Element execution = createElement("execution");
        addFormattedChild(executions, execution, indentation + "    ");
        Element goals = createElement("goals");
        addFormattedChild(execution, goals, indentation + "      ");
        addTextElement(goals, "goal", "build", indentation + "        ");
        addTextElement(goals, "goal", "generate-code", indentation + "        ");
        addTextElement(goals, "goal", "generate-code-tests", indentation + "        ");
        appendClosingWhitespace(goals, indentation + "      ");
        appendClosingWhitespace(execution, indentation + "    ");
        appendClosingWhitespace(executions, indentation + "  ");
        appendClosingWhitespace(plugin, indentation);
        return plugin;
    }

    private Element createDependencyElement(Dependency dependency, String indentation) {
        Element element = createElement("dependency");
        addTextElement(element, "groupId", dependency.groupId(), indentation + "  ");
        addTextElement(element, "artifactId", dependency.artifactId(), indentation + "  ");
        if (StringUtils.hasText(dependency.version())) {
            addTextElement(element, "version", dependency.version(), indentation + "  ");
        }
        if ("import".equals(dependency.scope())) {
            addTextElement(element, "type", StringUtils.hasText(dependency.type()) ? dependency.type() : "pom", indentation + "  ");
            addTextElement(element, "scope", "import", indentation + "  ");
        } else {
            if (StringUtils.hasText(dependency.type())) {
                addTextElement(element, "type", dependency.type(), indentation + "  ");
            }
            if (StringUtils.hasText(dependency.classifier())) {
                addTextElement(element, "classifier", dependency.classifier(), indentation + "  ");
            }
            if (StringUtils.hasText(dependency.scope())) {
                addTextElement(element, "scope", dependency.scope(), indentation + "  ");
            }
        }
        appendClosingWhitespace(element, indentation);
        return element;
    }

    private void addTextElement(Element parent, String name, String value, String indentation) {
        Element child = createElement(name, value);
        addFormattedChild(parent, child, indentation);
    }

    private Element createElement(String name) {
        return namespace == null ? document.createElement(name) : document.createElementNS(namespace, name);
    }

    private Element createElement(String name, String text) {
        Element element = createElement(name);
        element.setTextContent(text);
        return element;
    }

    private void addFormattedChild(Element parent, Element child, String childIndentation) {
        Node trailing = parent.getLastChild();
        if (isBlankText(trailing)) {
            parent.insertBefore(document.createTextNode("\n" + childIndentation), trailing);
            parent.insertBefore(child, trailing);
        } else {
            parent.appendChild(document.createTextNode("\n" + childIndentation));
            parent.appendChild(child);
            parent.appendChild(document.createTextNode("\n" + parentIndent(parent)));
        }
    }

    private void appendClosingWhitespace(Element element, String indentation) {
        if (element.getLastChild() != null && isBlankText(element.getLastChild())) {
            element.removeChild(element.getLastChild());
        }
        element.appendChild(document.createTextNode("\n" + indentation));
    }

    private String childIndent(Element parent, String fallback) {
        NodeList children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node child = children.item(i);
            if (child.getNodeType() == Node.ELEMENT_NODE) {
                Node previous = child.getPreviousSibling();
                if (isBlankText(previous)) {
                    String indent = lastLineIndent(previous.getTextContent());
                    if (indent != null) {
                        return indent;
                    }
                }
                return fallback;
            }
        }
        String parentIndent = parentIndent(parent);
        return parentIndent + "  ";
    }

    private String parentIndent(Element parent) {
        Node trailing = parent.getLastChild();
        if (isBlankText(trailing)) {
            String indent = lastLineIndent(trailing.getTextContent());
            if (indent != null) {
                return indent;
            }
        }
        return "";
    }

    private static String lastLineIndent(String text) {
        int lastNewLine = text.lastIndexOf('\n');
        if (lastNewLine < 0) {
            return null;
        }
        String indent = text.substring(lastNewLine + 1);
        return indent.chars().allMatch(c -> c == ' ' || c == '\t') ? indent : null;
    }

    private static boolean isBlankText(Node node) {
        return node != null && node.getNodeType() == Node.TEXT_NODE && node.getTextContent().isBlank();
    }

    private Element findDirectChild(Element parent, String name) {
        for (Node child = parent.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (child.getNodeType() == Node.ELEMENT_NODE && name.equals(localName(child))) {
                return (Element) child;
            }
        }
        return null;
    }

    private List<Element> findDirectChildren(Element parent, String name) {
        List<Element> result = new ArrayList<>();
        for (Node child = parent.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (child.getNodeType() == Node.ELEMENT_NODE && name.equals(localName(child))) {
                result.add((Element) child);
            }
        }
        return result;
    }

    private static String localName(Node node) {
        return node.getLocalName() != null ? node.getLocalName() : node.getNodeName();
    }

    private String childText(Element parent, String childName) {
        Element child = findDirectChild(parent, childName);
        return child == null ? "" : child.getTextContent().trim();
    }

    public static ExistingPom inspect(String pomContent) {
        Document document = parse(pomContent);
        Element project = document.getDocumentElement();

        String groupId = directText(project, "groupId");
        if (!StringUtils.hasText(groupId)) {
            Element parent = directChild(project, "parent");
            if (parent != null) {
                groupId = directText(parent, "groupId");
            }
        }

        Element build = directChild(project, "build");
        String testSourceDirectory = null;
        String testResourceDirectory = null;
        if (build != null) {
            testSourceDirectory = directText(build, "testSourceDirectory");
            Element testResources = directChild(build, "testResources");
            if (testResources != null) {
                for (Element testResource : directChildren(testResources, "testResource")) {
                    String directory = directText(testResource, "directory");
                    if (StringUtils.hasText(directory)) {
                        testResourceDirectory = directory;
                        break;
                    }
                }
            }
        }

        String packaging = directText(project, "packaging");
        boolean aggregator = "pom".equalsIgnoreCase(packaging) || directChild(project, "modules") != null;

        return new ExistingPom(groupId,
                StringUtils.hasText(testSourceDirectory) ? testSourceDirectory : "src/test/java",
                StringUtils.hasText(testResourceDirectory) ? testResourceDirectory : "src/test/resources",
                findCitrusVersion(project),
                aggregator);
    }

    private static String findCitrusVersion(Element project) {
        Element properties = directChild(project, "properties");
        if (properties != null) {
            String property = directText(properties, "citrus.version");
            if (StringUtils.hasText(property)) {
                return property.trim();
            }
        }
        for (Element dependencies : directChildren(project, "dependencies")) {
            String version = findCitrusDependencyVersion(dependencies);
            if (StringUtils.hasText(version)) {
                return version;
            }
        }
        Element dependencyManagement = directChild(project, "dependencyManagement");
        if (dependencyManagement != null) {
            for (Element dependencies : directChildren(dependencyManagement, "dependencies")) {
                String version = findCitrusDependencyVersion(dependencies);
                if (StringUtils.hasText(version)) {
                    return version;
                }
            }
        }
        return null;
    }

    private static String findCitrusDependencyVersion(Element dependencies) {
        for (Element dependency : directChildren(dependencies, "dependency")) {
            if (CITRUS_GROUP.equals(directText(dependency, "groupId"))) {
                String version = directText(dependency, "version");
                if (StringUtils.hasText(version) && !version.contains("${")) {
                    return version.trim();
                }
            }
        }
        return null;
    }

    private static Element directChild(Element parent, String name) {
        for (Node child = parent.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (child.getNodeType() == Node.ELEMENT_NODE && name.equals(localName(child))) {
                return (Element) child;
            }
        }
        return null;
    }

    private static List<Element> directChildren(Element parent, String name) {
        List<Element> result = new ArrayList<>();
        for (Node child = parent.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (child.getNodeType() == Node.ELEMENT_NODE && name.equals(localName(child))) {
                result.add((Element) child);
            }
        }
        return result;
    }

    private static String directText(Element parent, String name) {
        Element child = directChild(parent, name);
        return child == null ? "" : child.getTextContent().trim();
    }

    private static Document parse(String content) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setIgnoringComments(false);
            factory.setCoalescing(false);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            DocumentBuilder builder = factory.newDocumentBuilder();
            return builder.parse(new InputSource(new StringReader(content)));
        } catch (Exception e) {
            throw new IllegalArgumentException("Failed to parse existing pom.xml: " + e.getMessage(), e);
        }
    }

    private static String serialize(Document document) {
        try {
            TransformerFactory factory = TransformerFactory.newInstance();
            Transformer transformer = factory.newTransformer();
            transformer.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
            transformer.setOutputProperty(OutputKeys.INDENT, "no");
            transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "no");
            StringWriter writer = new StringWriter();
            transformer.transform(new DOMSource(document), new StreamResult(writer));
            return writer.toString();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to write pom.xml", e);
        }
    }

    public record Dependency(String groupId, String artifactId, String version, String scope, String type, String classifier) {
        public Dependency(String groupId, String artifactId, String version, String scope) {
            this(groupId, artifactId, version, scope, null, null);
        }

        public Dependency(String groupId, String artifactId, String version, String scope, String type) {
            this(groupId, artifactId, version, scope, type, null);
        }
    }

    public record ExistingPom(String groupId, String testSourceDirectory, String testResourceDirectory,
                              String citrusVersion, boolean aggregator) {
    }

    public record MergeResult(boolean changed, String content, List<String> summaryLines, boolean failsafeAlreadyPresent) {
    }
}
