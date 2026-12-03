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

import java.util.List;

import org.citrusframework.TestActionBuilder;
import org.citrusframework.actions.CreateVariablesAction;
import org.citrusframework.common.MultiTestDefinition;
import org.citrusframework.yaml.actions.CreateVariables;
import org.citrusframework.yaml.container.Template;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.TypeDescription;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.error.YAMLException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CitrusYamlConstructorTest {

    private final Yaml yaml = new Yaml(new CitrusYamlConstructor(YamlTestCase.class, new LoaderOptions()));

    @Test
    void shouldAcceptMapShorthandForVariables() {
        YamlTestCase testCase = yaml.load("""
                variables:
                  greeting: hello
                  answer: 42
                """);

        assertEquals("hello", testCase.getTestCase().getVariableDefinitions().get("greeting"));
        assertEquals("42", testCase.getTestCase().getVariableDefinitions().get("answer"));
    }

    @Test
    void shouldPreserveListForm() {
        YamlTestCase testCase = yaml.load("""
                variables:
                  - name: greeting
                    value: hello
                  - name: answer
                    value: 42
                """);

        assertEquals("hello", testCase.getTestCase().getVariableDefinitions().get("greeting"));
        assertEquals("42", testCase.getTestCase().getVariableDefinitions().get("answer"));
    }

    @Test
    void shouldAcceptFlowStyleMapShorthand() {
        YamlTestCase testCase = yaml.load("""
                variables: {greeting: hello, answer: 42}
                """);

        assertEquals("hello", testCase.getTestCase().getVariableDefinitions().get("greeting"));
        assertEquals("42", testCase.getTestCase().getVariableDefinitions().get("answer"));
    }

    @Test
    void shouldAcceptEmptyMapShorthand() {
        YamlTestCase testCase = yaml.load("""
                variables: {}
                """);

        assertTrue(testCase.getTestCase().getVariableDefinitions().isEmpty());
    }

    @Test
    void shouldPreserveKeyOrderInShorthand() {
        YamlTestCase testCase = yaml.load("""
                variables:
                  second: two
                  first: one
                """);

        assertEquals(List.of("second", "first"),
                List.copyOf(testCase.getTestCase().getVariableDefinitions().keySet()));
    }

    @Test
    void shouldReuseAliasOfScalarInShorthand() {
        YamlTestCase testCase = yaml.load("""
                name: &testName mapShorthandTest
                variables:
                  greeting: *testName
                """);

        assertEquals("mapShorthandTest", testCase.getTestCase().getVariableDefinitions().get("greeting"));
    }

    @Test
    void shouldReuseAliasAcrossShorthandEntries() {
        YamlTestCase testCase = yaml.load("""
                variables:
                  first: &value hello
                  second: *value
                """);

        assertEquals("hello", testCase.getTestCase().getVariableDefinitions().get("first"));
        assertEquals("hello", testCase.getTestCase().getVariableDefinitions().get("second"));
    }

    /**
     * SnakeYAML allows duplicate keys by default, so the shorthand keeps the last value
     * instead of failing. This pins the current loader behavior.
     */
    @Test
    void shouldKeepLastValueForDuplicateKeysInShorthand() {
        YamlTestCase testCase = yaml.load("""
                variables:
                  greeting: one
                  greeting: two
                """);

        assertEquals("two", testCase.getTestCase().getVariableDefinitions().get("greeting"));
    }

    @Test
    void shouldFailOnMergeKeyInShorthand() {
        assertThrows(YAMLException.class, () -> yaml.load("""
                variables:
                  <<: {name: greeting, value: hello}
                """));
    }

    @Test
    void shouldRewriteShorthandInsideActionBeans() {
        CitrusYamlConstructor constructor = new CitrusYamlConstructor(YamlTestCase.class, new LoaderOptions());
        TypeDescription actions = new TypeDescription(TestActions.class);
        actions.substituteProperty("createVariables", CreateVariables.class, "getAction", "setAction",
                TestActionBuilder.class);
        constructor.addTypeDescription(actions);

        YamlTestCase testCase = new Yaml(constructor).load("""
                actions:
                  - createVariables:
                      variables:
                        greeting: hello
                        answer: 42
                """);

        CreateVariablesAction action = (CreateVariablesAction) testCase.getTestCase().getActionBuilders().get(0).build();
        assertEquals("hello", action.getVariables().get("greeting"));
        assertEquals("42", action.getVariables().get("answer"));
    }

    @Test
    void shouldAcceptMapShorthandInMultiTestRoot() {
        YamlTestFile testFile = new Yaml(new CitrusYamlConstructor(YamlTestFile.class, new LoaderOptions())).load("""
                testSuite:
                  tests:
                    - name: first
                      variables:
                        greeting: hello
                    - name: second
                      variables:
                        answer: 42
                """);

        assertTrue(testFile.isMultiTest());
        MultiTestDefinition definition = testFile.toDefinition("file");
        assertEquals(2, definition.getTests().size());
        assertEquals("hello", definition.getTests().get(0).getVariableDefinitions().get("greeting"));
        assertEquals("42", definition.getTests().get(1).getVariableDefinitions().get("answer"));
    }

    @Test
    void shouldAcceptMapShorthandForTemplateParameters() {
        Template template = new Yaml(new CitrusYamlConstructor(Template.class, new LoaderOptions())).load("""
                name: myTemplate
                parameters:
                  timeout: 5000
                  maxRetries: 3
                actions:
                  - echo:
                      message: hello
                """);

        org.citrusframework.container.Template action = template.build();
        assertNotNull(action);
        assertEquals("myTemplate", action.getTemplateName());
        assertEquals("5000", action.getParameter().get("timeout"));
        assertEquals("3", action.getParameter().get("maxRetries"));
    }

    @Test
    void shouldAcceptMapShorthandForMessageHeaders() {
        org.citrusframework.yaml.actions.Message message =
                new Yaml(new CitrusYamlConstructor(org.citrusframework.yaml.actions.Message.class, new LoaderOptions())).load("""
                        headers:
                          operation: sayHello
                          requestId: 42
                        """);

        List<org.citrusframework.yaml.actions.Message.Header> headers = message.getHeaders();
        assertEquals(2, headers.size());
        assertEquals("operation", headers.get(0).getName());
        assertEquals("sayHello", headers.get(0).getValue());
        assertEquals("requestId", headers.get(1).getName());
        assertEquals("42", headers.get(1).getValue());
    }

    @Test
    void shouldNotRewriteNonScalarShorthandValues() {
        assertThrows(YAMLException.class, () -> yaml.load("""
                variables:
                  greeting:
                    value: hello
                """));
    }

    @Test
    void shouldNotRewriteBeansWithoutNameValuePair() {
        assertThrows(YAMLException.class, () -> yaml.load("""
                endpoints:
                  foo: bar
                """));
    }

}
