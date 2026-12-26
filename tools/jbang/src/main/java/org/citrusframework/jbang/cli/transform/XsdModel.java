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

import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.xml.parsers.DocumentBuilderFactory;

import org.citrusframework.exceptions.CitrusRuntimeException;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * Small XSD reader used by the DSL transformers to map between XML element/attribute names and the
 * camel case keys used in the YAML DSL. It only needs the structural parts of the schema.
 */
final class XsdModel {

    static final XsdModel INSTANCE = new XsdModel();

    private final Map<String, Element> complexTypeNodes = new LinkedHashMap<>();
    private final Map<String, Element> groupNodes = new LinkedHashMap<>();
    private final Map<String, Element> attributeGroupNodes = new LinkedHashMap<>();
    private final Map<String, ElementDef> globalElements = new LinkedHashMap<>();
    private final Map<String, ComplexType> complexTypes = new LinkedHashMap<>();

    private XsdModel() {
        try (InputStream in = XsdModel.class.getResourceAsStream(
                "/org/citrusframework/schema/xml/testcase/citrus-testcase.xsd")) {
            if (in == null) {
                throw new CitrusRuntimeException("Unable to find Citrus XML testcase schema");
            }
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            Document document = factory.newDocumentBuilder().parse(in);
            Element root = document.getDocumentElement();

            NodeList children = root.getChildNodes();
            for (int i = 0; i < children.getLength(); i++) {
                Node node = children.item(i);
                if (!(node instanceof Element element)) {
                    continue;
                }
                if (!"http://www.w3.org/2001/XMLSchema".equals(element.getNamespaceURI())) {
                    continue;
                }
                String local = element.getLocalName();
                String name = element.getAttribute("name");
                if ("complexType".equals(local) && !name.isEmpty()) {
                    complexTypeNodes.put(name, element);
                } else if ("group".equals(local) && !name.isEmpty()) {
                    groupNodes.put(name, element);
                } else if ("attributeGroup".equals(local) && !name.isEmpty()) {
                    attributeGroupNodes.put(name, element);
                } else if ("element".equals(local) && !name.isEmpty()) {
                    globalElements.put(name, parseElement(element));
                }
            }
            // Build all types while the class is initializing so other threads never see partially built entries.
            for (String typeName : new ArrayList<>(complexTypeNodes.keySet())) {
                type(typeName);
            }
        } catch (CitrusRuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new CitrusRuntimeException("Failed to read Citrus XML testcase schema", e);
        }
    }

    synchronized ComplexType type(String name) {
        if (name == null) {
            return null;
        }
        if (complexTypes.containsKey(name)) {
            return complexTypes.get(name);
        }
        Element node = complexTypeNodes.get(name);
        if (node == null) {
            return null;
        }
        // Put a placeholder first to guard against recursive definitions.
        ComplexType type = new ComplexType(name);
        complexTypes.put(name, type);
        fillComplexType(node, type);
        return type;
    }

    ElementDef element(String name) {
        return globalElements.get(name);
    }

    ElementDef actionElement(String name) {
        ElementDef def = globalElements.get(name);
        return def != null ? def : new ElementDef(name, "xs:string");
    }

    private void fillComplexType(Element node, ComplexType type) {
        List<Element> children = childElements(node);
        Element extension = null;
        for (Element child : children) {
            String local = child.getLocalName();
            if ("complexContent".equals(local) || "simpleContent".equals(local)) {
                type.simpleContent = "simpleContent".equals(local);
                for (Element content : childElements(child)) {
                    if ("extension".equals(content.getLocalName()) || "restriction".equals(content.getLocalName())) {
                        extension = content;
                        String base = localName(content.getAttribute("base"));
                        if (!base.startsWith("xs:") && complexTypeNodes.containsKey(base)) {
                            ComplexType baseType = type(base);
                            if (baseType != null) {
                                type.attributes.putAll(baseType.attributes);
                                for (ElementDef def : baseType.elements) {
                                    type.elements.add(def.copy());
                                }
                                type.anyWildcard |= baseType.anyWildcard;
                            }
                        }
                    }
                }
            }
        }

        Element container = node;
        if (extension != null) {
            type.simpleContent = node.getElementsByTagNameNS("http://www.w3.org/2001/XMLSchema", "simpleContent")
                    .getLength() > 0;
            container = extension;
            for (Element attr : childElements(extension)) {
                if ("attribute".equals(attr.getLocalName())) {
                    String attrName = attr.getAttribute("name");
                    type.attributes.put(attrName, new AttributeDef(attrName, attr.getAttribute("type")));
                }
            }
        }

        for (Element child : childElements(container)) {
            String local = child.getLocalName();
            if ("sequence".equals(local) || "choice".equals(local) || "all".equals(local)) {
                parseParticles(child, type);
            } else if ("group".equals(local)) {
                parseGroup(child, type, false);
            } else if ("attributeGroup".equals(local)) {
                parseAttributeGroup(child, type, new HashSet<>());
            } else if ("attribute".equals(local)) {
                String attrName = child.getAttribute("name");
                type.attributes.put(attrName, new AttributeDef(attrName, child.getAttribute("type")));
            }
        }
    }

    private void parseAttributeGroup(Element node, ComplexType type, Set<String> visited) {
        String ref = localName(node.getAttribute("ref"));
        Element group = node;
        if (!ref.isEmpty()) {
            if (!visited.add(ref)) {
                return;
            }
            group = attributeGroupNodes.get(ref);
            if (group == null) {
                return;
            }
        }
        for (Element child : childElements(group)) {
            String local = child.getLocalName();
            if ("attribute".equals(local)) {
                String attrName = child.getAttribute("name");
                type.attributes.put(attrName, new AttributeDef(attrName, child.getAttribute("type")));
            } else if ("attributeGroup".equals(local)) {
                parseAttributeGroup(child, type, visited);
            }
        }
    }

    private void parseParticles(Element container, ComplexType type) {
        parseParticles(container, type, false);
    }

    private void parseParticles(Element container, ComplexType type, boolean inheritedRepeated) {
        boolean repeated = inheritedRepeated || isRepeated(container);
        for (Element child : childElements(container)) {
            String local = child.getLocalName();
            if ("sequence".equals(local) || "choice".equals(local) || "all".equals(local)) {
                parseParticles(child, type, repeated);
            } else if ("group".equals(local)) {
                parseGroup(child, type, repeated);
            } else if ("element".equals(local)) {
                ElementDef def = parseElement(child);
                if (repeated) {
                    def.repeated = true;
                }
                type.elements.add(def);
            } else if ("any".equals(local)) {
                type.anyWildcard = true;
            }
        }
    }

    private void parseGroup(Element groupRef, ComplexType type, boolean inheritedRepeated) {
        String ref = localName(groupRef.getAttribute("ref"));
        Element group = groupNodes.get(ref);
        if (group != null) {
            parseParticles(group, type, inheritedRepeated || isRepeated(groupRef));
        }
    }

    private ElementDef parseElement(Element node) {
        String ref = node.getAttribute("ref");
        if (!ref.isEmpty()) {
            ElementDef referenced = globalElements.get(localName(ref));
            if (referenced != null) {
                ElementDef copy = referenced.copy();
                if (isRepeated(node)) {
                    copy.repeated = true;
                }
                return copy;
            }
            return new ElementDef(localName(ref), "xs:string");
        }

        String name = node.getAttribute("name");
        String typeName = localName(node.getAttribute("type"));
        ElementDef def = new ElementDef(name, typeName);
        def.repeated = isRepeated(node);
        if (typeName.isEmpty()) {
            for (Element child : childElements(node)) {
                if ("complexType".equals(child.getLocalName())) {
                    ComplexType inline = new ComplexType(null);
                    fillComplexType(child, inline);
                    def.inlineType = inline;
                } else if ("simpleType".equals(child.getLocalName())) {
                    def.typeName = "xs:string";
                }
            }
        }
        return def;
    }

    private static boolean isRepeated(Element node) {
        String max = node.getAttribute("maxOccurs");
        if (max.isEmpty() || "1".equals(max)) {
            return false;
        }
        return "unbounded".equals(max) || Integer.parseInt(max) > 1;
    }

    private static List<Element> childElements(Element parent) {
        List<Element> result = new ArrayList<>();
        NodeList nodes = parent.getChildNodes();
        for (int i = 0; i < nodes.getLength(); i++) {
            if (nodes.item(i) instanceof Element element) {
                result.add(element);
            }
        }
        return result;
    }

    private static String localName(String qName) {
        int idx = qName.indexOf(':');
        return idx >= 0 ? qName.substring(idx + 1) : qName;
    }

    static final class ComplexType {
        final String name;
        final Map<String, AttributeDef> attributes = new LinkedHashMap<>();
        final List<ElementDef> elements = new ArrayList<>();
        boolean simpleContent;
        boolean anyWildcard;

        ComplexType(String name) {
            this.name = name;
        }

        ElementDef element(String name) {
            for (ElementDef def : elements) {
                if (def.name.equals(name)) {
                    return def;
                }
            }
            return null;
        }

        ComplexType resolve(ElementDef def) {
            if (def == null) {
                return null;
            }
            if (def.inlineType != null) {
                return def.inlineType;
            }
            return def.typeName == null ? null : INSTANCE.type(def.typeName);
        }
    }

    static final class AttributeDef {
        final String name;
        final String typeName;

        AttributeDef(String name, String typeName) {
            this.name = name;
            this.typeName = typeName == null ? "" : localName(typeName);
        }
    }

    static final class ElementDef {
        final String name;
        String typeName;
        ComplexType inlineType;
        boolean repeated;

        ElementDef(String name, String typeName) {
            this.name = name;
            this.typeName = typeName == null ? "" : typeName;
        }

        ElementDef copy() {
            ElementDef copy = new ElementDef(name, typeName);
            copy.inlineType = inlineType;
            copy.repeated = repeated;
            return copy;
        }

        ComplexType complexType() {
            if (inlineType != null) {
                return inlineType;
            }
            return INSTANCE.type(typeName);
        }
    }
}
