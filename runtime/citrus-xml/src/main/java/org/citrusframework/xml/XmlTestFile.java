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
import java.util.List;

import jakarta.xml.bind.annotation.XmlAccessType;
import jakarta.xml.bind.annotation.XmlAccessorType;
import jakarta.xml.bind.annotation.XmlAttribute;
import jakarta.xml.bind.annotation.XmlElement;
import jakarta.xml.bind.annotation.XmlElementWrapper;
import jakarta.xml.bind.annotation.XmlRootElement;
import org.citrusframework.TestActionBuilder;
import org.citrusframework.TestCase;
import org.citrusframework.TestCaseMetaInfo;
import org.citrusframework.base.DefaultTestCase;
import org.citrusframework.common.MultiTestDefinition;
import org.citrusframework.exceptions.CitrusRuntimeException;

/**
 * Root type of an XML test file. A file without the elements {@code tests}, {@code before-all}, {@code before-each},
 * {@code after-each} and {@code after-all} is a single test case, exactly as {@link XmlTestCase}. A file with a
 * {@code tests} list holds several test cases that share setup and teardown through the four hooks.
 *
 * @since 5.3
 */
@XmlRootElement(name = "test")
@XmlAccessorType(XmlAccessType.NONE)
public class XmlTestFile extends XmlTestCase {

    private String name;
    private String description;

    private final List<String> singleTestKeys = new ArrayList<>();

    private Variables rootVariables;
    private boolean hasRootVariables;

    @XmlElementWrapper(name = "tests")
    @XmlElement(name = "test")
    private List<Entry> tests;
    @XmlElement(name = "before-all")
    private TestActions beforeAll;
    @XmlElement(name = "before-each")
    private TestActions beforeEach;
    @XmlElement(name = "after-each")
    private TestActions afterEach;
    @XmlElement(name = "after-all")
    private TestActions afterAll;

    @Override
    @XmlAttribute
    public void setName(String name) {
        this.name = name;
        super.setName(name);
    }

    @Override
    @XmlAttribute
    public void setAuthor(String author) {
        singleTestKeys.add("author");
        super.setAuthor(author);
    }

    @Override
    @XmlAttribute
    public void setStatus(TestCaseMetaInfo.Status status) {
        singleTestKeys.add("status");
        super.setStatus(status);
    }

    @Override
    @XmlElement
    public void setDescription(String description) {
        this.description = description;
        super.setDescription(description);
    }

    @Override
    @XmlElement
    public void setVariables(Variables variables) {
        singleTestKeys.add("variables");
        // Only evaluate root variable scripts after the file has been identified as a single test.
        this.rootVariables = variables;
        this.hasRootVariables = true;
    }

    @Override
    public TestCase getTestCase() {
        if (hasRootVariables && !isMultiTest()) {
            super.setVariables(rootVariables);
            hasRootVariables = false;
            rootVariables = null;
        }
        return super.getTestCase();
    }

    @Override
    @XmlElement
    public void setEndpoints(Endpoints endpoints) {
        singleTestKeys.add("endpoints");
        super.setEndpoints(endpoints);
    }

    @Override
    @XmlElement
    public void setConfiguration(Configuration configuration) {
        singleTestKeys.add("configuration");
        super.setConfiguration(configuration);
    }

    @Override
    @XmlElement
    public void setActions(TestActions actions) {
        singleTestKeys.add("actions");
        super.setActions(actions);
    }

    @Override
    @XmlElement
    public void setFinally(TestActions actions) {
        singleTestKeys.add("finally");
        super.setFinally(actions);
    }

    public void setTests(List<Entry> tests) {
        this.tests = tests;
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

    /**
     * Checks whether the file holds several test cases.
     * @return true when the file declares tests or one of the hooks.
     */
    public boolean isMultiTest() {
        return tests != null || beforeAll != null || beforeEach != null || afterEach != null || afterAll != null;
    }

    /**
     * Converts this multi-test file to its format neutral definition and validates the root keys.
     * @param defaultName the display name to use when the file has no name.
     * @return the definition.
     * @throws CitrusRuntimeException when the root combines tests with single-test keys.
     */
    public MultiTestDefinition toDefinition(String defaultName) {
        String fileName = name != null ? name : defaultName;

        if (!singleTestKeys.isEmpty()) {
            String multiTestElement = tests != null ? "'tests'" : "the multi-test hooks";
            throw new CitrusRuntimeException("Multi-test file '%s' must not combine %s with '%s'"
                    .formatted(fileName, multiTestElement, singleTestKeys.get(0)));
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
