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

package org.citrusframework.openapi.generator.xml;

import org.citrusframework.TestActionBuilder;
import org.citrusframework.openapi.testapi.xml.GeneratedApiXmlAction;
import org.citrusframework.xml.actions.XmlTestActionBuilder;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.ClassPathResource;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class GeneratedXmlBindingsTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "petstore-api.xsd",
            "extpetstore-api.xsd",
            "bookservice-api.xsd"
    })
    void shouldRegisterEveryGeneratedAction(String schemaFile) throws Exception {
        ClassPathResource resource = new ClassPathResource("schema/xsd/" + schemaFile);
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);

        Document schema;
        try (InputStream input = resource.getInputStream()) {
            schema = factory.newDocumentBuilder().parse(input);
        }

        Element schemaElement = schema.getDocumentElement();
        String targetNamespace = schemaElement.getAttribute("targetNamespace");
        NodeList elements = schema.getElementsByTagNameNS(XMLConstants.W3C_XML_SCHEMA_NS_URI, "element");
        List<String> actionNames = new ArrayList<>();
        for (int i = 0; i < elements.getLength(); i++) {
            Node node = elements.item(i);
            if (node.getParentNode() == schemaElement) {
                String name = ((Element) node).getAttribute("name");
                if (name.startsWith("send-") || name.startsWith("receive-")) {
                    actionNames.add(name);
                }
            }
        }

        assertThat(actionNames).as("generated actions in %s", schemaFile).isNotEmpty();
        for (String actionName : actionNames) {
            assertThat(XmlTestActionBuilder.lookup(actionName, targetNamespace))
                    .as("builder for %s:%s", targetNamespace, actionName)
                    .isPresent()
                    .get()
                    .isInstanceOf(TestActionBuilder.class)
                    .isInstanceOf(GeneratedApiXmlAction.class);
        }
    }
}
