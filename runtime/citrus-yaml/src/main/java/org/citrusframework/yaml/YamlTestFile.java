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

package org.citrusframework.yaml;

import java.util.ArrayList;
import java.util.List;

import org.citrusframework.TestActionBuilder;
import org.citrusframework.TestCase;
import org.citrusframework.TestCaseMetaInfo;
import org.citrusframework.api.yaml.SchemaProperty;
import org.citrusframework.base.DefaultTestCase;
import org.citrusframework.common.MultiTestDefinition;
import org.citrusframework.exceptions.CitrusRuntimeException;

/**
 * Root type of a YAML test file. A file without the {@code test-suite} key is a single test case, exactly as
 * {@link YamlTestCase}. A file with a {@code test-suite} root holds several test cases that share setup and
 * teardown through the four hooks.
 *
 * @since 5.3
 */
public class YamlTestFile extends YamlTestCase {

    private String name;
    private String description;

    private final List<String> singleTestKeys = new ArrayList<>();

    /** Flat multi-test keys kept parseable so old files fail with a pointer to the new root */
    private final List<String> misplacedRootKeys = new ArrayList<>();

    private List<Variable> rootVariables;
    private boolean hasRootVariables;
    private TestSuite testSuite;

    @Override
    public void setName(String name) {
        this.name = name;
        singleTestKeys.add("name");
        super.setName(name);
    }

    @Override
    public void setDescription(String description) {
        this.description = description;
        singleTestKeys.add("description");
        super.setDescription(description);
    }

    @Override
    public void setAuthor(String author) {
        singleTestKeys.add("author");
        super.setAuthor(author);
    }

    @Override
    public void setStatus(TestCaseMetaInfo.Status status) {
        singleTestKeys.add("status");
        super.setStatus(status);
    }

    @Override
    public void setVariables(List<Variable> variables) {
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
    public void setEndpoints(List<Endpoint> endpoints) {
        singleTestKeys.add("endpoints");
        super.setEndpoints(endpoints);
    }

    @Override
    public void setConfiguration(Configuration configuration) {
        singleTestKeys.add("configuration");
        super.setConfiguration(configuration);
    }

    @Override
    public void setActions(List<TestActions> actions) {
        singleTestKeys.add("actions");
        super.setActions(actions);
    }

    @Override
    public void setFinally(List<TestActions> actions) {
        singleTestKeys.add("finally");
        super.setFinally(actions);
    }

    @SchemaProperty(description = "The test suite of a multi-test file. A file with this key holds several tests that share setup and teardown.")
    public void setTestSuite(TestSuite testSuite) {
        this.testSuite = testSuite;
    }

    /**
     * Flat multi-test key of the old root form. Recorded and rejected by {@link #validateRoot(String)}.
     */
    public void setTests(List<Entry> tests) {
        misplacedRootKeys.add("tests");
    }

    /**
     * Flat multi-test key of the old root form. Recorded and rejected by {@link #validateRoot(String)}.
     */
    public void setBeforeAll(List<TestActions> actions) {
        misplacedRootKeys.add("beforeAll");
    }

    /**
     * Flat multi-test key of the old root form. Recorded and rejected by {@link #validateRoot(String)}.
     */
    public void setBeforeEach(List<TestActions> actions) {
        misplacedRootKeys.add("beforeEach");
    }

    /**
     * Flat multi-test key of the old root form. Recorded and rejected by {@link #validateRoot(String)}.
     */
    public void setAfterEach(List<TestActions> actions) {
        misplacedRootKeys.add("afterEach");
    }

    /**
     * Flat multi-test key of the old root form. Recorded and rejected by {@link #validateRoot(String)}.
     */
    public void setAfterAll(List<TestActions> actions) {
        misplacedRootKeys.add("afterAll");
    }

    /**
     * Checks whether the file holds several test cases.
     * @return true when the file declares a {@code test-suite} root.
     */
    public boolean isMultiTest() {
        return testSuite != null;
    }

    /**
     * Validates the root keys of the file. A flat multi-test form without the {@code test-suite} root and
     * single-test keys next to a {@code test-suite} root are rejected.
     * @param defaultName the display name to use when the file has no name.
     * @throws CitrusRuntimeException when the root mixes single-test keys with the {@code test-suite} root
     * or declares flat multi-test keys without it.
     */
    public void validateRoot(String defaultName) {
        String fileName = resolveFileName(defaultName);

        if (testSuite == null) {
            if (!misplacedRootKeys.isEmpty()) {
                throw new CitrusRuntimeException("Multi-test file '%s': '%s' belongs under 'test-suite'"
                        .formatted(fileName, misplacedRootKeys.get(0)));
            }
            return;
        }

        if (!singleTestKeys.isEmpty()) {
            throw new CitrusRuntimeException("Multi-test file '%s' must not declare '%s' next to 'test-suite'"
                    .formatted(fileName, singleTestKeys.get(0)));
        }

        if (!misplacedRootKeys.isEmpty()) {
            throw new CitrusRuntimeException("Multi-test file '%s': '%s' belongs under 'test-suite'"
                    .formatted(fileName, misplacedRootKeys.get(0)));
        }
    }

    /**
     * Converts this multi-test file to its format neutral definition. Callers validate the root keys with
     * {@link #validateRoot(String)} first.
     * @param defaultName the display name to use when the suite has no name.
     * @return the definition.
     * @throws CitrusRuntimeException when the file has no {@code test-suite} root.
     */
    public MultiTestDefinition toDefinition(String defaultName) {
        if (testSuite == null) {
            throw new CitrusRuntimeException("Multi-test file '%s' has no 'test-suite' root"
                    .formatted(resolveFileName(defaultName)));
        }

        String suiteName = testSuite.getName() != null ? testSuite.getName() : defaultName;

        MultiTestDefinition.Builder builder = new MultiTestDefinition.Builder()
                .name(suiteName)
                .description(testSuite.getDescription())
                .beforeAll(builders(testSuite.getBeforeAll()))
                .beforeEach(builders(testSuite.getBeforeEach()))
                .afterEach(builders(testSuite.getAfterEach()))
                .afterAll(builders(testSuite.getAfterAll()));

        if (testSuite.getTests() != null) {
            testSuite.getTests().forEach(entry -> builder.test(entry.toTestCase()));
        }

        return builder.build();
    }

    private String resolveFileName(String defaultName) {
        if (name != null) {
            return name;
        }

        if (testSuite != null && testSuite.getName() != null) {
            return testSuite.getName();
        }

        return defaultName;
    }

    private static List<TestActionBuilder<?>> builders(List<TestActions> actions) {
        if (actions == null) {
            return List.of();
        }

        return actions.stream().<TestActionBuilder<?>>map(TestActions::get).toList();
    }

    /**
     * One test case of a multi-test file. It accepts the same keys as a single-test file.
     */
    public static class Entry extends YamlTestCase {

        private boolean named;

        @Override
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

    /**
     * The root of a multi-test file. Holds the suite name, the suite hooks and the test cases.
     */
    public static class TestSuite {

        private String name;
        private String description;
        private List<TestActions> beforeAll;
        private List<TestActions> beforeEach;
        private List<TestActions> afterEach;
        private List<TestActions> afterAll;
        private List<Entry> tests;

        @SchemaProperty(description = "The name of the test suite.")
        public void setName(String name) {
            this.name = name;
        }

        @SchemaProperty(description = "The description of the test suite.")
        public void setDescription(String description) {
            this.description = description;
        }

        @SchemaProperty(description = "Test actions that run once before the first test of the file.")
        public void setBeforeAll(List<TestActions> actions) {
            this.beforeAll = actions;
        }

        @SchemaProperty(description = "Test actions that run at the start of every test of the file.")
        public void setBeforeEach(List<TestActions> actions) {
            this.beforeEach = actions;
        }

        @SchemaProperty(description = "Test actions that run at the end of every test of the file.")
        public void setAfterEach(List<TestActions> actions) {
            this.afterEach = actions;
        }

        @SchemaProperty(description = "Test actions that run once after the last test of the file.")
        public void setAfterAll(List<TestActions> actions) {
            this.afterAll = actions;
        }

        @SchemaProperty(description = "The test cases of a multi-test file.")
        public void setTests(List<Entry> tests) {
            this.tests = tests;
        }

        public String getName() {
            return name;
        }

        public String getDescription() {
            return description;
        }

        public List<TestActions> getBeforeAll() {
            return beforeAll;
        }

        public List<TestActions> getBeforeEach() {
            return beforeEach;
        }

        public List<TestActions> getAfterEach() {
            return afterEach;
        }

        public List<TestActions> getAfterAll() {
            return afterAll;
        }

        public List<Entry> getTests() {
            return tests;
        }
    }
}
