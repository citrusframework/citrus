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

package org.citrusframework.yaml.actions;

import org.citrusframework.TestCase;
import org.citrusframework.actions.InputAction;
import org.citrusframework.yaml.YamlTestLoader;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class InputTest extends AbstractYamlActionTest {

    @Test
    public void shouldLoadInput() {
        YamlTestLoader testLoader = createTestLoader("classpath:org/citrusframework/yaml/actions/input.citrus.it.yaml");

        context.setVariable("answer", "yes");
        context.setVariable("userinput", "");
        testLoader.load();
        TestCase result = testLoader.getTestCase();
        Assertions.assertEquals("InputTest", result.getName());
        Assertions.assertEquals(2L, result.getActionCount());
        Assertions.assertEquals(InputAction.class, result.getTestAction(0).getClass());

        InputAction input = (InputAction) result.getTestAction(0);
        Assertions.assertEquals("Do you want to continue?", input.getMessage());
        Assertions.assertEquals("answer", input.getVariable());
        Assertions.assertEquals("yes/no", input.getValidAnswers());
        Assertions.assertEquals("Configured input", input.getDescription());
    }

    @Test
    public void shouldUseInputDefaults() {
        YamlTestLoader testLoader = createTestLoader("classpath:org/citrusframework/yaml/actions/input.citrus.it.yaml");

        context.setVariable("answer", "yes");
        context.setVariable("userinput", "");
        testLoader.load();
        TestCase result = testLoader.getTestCase();
        Assertions.assertEquals(InputAction.class, result.getTestAction(1).getClass());

        InputAction input = (InputAction) result.getTestAction(1);
        Assertions.assertEquals("Press return key to continue ...", input.getMessage());
        Assertions.assertEquals("userinput", input.getVariable());
        Assertions.assertNull(input.getValidAnswers());
    }
}
