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

package org.citrusframework.jbang.cli.transform;

import java.io.StringReader;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;

import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.jbang.cli.transform.XsdModel.ComplexType;
import org.citrusframework.jbang.cli.transform.XsdModel.ElementDef;
import org.w3c.dom.Attr;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.nodes.MappingNode;
import org.yaml.snakeyaml.nodes.NodeTuple;
import org.yaml.snakeyaml.nodes.NodeId;
import org.yaml.snakeyaml.nodes.ScalarNode;
import org.yaml.snakeyaml.nodes.SequenceNode;
import org.yaml.snakeyaml.nodes.Tag;
import org.yaml.snakeyaml.representer.Representer;


/**
 * Converts Citrus test sources between the XML and YAML DSLs. The conversion operates on the DSL tree and uses
 * the XML schema to map attributes and nested elements to their camel case YAML keys.
 */
public final class DslConverter {

    static final String TEST_NS = "http://citrusframework.org/schema/xml/testcase";

    private static final Set<String> WRAPPER_ELEMENTS = Set.of(
            "headers", "variables", "tests", "parameters", "properties", "beans", "servers");

    private DslConverter() {
    }

    public static String xmlToYaml(String xml) {
        try {
            Document document = parseXml(xml);
            Element root = document.getDocumentElement();
            String rootName = local(root);
            Object model;
            if ("test".equals(rootName) || "template".equals(rootName)) {
                ElementDef def = XsdModel.INSTANCE.element(rootName);
                model = xmlElement(root, def, List.of());
            } else if ("test-suite".equals(rootName)) {
                ElementDef def = XsdModel.INSTANCE.element("test-suite");
                Map<String, Object> rootMap = new LinkedHashMap<>();
                rootMap.put("test-suite", xmlElement(root, def, List.of()));
                model = rootMap;
            } else {
                throw new CitrusRuntimeException("Unsupported XML test root element '%s'".formatted(rootName));
            }

            DumperOptions options = new DumperOptions();
            options.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
            options.setPrettyFlow(true);
            options.setSplitLines(false);
            options.setIndent(2);
            options.setIndicatorIndent(2);
            options.setIndentWithIndicator(true);
            Representer representer = new Representer(options) {
                @Override
                protected org.yaml.snakeyaml.nodes.Node representScalar(Tag tag, String value,
                        DumperOptions.ScalarStyle style) {
                    if (value.contains("\n") && style == null) {
                        return super.representScalar(tag, value, DumperOptions.ScalarStyle.LITERAL);
                    }
                    return super.representScalar(tag, value, style);
                }
            };
            return new Yaml(new SafeConstructor(new LoaderOptions()), representer, options).dump(model);
        } catch (CitrusRuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new CitrusRuntimeException("Failed to convert XML test to YAML: " + e.getMessage(), e);
        }
    }

    public static String yamlToXml(String yaml) {
        return yamlToXml(yaml, false);
    }

    public static String yamlToXml(String yaml, boolean template) {
        try {
            LoaderOptions loaderOptions = new LoaderOptions();
            loaderOptions.setAllowDuplicateKeys(false);
            org.yaml.snakeyaml.nodes.Node rootNode = new Yaml(new SafeConstructor(loaderOptions)).compose(new StringReader(yaml));
            Object loaded = yamlNode(rootNode);
            if (!(loaded instanceof Map<?, ?> rawRoot)) {
                throw new CitrusRuntimeException("YAML test source must contain a mapping");
            }
            @SuppressWarnings("unchecked")
            Map<Object, Object> rootMap = (Map<Object, Object>) rawRoot;
            Document document = newDocument();
            Element root;
            boolean suite = find(rootMap, "testSuite") != null;
            if (suite) {
                @SuppressWarnings("unchecked")
                Map<Object, Object> suiteMap = asMap(find(rootMap, "testSuite"));
                root = createRoot(document, "test-suite");
                ElementDef def = XsdModel.INSTANCE.element("test-suite");
                fillElement(document, root, def.complexType(), suiteMap, "test-suite");
            } else {
                boolean isTemplate = template || find(rootMap, "globalContext") != null
                        || find(rootMap, "parameters") != null;
                String rootName = isTemplate ? "template" : "test";
                root = createRoot(document, rootName);
                ElementDef def = XsdModel.INSTANCE.element(rootName);
                fillElement(document, root, def.complexType(), rootMap, rootName);
            }
            document.appendChild(root);
            return serializeXml(document);
        } catch (CitrusRuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new CitrusRuntimeException("Failed to convert YAML test to XML: " + e.getMessage(), e);
        }
    }

    private static Document newDocument() throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        return factory.newDocumentBuilder().newDocument();
    }

    public static boolean isTestSource(String content, String sourceDsl) {
        try {
            if ("xml".equals(sourceDsl)) {
                String root = parseXml(content).getDocumentElement().getLocalName();
                return "test".equals(root) || "test-suite".equals(root) || "template".equals(root);
            }
            org.yaml.snakeyaml.nodes.Node node = new Yaml(new SafeConstructor(loaderOptions())).compose(new StringReader(content));
            if (node == null) {
                return false;
            }
            Object loaded = yamlNode(node);
            if (!(loaded instanceof Map<?, ?> map)) {
                return false;
            }
            for (String key : List.of("testSuite", "name", "actions", "description", "variables", "endpoints",
                    "configuration", "finally", "parameters", "globalContext", "author", "status")) {
                if (findRaw(map, key) != null) {
                    return true;
                }
            }
            return false;
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean isTemplateSource(String content, String sourceDsl) {
        try {
            if ("xml".equals(sourceDsl)) {
                return "template".equals(parseXml(content).getDocumentElement().getLocalName());
            }
            org.yaml.snakeyaml.nodes.Node node = new Yaml(new SafeConstructor(loaderOptions())).compose(new StringReader(content));
            if (node == null) {
                return false;
            }
            Object loaded = yamlNode(node);
            if (!(loaded instanceof Map<?, ?> map)) {
                return false;
            }
            return findRaw(map, "globalContext") != null || findRaw(map, "parameters") != null;
        } catch (Exception e) {
            return false;
        }
    }

    private static LoaderOptions loaderOptions() {
        LoaderOptions options = new LoaderOptions();
        options.setAllowDuplicateKeys(false);
        return options;
    }

    private static Document parseXml(String xml) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setExpandEntityReferences(false);
        return factory.newDocumentBuilder().parse(new org.xml.sax.InputSource(new StringReader(xml)));
    }

    private static Element createRoot(Document document, String name) {
        return document.createElementNS(TEST_NS, name);
    }

    private static String serializeXml(Document document) throws Exception {
        Transformer transformer = TransformerFactory.newInstance().newTransformer();
        transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes");
        transformer.setOutputProperty(OutputKeys.INDENT, "yes");
        transformer.setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "2");
        StringWriter writer = new StringWriter();
        transformer.transform(new DOMSource(document), new StreamResult(writer));
        return writer.toString().stripTrailing() + System.lineSeparator();
    }

    // ---------------------------------------------------------------------
    // XML to YAML tree
    // ---------------------------------------------------------------------

    private static Object xmlElement(Element element, ElementDef def, List<String> ancestors) {
        if (def != null) {
            ComplexType type = def.complexType();
            if (type != null) {
                return xmlComplex(element, type, ancestors);
            }
            return parseScalar(element.getTextContent().trim(), def.typeName);
        }
        return xmlGeneric(element);
    }

    private static Object xmlComplex(Element element, ComplexType type, List<String> ancestors) {
        String current = local(element);
        if ("TestEndpoints".equals(type.name)) {
            return xmlEndpoints(element, type, ancestors);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        NamedNodeMap attributes = element.getAttributes();
        for (int i = 0; i < attributes.getLength(); i++) {
            Node node = attributes.item(i);
            if (!(node instanceof Attr attr)) {
                continue;
            }
            String namespace = attr.getNamespaceURI();
            if (namespace != null && !namespace.isEmpty()) {
                continue;
            }
            String attrName = attr.getName();
            if (attrName.isEmpty() || attrName.startsWith("xmlns")) {
                continue;
            }
            String key = camel(attrName);
            XsdModel.AttributeDef attrDef = findAttribute(type, attrName);
            result.put(key, parseScalar(attr.getValue(), attrDef != null ? attrDef.typeName : ""));
        }

        List<Element> children = childElements(element);
        if (type.simpleContent || (children.isEmpty() && type.elements.isEmpty())) {
            String text = element.getTextContent().trim();
            if (!text.isEmpty()) {
                result.put("value", text);
            }
            if (type.simpleContent) {
                return result;
            }
            return result;
        }

        List<String> childAncestors = new ArrayList<>(ancestors);
        childAncestors.add(current);

        for (Element child : children) {
            String childName = local(child);

            if ("variable".equals(current) && "value".equals(childName)) {
                List<Element> valueChildren = childElements(child);
                boolean handled = false;
                for (Element valueChild : valueChildren) {
                    String valueName = local(valueChild);
                    if ("script".equals(valueName)) {
                        result.put("script", xmlGenericOrDef(valueChild, "script", childAncestors));
                        handled = true;
                    } else if ("data".equals(valueName)) {
                        result.put("value", valueChild.getTextContent().trim());
                        handled = true;
                    }
                }
                if (!handled) {
                    String text = child.getTextContent().trim();
                    if (!text.isEmpty()) {
                        result.put("value", text);
                    }
                }
                continue;
            }

            if ("message".equals(current) && "headers".equals(childName)) {
                ElementDef headersDef = type.element("headers");
                ComplexType headersType = headersDef != null ? headersDef.complexType() : null;
                ElementDef headerDef = headersType != null ? headersType.element("header") : null;
                List<Object> headers = new ArrayList<>();
                for (Element header : childElements(child)) {
                    headers.add(xmlElement(header, headerDef, childAncestors));
                }
                result.put("headers", headers);
                String ignoreCase = child.getAttribute("ignore-case");
                if (!ignoreCase.isEmpty()) {
                    result.put("headerIgnoreCase", Boolean.parseBoolean(ignoreCase));
                }
                continue;
            }

            if ("header".equals(current) && "fragment".equals(childName)) {
                result.put("data", innerXml(child));
                continue;
            }

            if ("body".equals(current) && "payload".equals(childName)) {
                result.put("data", innerXml(child));
                continue;
            }

            if ("body".equals(current) && "builder".equals(childName)) {
                ElementDef builderDef = type.element("builder");
                result.put("script", xmlElement(child, builderDef, childAncestors));
                continue;
            }

            if ("ant".equals(current) && "properties".equals(childName)) {
                String file = child.getAttribute("file");
                if (!file.isEmpty()) {
                    result.put("propertyFile", file);
                }
                List<Element> propertyElements = childElements(child);
                if (!propertyElements.isEmpty()) {
                    List<Object> properties = new ArrayList<>();
                    for (Element property : propertyElements) {
                        Map<String, Object> entry = new LinkedHashMap<>();
                        entry.put("name", property.getAttribute("name"));
                        entry.put("value", property.getAttribute("value"));
                        properties.add(entry);
                    }
                    result.put("properties", properties);
                }
                continue;
            }

            ElementDef childDef = type.element(childName);
            if ("bean".equals(current) && "property".equals(childName)) {
                @SuppressWarnings("unchecked")
                Map<String, Object> properties = (Map<String, Object>) result.computeIfAbsent(
                        "properties", k -> new LinkedHashMap<>());
                ComplexType propertyType = childDef != null ? childDef.complexType() : null;
                XsdModel.AttributeDef valueAttr = propertyType != null
                        ? findAttribute(propertyType, "value") : null;
                properties.put(child.getAttribute("name"),
                        parseScalar(child.getAttribute("value"),
                                valueAttr != null ? valueAttr.typeName : ""));
                continue;
            }
            Object converted;
            if (childDef == null) {
                converted = xmlGeneric(child);
            } else {
                ComplexType childType = childDef.complexType();
                if ("wait-for".equals(current) && "action".equals(childName)) {
                    List<Object> actions = xmlActions(child, childAncestors);
                    result.put("action", actions.isEmpty() ? new LinkedHashMap<>() : actions.get(0));
                    continue;
                }
                if (childType != null && "TestActions".equals(childType.name)) {
                    result.put(camel(childName), xmlActions(child, childAncestors));
                    continue;
                }
                if (childType != null && "TestEndpoints".equals(childType.name)) {
                    result.put("endpoints", xmlEndpoints(child, childType, childAncestors));
                    continue;
                }
                if ("properties".equals(childName) && isWrapper(childDef, current)) {
                    result.put("properties", xmlPropertiesMap(child, childType));
                    continue;
                }
                if (isWrapper(childDef, current)) {
                    result.put(camel(childName), xmlWrapper(child, childDef, childAncestors));
                    continue;
                }
                converted = xmlElement(child, childDef, childAncestors);
            }

            String key = camel(childName);
            if ("selector".equals(current) && !ancestors.contains("receive") && "element".equals(childName)) {
                key = "elements";
            } else if ("create-variables".equals(current) && "variable".equals(childName)) {
                key = "variables";
            } else if (("trace-variables".equals(current) || "trace".equals(current))
                    && "variable".equals(childName)) {
                key = "variables";
            } else if ("purge-endpoint".equals(current) && "endpoint".equals(childName)) {
                key = "endpoints";
            }

            if (("send".equals(current) || "receive".equals(current)) && "extract".equals(childName)
                    && converted instanceof Map<?, ?> extract) {
                Object existing = result.get("extract");
                if (existing instanceof Map<?, ?> existingExtract) {
                    Map<String, Object> merged = new LinkedHashMap<>();
                    existingExtract.forEach((k, v) -> merged.put(String.valueOf(k), v));
                    extract.forEach((k, v) -> {
                        String extractKey = String.valueOf(k);
                        Object previous = merged.get(extractKey);
                        if (previous instanceof List<?> previousList && v instanceof List<?> nextList) {
                            List<Object> combined = new ArrayList<>(previousList);
                            combined.addAll(nextList);
                            merged.put(extractKey, combined);
                        } else {
                            merged.put(extractKey, v);
                        }
                    });
                    result.put("extract", merged);
                } else {
                    result.put("extract", new LinkedHashMap<>(extract));
                }
                continue;
            }

            boolean repeated = childDef != null && childDef.repeated;
            if (repeated) {
                appendToCollection(result, key, converted);
            } else {
                result.put(key, converted);
            }
        }

        if ("TraceVariables".equals(type.name) && !result.containsKey("variable")
                && !result.containsKey("variables")) {
            result.put("variables", new ArrayList<>());
        }

        return result;
    }

    private static Object xmlGenericOrDef(Element element, String fallbackName, List<String> ancestors) {
        ElementDef def = XsdModel.INSTANCE.element(fallbackName);
        if (def == null) {
            def = XsdModel.INSTANCE.type(fallbackName) != null
                    ? new ElementDef(fallbackName, fallbackName)
                    : new ElementDef(fallbackName, "ScriptType");
        }
        return xmlElement(element, def, ancestors);
    }

    private static Object xmlPropertiesMap(Element wrapper, ComplexType wrapperType) {
        ElementDef propertyDef = wrapperType != null ? wrapperType.element("property") : null;
        ComplexType propertyType = propertyDef != null ? propertyDef.complexType() : null;
        XsdModel.AttributeDef valueAttr = propertyType != null ? findAttribute(propertyType, "value") : null;
        Map<String, Object> properties = new LinkedHashMap<>();
        for (Element property : childElements(wrapper)) {
            String name = property.getAttribute("name");
            String value = property.getAttribute("value");
            properties.put(name, parseScalar(value, valueAttr != null ? valueAttr.typeName : ""));
        }
        return properties;
    }

    private static List<Object> xmlWrapper(Element wrapper, ElementDef wrapperDef, List<String> ancestors) {
        ComplexType wrapperType = wrapperDef.complexType();
        ElementDef innerDef = wrapperType != null && !wrapperType.elements.isEmpty()
                ? wrapperType.elements.get(0)
                : null;
        List<Object> result = new ArrayList<>();
        for (Element child : childElements(wrapper)) {
            result.add(xmlElement(child, innerDef, ancestors));
        }
        return result;
    }

    private static List<Object> xmlActions(Element wrapper, List<String> ancestors) {
        List<Object> result = new ArrayList<>();
        for (Element action : childElements(wrapper)) {
            String actionName = local(action);
            ElementDef actionDef = XsdModel.INSTANCE.actionElement(actionName);
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put(yamlActionName(actionName), xmlElement(action, actionDef, ancestors));
            result.add(entry);
        }
        return result;
    }

    private static void appendToCollection(Map<String, Object> map, String key, Object value) {
        Object existing = map.get(key);
        if (existing instanceof List<?> list) {
            @SuppressWarnings("unchecked")
            List<Object> mutable = (List<Object>) list;
            mutable.add(value);
        } else {
            List<Object> list = new ArrayList<>();
            if (existing != null) {
                list.add(existing);
            }
            list.add(value);
            map.put(key, list);
        }
    }

    private static List<Object> xmlEndpoints(Element wrapper, ComplexType type, List<String> ancestors) {
        List<Object> result = new ArrayList<>();
        for (Element child : childElements(wrapper)) {
            String childName = local(child);
            ElementDef def = type.element(childName);
            if (def != null) {
                Object converted = xmlElement(child, def, ancestors);
                if ("endpoint".equals(childName)) {
                    result.add(converted);
                } else {
                    Map<String, Object> entry = new LinkedHashMap<>();
                    entry.put(camel(childName), converted);
                    result.add(entry);
                }
            } else {
                Object generic = xmlGeneric(child);
                if (!(generic instanceof Map<?, ?> genericMap)) {
                    Map<String, Object> entry = new LinkedHashMap<>();
                    entry.put(camel(childName), generic);
                    result.add(entry);
                    continue;
                }
                Map<String, Object> content = new LinkedHashMap<>();
                for (Map.Entry<?, ?> e : genericMap.entrySet()) {
                    content.put(String.valueOf(e.getKey()), e.getValue());
                }
                Map<String, Object> entry = new LinkedHashMap<>();
                Object name = content.remove("name");
                if (name != null) {
                    entry.put("name", name);
                }
                entry.put(camel(childName), content);
                result.add(entry);
            }
        }
        return result;
    }

    private static Object xmlGeneric(Element element) {
        Map<String, Object> result = new LinkedHashMap<>();
        NamedNodeMap attributes = element.getAttributes();
        for (int i = 0; i < attributes.getLength(); i++) {
            Node node = attributes.item(i);
            if (node instanceof Attr attr) {
                String namespace = attr.getNamespaceURI();
                if ((namespace == null || namespace.isEmpty()) && !attr.getName().startsWith("xmlns")) {
                    result.put(camel(attr.getName()), attr.getValue());
                }
            }
        }
        List<Element> children = childElements(element);
        if (children.isEmpty()) {
            String text = element.getTextContent().trim();
            if (result.isEmpty()) {
                return text.isEmpty() ? result : text;
            }
            if (!text.isEmpty()) {
                result.put("value", text);
            }
            return result;
        }
        for (Element child : children) {
            Object value = xmlGeneric(child);
            String key = camel(local(child));
            List<Element> siblings = children.stream().filter(e -> local(e).equals(local(child))).toList();
            if (siblings.size() > 1) {
                appendToCollection(result, key, value);
            } else {
                result.put(key, value);
            }
        }
        return result;
    }

    private static String innerXml(Element wrapper) {
        try {
            Transformer transformer = TransformerFactory.newInstance().newTransformer();
            transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes");
            transformer.setOutputProperty(OutputKeys.INDENT, "no");
            StringBuilder builder = new StringBuilder();
            for (Node node = wrapper.getFirstChild(); node != null; node = node.getNextSibling()) {
                if (node instanceof Element element) {
                    normalizeInnerWhitespace(element);
                    StringWriter writer = new StringWriter();
                    transformer.transform(new DOMSource(element), new StreamResult(writer));
                    if (!builder.isEmpty()) {
                        builder.append('\n');
                    }
                    builder.append(writer.toString());
                }
            }
            if (!builder.isEmpty()) {
                return builder.toString();
            }
            return wrapper.getTextContent().trim();
        } catch (Exception e) {
            throw new CitrusRuntimeException("Failed to read nested XML content: " + e.getMessage(), e);
        }
    }

    private static void normalizeInnerWhitespace(Element element) {
        boolean hasChildElements = false;
        for (Node node = element.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node instanceof Element) {
                hasChildElements = true;
                break;
            }
        }
        List<Node> remove = new ArrayList<>();
        for (Node node = element.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node instanceof Element child) {
                normalizeInnerWhitespace(child);
            } else if (hasChildElements
                    && (node.getNodeType() == Node.TEXT_NODE || node.getNodeType() == Node.CDATA_SECTION_NODE)
                    && node.getTextContent().trim().isEmpty()) {
                remove.add(node);
            }
        }
        for (Node node : remove) {
            element.removeChild(node);
        }
    }

    private static boolean isWrapper(ElementDef def, String parentName) {
        if (def == null) {
            return false;
        }
        if (!WRAPPER_ELEMENTS.contains(def.name) && !"variables".equals(def.name)) {
            return false;
        }
        if ("properties".equals(def.name) && "ant".equals(parentName)) {
            return false;
        }
        if ("variables".equals(def.name) && def.complexType() != null
                && !"VariablesType".equals(def.complexType().name)) {
            return false;
        }
        ComplexType type = def.complexType();
        return type != null && type.elements.size() == 1 && type.elements.get(0).repeated;
    }

    private static XsdModel.AttributeDef findAttribute(ComplexType type, String name) {
        if (type == null) {
            return null;
        }
        String normalized = camel(name);
        for (Map.Entry<String, XsdModel.AttributeDef> entry : type.attributes.entrySet()) {
            if (camel(entry.getKey()).equals(normalized)) {
                return entry.getValue();
            }
        }
        return null;
    }

    // ---------------------------------------------------------------------
    // YAML to XML tree
    // ---------------------------------------------------------------------

    private static void fillElement(Document document, Element element, ComplexType type,
            Map<Object, Object> rawMap, String localName) {
        LinkedHashMap<String, Object> remaining = new LinkedHashMap<>();
        for (Map.Entry<Object, Object> entry : rawMap.entrySet()) {
            if (entry.getKey() == null) {
                continue;
            }
            remaining.put(camel(String.valueOf(entry.getKey())), entry.getValue());
        }

        if (type == null) {
            fillGeneric(document, element, remaining);
            return;
        }

        if ("TestActions".equals(type.name)) {
            fillTestActions(document, element, remaining);
            return;
        }
        if ("TestEndpoints".equals(type.name)) {
            writeEndpoints(document, element, type, new ArrayList<>(remaining.values()));
            return;
        }

        List<Map.Entry<String, Object>> entries = new ArrayList<>(remaining.entrySet());
        for (Map.Entry<String, Object> entry : entries) {
            XsdModel.AttributeDef attrDef = resolveAttribute(type, entry.getKey());
            if (attrDef != null) {
                if (entry.getValue() != null) {
                    element.setAttribute(attrDef.name, scalarText(entry.getValue()));
                }
                remaining.remove(entry.getKey());
            }
        }

        if (type.simpleContent) {
            Object value = remaining.remove("value");
            if (value != null) {
                element.setTextContent(scalarText(value));
            }
            if (remaining.isEmpty()) {
                return;
            }
        }

        Object script = remaining.get("script");
        if ("variable".equals(localName) && script != null) {
            Element valueElement = createElement(document, element, "value", null);
            Element scriptElement = createElement(document, valueElement, "script", null);
            if (script instanceof Map<?, ?> scriptMap) {
                fillSimpleContent(scriptElement, scriptMap);
            } else {
                scriptElement.setTextContent(scalarText(script));
            }
            remaining.remove("script");
        }

        if ("bean".equals(localName) && remaining.containsKey("properties")) {
            Object properties = remaining.remove("properties");
            writeFlatProperties(document, element, properties);
        }

        Object headerIgnoreCase = remaining.remove("headerIgnoreCase");
        boolean wroteHeaders = false;

        for (Map.Entry<String, Object> entry : new ArrayList<>(remaining.entrySet())) {
            String key = entry.getKey();
            Object value = entry.getValue();
            if (value == null) {
                continue;
            }

            if ("message".equals(localName) && "headers".equals(key)) {
                ElementDef headersDef = type.element("headers");
                Element headersElement = createElement(document, element, "headers", headersDef);
                if (headerIgnoreCase != null) {
                    headersElement.setAttribute("ignore-case", scalarText(headerIgnoreCase));
                }
                ElementDef headerDef = headersDef.complexType().element("header");
                if (value instanceof List<?> list) {
                    for (Object item : list) {
                        fillValue(document, createElement(document, headersElement, "header", headerDef),
                                headerDef, item);
                    }
                } else if (value instanceof Map<?, ?> map) {
                    fillValue(document, createElement(document, headersElement, "header", headerDef),
                            headerDef, map);
                }
                wroteHeaders = true;
                continue;
            }

            if (("header".equals(localName) && "data".equals(key))) {
                String text = scalarText(value);
                if (looksLikeXml(text)) {
                    Element fragment = createElement(document, element, "fragment", type.element("fragment"));
                    appendInnerXml(document, fragment, text);
                } else {
                    Element data = createElement(document, element, "data", type.element("data"));
                    data.setTextContent(text);
                }
                continue;
            }

            if ("body".equals(localName) && ("script".equals(key) || "builder".equals(key))) {
                ElementDef builderDef = type.element("builder");
                Element builder = createElement(document, element, "builder", builderDef);
                fillValue(document, builder, builderDef, value);
                continue;
            }

            if ("ant".equals(localName) && "propertyFile".equals(key)) {
                Element propertiesElement = createElement(document, element, "properties", null);
                propertiesElement.setAttribute("file", scalarText(value));
                continue;
            }

            if ("ant".equals(localName) && "properties".equals(key)) {
                Element propertiesElement = createElement(document, element, "properties", null);
                writePropertyEntries(document, propertiesElement, value);
                continue;
            }

            if ("wait-for".equals(localName) && "action".equals(key)) {
                Element action = createElement(document, element, "action", type.element("action"));
                fillActionContainer(document, action, value);
                continue;
            }

            ElementDef childDef = resolveChildDef(type, key, localName);
            if (childDef == null) {
                throw new CitrusRuntimeException(
                        "Cannot convert YAML element '%s' key '%s' to XML: unsupported element"
                                .formatted(localName, key));
            }
            ComplexType childType = childDef.complexType();
            if (childType != null && "TestActions".equals(childType.name)) {
                Element childElement = createElement(document, element, childDef.name, childDef);
                fillTestActions(document, childElement, value);
                continue;
            }
            if (childDef.name.equals("properties") && isWrapper(childDef, localName)) {
                Element propertiesElement = createElement(document, element, "properties", childDef);
                writePropertyEntries(document, propertiesElement, value);
                continue;
            }
            if (childDef.repeated && value instanceof List<?> items) {
                for (Object item : items) {
                    Element childElement = createElement(document, element, childDef.name, childDef);
                    fillValue(document, childElement, childDef, item);
                }
                continue;
            }
            if (isWrapper(childDef, localName)) {
                Element wrapper = createElement(document, element, childDef.name, childDef);
                writeWrapper(document, wrapper, childDef, value);
                continue;
            }

            Element childElement = createElement(document, element, childDef.name, childDef);
            fillValue(document, childElement, childDef, value);
        }

        if (headerIgnoreCase != null && !wroteHeaders) {
            Element headersElement = createElement(document, element, "headers", type.element("headers"));
            headersElement.setAttribute("ignore-case", scalarText(headerIgnoreCase));
        }
    }

    private static XsdModel.AttributeDef resolveAttribute(ComplexType type, String normalizedKey) {
        XsdModel.AttributeDef exact = findAttribute(type, normalizedKey);
        if (exact != null) {
            return exact;
        }
        if ("ref".equals(normalizedKey)) {
            return findAttribute(type, "reference");
        }
        return null;
    }

    private static ElementDef resolveChildDef(ComplexType type, String normalizedKey, String localName) {
        if (type == null) {
            return null;
        }
        for (ElementDef def : type.elements) {
            if (camel(def.name).equals(normalizedKey)) {
                return def;
            }
        }
        if ("variables".equals(normalizedKey)
                && ("CreateVariables".equals(type.name) || "TraceVariables".equals(type.name))) {
            return type.element("variable");
        }
        if ("elements".equals(normalizedKey) && type.element("element") != null) {
            return type.element("element");
        }
        if ("endpoints".equals(normalizedKey) && type.element("endpoint") != null) {
            return type.element("endpoint");
        }
        if ("script".equals(normalizedKey) && type.element("builder") != null) {
            return type.element("builder");
        }
        if ("builder".equals(normalizedKey) && type.element("builder") != null) {
            return type.element("builder");
        }
        if ("propertyFile".equals(normalizedKey) && type.element("properties") != null) {
            return type.element("properties");
        }
        return null;
    }

    private static void writeWrapper(Document document, Element wrapper, ElementDef wrapperDef, Object value) {
        ComplexType wrapperType = wrapperDef.complexType();
        ElementDef innerDef = wrapperType.elements.get(0);
        if (value instanceof List<?> list) {
            for (Object item : list) {
                Element inner = createElement(document, wrapper, innerDef.name, innerDef);
                fillValue(document, inner, innerDef, item);
            }
        } else if (value instanceof Map<?, ?>) {
            Element inner = createElement(document, wrapper, innerDef.name, innerDef);
            fillValue(document, inner, innerDef, value);
        }
    }

    private static void fillValue(Document document, Element element, ElementDef def, Object value) {
        ComplexType type = def != null ? def.complexType() : null;
        if (type != null && "TestEndpoints".equals(type.name)) {
            writeEndpoints(document, element, type, value);
            return;
        }
        if (type != null && "TestActions".equals(type.name)) {
            fillTestActions(document, element, value);
            return;
        }
        if (value instanceof Map<?, ?> map) {
            if (type != null) {
                @SuppressWarnings("unchecked")
                Map<Object, Object> cast = (Map<Object, Object>) map;
                fillElement(document, element, type, cast, def.name);
            } else {
                fillGeneric(document, element, map);
            }
            return;
        }
        if (value instanceof List<?> list) {
            if (type != null && type.elements.size() == 1) {
                ElementDef innerDef = type.elements.get(0);
                for (Object item : list) {
                    Element inner = createElement(document, element, innerDef.name, innerDef);
                    fillValue(document, inner, innerDef, item);
                }
                return;
            }
            element.setTextContent(scalarText(list));
            return;
        }
        if (value == null) {
            return;
        }
        if (type != null && type.simpleContent) {
            element.setTextContent(scalarText(value));
            return;
        }
        if (type != null && !type.elements.isEmpty()) {
            fillGeneric(document, element, Map.of("value", value));
            return;
        }
        element.setTextContent(scalarText(value));
    }

    private static void writeEndpoints(Document document, Element container, ComplexType type, Object value) {
        if (!(value instanceof List<?> list)) {
            if (value instanceof Map<?, ?> map) {
                writeEndpointEntry(document, container, type, map);
            }
            return;
        }
        for (Object item : list) {
            if (item instanceof Map<?, ?> entry) {
                writeEndpointEntry(document, container, type, entry);
            }
        }
    }

    private static void writeEndpointEntry(Document document, Element container, ComplexType type,
            Map<?, ?> rawEntry) {
        LinkedHashMap<String, Object> entry = new LinkedHashMap<>();
        for (Map.Entry<?, ?> field : rawEntry.entrySet()) {
            if (field.getKey() != null) {
                entry.put(camel(String.valueOf(field.getKey())), field.getValue());
            }
        }
        ElementDef endpointDef = type.element("endpoint");

        String typedKey = null;
        ElementDef typedDef = null;
        for (String key : entry.keySet()) {
            ElementDef candidate = null;
            for (ElementDef def : type.elements) {
                if (!"endpoint".equals(def.name) && camel(def.name).equals(key)) {
                    candidate = def;
                    break;
                }
            }
            if (candidate != null) {
                typedKey = key;
                typedDef = candidate;
                break;
            }
        }
        if (typedDef == null) {
            for (String key : entry.keySet()) {
                if (entry.get(key) instanceof Map<?, ?> && !isEndpointField(type, key)) {
                    typedKey = key;
                    break;
                }
            }
        }

        if (typedKey != null) {
            if (typedDef != null) {
                Element typed = createElement(document, container, typedDef.name, typedDef);
                Object typedValue = entry.remove(typedKey);
                Object name = entry.get("name");
                if (name != null) {
                    typed.setAttribute("name", scalarText(name));
                }
                fillValue(document, typed, typedDef, typedValue);
            } else {
                throw new CitrusRuntimeException(
                        "Cannot convert custom endpoint '%s' to XML: unsupported endpoint type"
                                .formatted(typedKey));
            }
            return;
        }

        Element endpoint = createElement(document, container, "endpoint", endpointDef);
        @SuppressWarnings("unchecked")
        Map<Object, Object> endpointMap = (Map<Object, Object>) (Map<?, ?>) entry;
        fillElement(document, endpoint, endpointDef.complexType(), endpointMap, "endpoint");
    }

    private static boolean isEndpointField(ComplexType endpointsType, String key) {
        ElementDef endpointDef = endpointsType.element("endpoint");
        ComplexType endpointType = endpointDef != null ? endpointDef.complexType() : null;
        if (endpointType != null) {
            if (resolveAttribute(endpointType, key) != null) {
                return true;
            }
            for (ElementDef def : endpointType.elements) {
                if (camel(def.name).equals(key)) {
                    return true;
                }
            }
        }
        return "properties".equals(key);
    }

    private static Object yamlNode(org.yaml.snakeyaml.nodes.Node node) {
        if (node == null) {
            return null;
        }
        if (node.getNodeId() == NodeId.scalar) {
            ScalarNode scalar = (ScalarNode) node;
            return Tag.NULL.equals(scalar.getTag()) ? null : scalar.getValue();
        }
        if (node.getNodeId() == NodeId.sequence) {
            List<Object> result = new ArrayList<>();
            for (org.yaml.snakeyaml.nodes.Node item : ((SequenceNode) node).getValue()) {
                result.add(yamlNode(item));
            }
            return result;
        }
        if (node.getNodeId() == NodeId.mapping) {
            Map<Object, Object> result = new LinkedHashMap<>();
            for (NodeTuple tuple : ((MappingNode) node).getValue()) {
                Object key = yamlNode(tuple.getKeyNode());
                if (key == null) {
                    throw new CitrusRuntimeException("YAML test source contains a null key");
                }
                result.put(String.valueOf(key), yamlNode(tuple.getValueNode()));
            }
            return result;
        }
        return null;
    }

    private static void fillTestActions(Document document, Element container, Object value) {
        if (value instanceof List<?> list) {
            for (Object item : list) {
                fillActionContainer(document, container, item);
            }
        } else if (value instanceof Map<?, ?>) {
            fillActionContainer(document, container, value);
        }
    }

    private static void fillActionContainer(Document document, Element container, Object value) {
        if (value == null) {
            return;
        }
        if (value instanceof List<?> list) {
            for (Object item : list) {
                fillActionContainer(document, container, item);
            }
            return;
        }
        if (!(value instanceof Map<?, ?> map)) {
            return;
        }
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (entry.getKey() == null) {
                continue;
            }
            String normalized = camel(String.valueOf(entry.getKey()));
            String xmlName = xmlActionName(normalized);
            ElementDef def = XsdModel.INSTANCE.actionElement(xmlName);
            Element action = createElement(document, container, xmlName, def);
            Object content = entry.getValue();
            fillActionValue(document, action, def, content);
        }
    }

    private static void fillActionValue(Document document, Element action, ElementDef def, Object content) {
        if (content == null) {
            return;
        }
        ComplexType type = def != null ? def.complexType() : null;
        if (content instanceof Map<?, ?> map) {
            if (type != null) {
                @SuppressWarnings("unchecked")
                Map<Object, Object> cast = (Map<Object, Object>) map;
                fillElement(document, action, type, cast, def.name);
            } else {
                fillGeneric(document, action, map);
            }
        } else if (type != null) {
            fillValue(document, action, def, content);
        } else {
            action.setTextContent(scalarText(content));
        }
    }

    private static void fillGeneric(Document document, Element element, Map<?, ?> map) {
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (entry.getKey() == null) {
                continue;
            }
            String key = camel(String.valueOf(entry.getKey()));
            Object value = entry.getValue();
            if (value instanceof Map<?, ?> childMap) {
                Element child = createElement(document, element, camelToKebab(key), null);
                fillGeneric(document, child, childMap);
            } else if (value instanceof List<?> list) {
                for (Object item : list) {
                    if (item instanceof Map<?, ?> childMap) {
                        Element child = createElement(document, element, camelToKebab(key), null);
                        fillGeneric(document, child, childMap);
                    } else {
                        Element child = createElement(document, element, camelToKebab(key), null);
                        child.setTextContent(scalarText(item));
                    }
                }
            } else if (value != null) {
                if (!"value".equals(key)) {
                    element.setAttribute(camelToKebab(key), scalarText(value));
                } else {
                    element.setTextContent(scalarText(value));
                }
            }
        }
    }

    private static void fillSimpleContent(Element element, Map<?, ?> map) {
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null) {
                continue;
            }
            String key = camel(String.valueOf(entry.getKey()));
            if ("value".equals(key)) {
                element.setTextContent(scalarText(entry.getValue()));
            } else {
                element.setAttribute(camelToKebab(key), scalarText(entry.getValue()));
            }
        }
    }

    private static void writeFlatProperties(Document document, Element target, Object value) {
        if (value instanceof Map<?, ?> map) {
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                Element property = createElement(document, target, "property", null);
                property.setAttribute("name", String.valueOf(entry.getKey()));
                if (entry.getValue() != null) {
                    property.setAttribute("value", scalarText(entry.getValue()));
                }
            }
        }
    }

    private static void writePropertyEntries(Document document, Element target, Object value) {
        if (value instanceof Map<?, ?> map) {
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                Element property = createElement(document, target, "property", null);
                property.setAttribute("name", String.valueOf(entry.getKey()));
                if (entry.getValue() != null) {
                    property.setAttribute("value", scalarText(entry.getValue()));
                }
            }
        } else if (value instanceof List<?> list) {
            for (Object item : list) {
                if (item instanceof Map<?, ?> itemMap) {
                    Element property = createElement(document, target, "property", null);
                    Object name = findRaw(itemMap, "name");
                    Object val = findRaw(itemMap, "value");
                    if (name != null) {
                        property.setAttribute("name", scalarText(name));
                    }
                    if (val != null) {
                        property.setAttribute("value", scalarText(val));
                    }
                }
            }
        }
    }

    private static Element createElement(Document document, Element parent, String name, ElementDef def) {
        Element element = document.createElementNS(TEST_NS, name);
        parent.appendChild(element);
        return element;
    }

    private static void appendInnerXml(Document document, Element wrapper, String xml) {
        String withoutDeclaration = xml.replaceFirst("(?s)^\\s*<\\?xml[^>]*\\?>", "");
        try {
            Document fragment = parseXml("<root>" + withoutDeclaration + "</root>");
            NodeList nodes = fragment.getDocumentElement().getChildNodes();
            List<Node> toImport = new ArrayList<>();
            for (int i = 0; i < nodes.getLength(); i++) {
                Node node = nodes.item(i);
                if (node instanceof Element || (node.getNodeType() == Node.TEXT_NODE
                        && !node.getTextContent().isBlank())) {
                    toImport.add(node);
                }
            }
            if (toImport.isEmpty()) {
                wrapper.setTextContent(xml);
                return;
            }
            for (Node node : toImport) {
                wrapper.appendChild(document.importNode(node, true));
            }
        } catch (Exception e) {
            wrapper.setTextContent(xml);
        }
    }

    // ---------------------------------------------------------------------
    // Utilities
    // ---------------------------------------------------------------------

    private static Object find(Map<Object, Object> map, String normalizedKey) {
        for (Map.Entry<Object, Object> entry : map.entrySet()) {
            if (entry.getKey() != null && camel(String.valueOf(entry.getKey())).equals(normalizedKey)) {
                return entry.getValue();
            }
        }
        return null;
    }

    private static Object findRaw(Map<?, ?> map, String normalizedKey) {
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (entry.getKey() != null && camel(String.valueOf(entry.getKey())).equals(normalizedKey)) {
                return entry.getValue();
            }
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static Map<Object, Object> asMap(Object value) {
        if (value instanceof Map<?, ?> map) {
            return (Map<Object, Object>) map;
        }
        throw new CitrusRuntimeException("Expected a mapping in YAML test source");
    }

    private static String scalarText(Object value) {
        if (value instanceof Boolean bool) {
            return Boolean.toString(bool);
        }
        return String.valueOf(value);
    }

    private static Object parseScalar(String value, String typeName) {
        String type = typeName == null ? "" : typeName;
        if (value == null) {
            return "";
        }
        switch (type) {
            case "boolean":
                if ("true".equalsIgnoreCase(value) || "false".equalsIgnoreCase(value)) {
                    return Boolean.parseBoolean(value);
                }
                return value;
            case "int":
            case "integer":
            case "short":
            case "byte":
                try {
                    return Integer.valueOf(value);
                } catch (NumberFormatException e) {
                    return value;
                }
            case "long":
                try {
                    return Long.valueOf(value);
                } catch (NumberFormatException e) {
                    return value;
                }
            case "double":
            case "float":
            case "decimal":
                try {
                    return Double.valueOf(value);
                } catch (NumberFormatException e) {
                    return value;
                }
            default:
                return value;
        }
    }

    private static boolean looksLikeXml(String value) {
        String stripped = value.stripLeading();
        return stripped.startsWith("<");
    }

    private static String yamlActionName(String xmlName) {
        return switch (xmlName) {
            case "purge-endpoint" -> "purge";
            case "trace-variables", "trace" -> "trace";
            case "finally" -> "doFinally";
            default -> camel(xmlName);
        };
    }

    private static String xmlActionName(String normalizedYamlName) {
        return switch (normalizedYamlName) {
            case "purge", "purgeEndpoint" -> "purge-endpoint";
            case "doFinally" -> "finally";
            case "trace", "traceVariables" -> "trace-variables";
            default -> camelToKebab(normalizedYamlName);
        };
    }

    public static String camel(String value) {
        String input = value;
        int colon = input.indexOf(':');
        if (colon >= 0) {
            input = input.substring(colon + 1);
        }
        StringBuilder result = new StringBuilder();
        boolean upper = false;
        for (int i = 0; i < input.length(); i++) {
            char ch = input.charAt(i);
            if (ch == '-' || ch == '_' || ch == ' ') {
                upper = true;
                continue;
            }
            if (upper) {
                result.append(Character.toUpperCase(ch));
                upper = false;
            } else {
                result.append(ch);
            }
        }
        return result.toString();
    }

    private static String camelToKebab(String value) {
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (Character.isUpperCase(ch)) {
                if (i > 0) {
                    result.append('-');
                }
                result.append(Character.toLowerCase(ch));
            } else {
                result.append(ch);
            }
        }
        return result.toString();
    }

    private static String local(Element element) {
        String name = element.getLocalName();
        if (name != null && !name.isEmpty()) {
            return name;
        }
        name = element.getTagName();
        int colon = name.indexOf(':');
        return colon >= 0 ? name.substring(colon + 1) : name;
    }

    private static List<Element> childElements(Element parent) {
        List<Element> children = new ArrayList<>();
        for (Node node = parent.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node instanceof Element element) {
                children.add(element);
            }
        }
        return children;
    }
}
