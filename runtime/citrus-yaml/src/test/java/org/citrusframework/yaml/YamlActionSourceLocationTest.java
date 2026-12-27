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

import org.citrusframework.TestCase;
import org.citrusframework.TestSourceLocation;
import org.citrusframework.base.DefaultTestCase;
import org.citrusframework.container.Sequence;
import org.citrusframework.exceptions.TestCaseFailedException;
import org.citrusframework.yaml.actions.AbstractYamlActionTest;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class YamlActionSourceLocationTest extends AbstractYamlActionTest {

    @Test
    public void shouldReportSecondActionLineOnFailure() {
        YamlTestLoader testLoader = createTestLoader("classpath:org/citrusframework/yaml/source-location/fail-second-action.citrus.it.yaml");

        Assertions.assertThrows(TestCaseFailedException.class, testLoader::load);

        TestCase testCase = testLoader.getTestCase();
        Assertions.assertNotNull(((DefaultTestCase) testCase).getTestResult());
        TestSourceLocation location = ((DefaultTestCase) testCase).getTestResult().getSourceLocation();
        Assertions.assertNotNull(location);
        Assertions.assertTrue(location.getFilePath().contains("fail-second-action.citrus.it.yaml"), location.toString());
        Assertions.assertEquals(8, location.getLine(), location.toString());
        // The SnakeYAML start mark points at the action key.
        Assertions.assertEquals(5, location.getColumn(), location.toString());
    }

    @Test
    public void shouldReportNestedActionLineOnFailure() {
        YamlTestLoader testLoader = createTestLoader("classpath:org/citrusframework/yaml/source-location/fail-nested-action.citrus.it.yaml");

        Assertions.assertThrows(TestCaseFailedException.class, testLoader::load);

        TestCase testCase = testLoader.getTestCase();
        TestSourceLocation location = ((DefaultTestCase) testCase).getTestResult().getSourceLocation();
        Assertions.assertNotNull(location);
        Assertions.assertTrue(location.getFilePath().contains("fail-nested-action.citrus.it.yaml"), location.toString());
        Assertions.assertEquals(10, location.getLine(), location.toString());
    }

    @Test
    public void shouldReportCustomContainerActionLineOnFailure() {
        context.getReferenceResolver().bind("sharedContainer", new Sequence.Builder().build());
        YamlTestLoader testLoader = createTestLoader("classpath:org/citrusframework/yaml/source-location/fail-container-action.citrus.it.yaml");

        Assertions.assertThrows(TestCaseFailedException.class, testLoader::load);

        TestSourceLocation location = ((DefaultTestCase) testLoader.getTestCase()).getTestResult().getSourceLocation();
        Assertions.assertNotNull(location);
        Assertions.assertEquals(11, location.getLine(), location.toString());
    }

    @Test
    public void shouldAttachLocationToTemplateActions() {
        org.citrusframework.container.Template template = new YamlTemplateLoader()
                .load("classpath:org/citrusframework/yaml/source-location/echo-template.citrus.template.yaml");

        Assertions.assertEquals(3, template.getActions().get(0).getSourceLocation().getLine());
        Assertions.assertEquals(5, template.getActions().get(1).getSourceLocation().getLine());
    }

    @Test
    public void shouldAttachLocationToBuiltActions() {
        YamlTestLoader testLoader = createTestLoader("classpath:org/citrusframework/yaml/source-location/echo-actions.citrus.it.yaml");

        testLoader.load();

        TestCase testCase = testLoader.getTestCase();
        Assertions.assertEquals(6, testCase.getTestAction(0).getSourceLocation().getLine());
        Assertions.assertEquals(8, testCase.getTestAction(1).getSourceLocation().getLine());
    }
}
