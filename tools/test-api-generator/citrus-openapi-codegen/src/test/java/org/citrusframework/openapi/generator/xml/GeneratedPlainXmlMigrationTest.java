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

import java.net.URI;
import java.util.HashSet;
import java.util.Set;

import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.w3c.dom.Element;

import static org.assertj.core.api.Assertions.assertThat;

class GeneratedPlainXmlMigrationTest {

    private static final String PLAIN_XML_NAMESPACE = "http://citrusframework.org/schema/xml/testcase";
    private static final String SPRING_BEANS_NAMESPACE = "http://www.springframework.org/schema/beans";

    @Test
    void allGeneratedFixturesUsePlainXmlRoot() throws Exception {
        Resource[] resources = new PathMatchingResourcePatternResolver()
                .getResources("classpath*:org/citrusframework/openapi/generator/GeneratedApiTest/*.xml");
        Set<URI> fixtures = new HashSet<>();
        for (Resource resource : resources) {
            fixtures.add(resource.getURI());
        }
        assertThat(fixtures).isNotEmpty();

        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        for (URI fixture : fixtures) {
            Element root = factory.newDocumentBuilder().parse(fixture.toString()).getDocumentElement();
            assertThat(root.getLocalName()).as("root element in %s", fixture).isEqualTo("test");
            assertThat(root.getNamespaceURI()).as("root namespace in %s", fixture).isEqualTo(PLAIN_XML_NAMESPACE);
            assertThat(root.getElementsByTagNameNS(SPRING_BEANS_NAMESPACE, "*").getLength())
                    .as("Spring beans elements in %s", fixture).isZero();
        }
    }
}
