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
import org.citrusframework.yaml.actions.CreateVariables;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.TypeDescription;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.error.YAMLException;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
