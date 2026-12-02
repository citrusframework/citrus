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

package org.citrusframework.xml;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.xml.namespace.QName;

import jakarta.xml.bind.annotation.XmlAccessType;
import jakarta.xml.bind.annotation.XmlAccessorType;
import jakarta.xml.bind.annotation.XmlAnyAttribute;
import jakarta.xml.bind.annotation.XmlAnyElement;
import jakarta.xml.bind.annotation.XmlAttribute;
import jakarta.xml.bind.annotation.XmlElement;
import jakarta.xml.bind.annotation.XmlElementWrapper;
import jakarta.xml.bind.annotation.XmlRootElement;
import org.citrusframework.TestActionBuilder;
import org.citrusframework.base.DefaultTestCase;
import org.citrusframework.common.MultiTestDefinition;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.w3c.dom.Element;

/**
 * Root of an XML file that holds several tests. A file with the root element {@code test-suite} runs one test per
 * {@code test} entry of its {@code tests} list; the tests share setup and teardown through the four hooks.
 * A file with the root element {@code test} is a single test case, exactly as {@link XmlTestCase}.
 *
 * @since 5.3
 */
@XmlRootElement(name = "test-suite")
@XmlAccessorType(XmlAccessType.NONE)
public class XmlTestFile {

    @XmlAttribute
    private String name;

    @XmlElement
    private String description;

    @XmlElement(name = "before-all")
    private TestActions beforeAll;
    @XmlElement(name = "before-each")
    private TestActions beforeEach;
    @XmlElement(name = "after-each")
    private TestActions afterEach;
    @XmlElement(name = "after-all")
    private TestActions afterAll;

    @XmlElementWrapper(name = "tests")
    @XmlElement(name = "test")
    private List<Entry> tests;

    /** Attributes that belong to a single test case, such as {@code author} or {@code status}. */
    @XmlAnyAttribute
    private Map<QName, String> unknownAttributes = new HashMap<>();

    /** Child elements that belong to a single test case, not to the suite root. */
    @XmlAnyElement
    private List<Element> unknownElements = new ArrayList<>();

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public void setBeforeAll(TestActions actions) {
        this.beforeAll = actions;
    }

    public void setBeforeEach(TestActions actions) {
        this.beforeEach = actions;
    }

    public void setAfterEach(TestActions actions) {
        this.afterEach = actions;
    }

    public void setAfterAll(TestActions actions) {
        this.afterAll = actions;
    }

    public void setTests(List<Entry> tests) {
        this.tests = tests;
    }

    /**
     * Converts this multi-test file to its format neutral definition.
     * @param defaultName the display name to use when the file has no name.
     * @return the definition.
     */
    public MultiTestDefinition toDefinition(String defaultName) {
        String fileName = name != null ? name : defaultName;

        String unknownDeclaration = firstUnknownDeclaration();
        if (unknownDeclaration != null) {
            throw new CitrusRuntimeException("Multi-test file '%s' must not declare '%s' on the suite root"
                    .formatted(fileName, unknownDeclaration));
        }

        MultiTestDefinition.Builder builder = new MultiTestDefinition.Builder()
                .name(fileName)
                .description(description)
                .beforeAll(builders(beforeAll))
                .beforeEach(builders(beforeEach))
                .afterEach(builders(afterEach))
                .afterAll(builders(afterAll));

        if (tests != null) {
            tests.forEach(entry -> builder.test(entry.toTestCase()));
        }

        return builder.build();
    }

    private String firstUnknownDeclaration() {
        if (!unknownElements.isEmpty()) {
            return unknownElements.get(0).getLocalName();
        }

        return unknownAttributes.keySet().stream()
                .filter(attribute -> attribute.getNamespaceURI() == null || attribute.getNamespaceURI().isEmpty())
                .map(QName::getLocalPart)
                .findFirst()
                .orElse(null);
    }

    private static List<TestActionBuilder<?>> builders(TestActions actions) {
        if (actions == null) {
            return List.of();
        }

        return actions.getActionBuilders();
    }

    /**
     * One test case of a multi-test file. It accepts the same elements as a single test case.
     */
    public static class Entry extends XmlTestCase {

        private boolean named;

        @Override
        @XmlAttribute
        public void setName(String name) {
            this.named = true;
            super.setName(name);
        }

        /**
         * Gets the test case of this entry. An entry without name gets no name, so validation can report it.
         */
        DefaultTestCase toTestCase() {
            DefaultTestCase testCase = (DefaultTestCase) getTestCase();
            if (!named) {
                testCase.setName(null);
            }
            return testCase;
        }
    }
}
