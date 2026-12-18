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

import org.citrusframework.TestCase;
import org.citrusframework.TestSourceLocation;
import org.citrusframework.base.DefaultTestCase;
import org.citrusframework.base.DefaultTestCaseRunner;
import org.citrusframework.base.annotations.CitrusAnnotations;
import org.citrusframework.exceptions.TestCaseFailedException;
import org.citrusframework.xml.actions.AbstractXmlActionTest;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class XmlActionSourceLocationTest extends AbstractXmlActionTest {

    @Override
    protected XmlTestLoader createTestLoader(String sourcePath) {
        XmlTestLoader testLoader = super.createTestLoader(sourcePath);
        CitrusAnnotations.injectTestRunner(testLoader, new DefaultTestCaseRunner(context));
        return testLoader;
    }

    @Test
    public void shouldReportSecondActionLineOnFailure() {
        XmlTestLoader testLoader = createTestLoader("classpath:org/citrusframework/xml/source-location/fail-second-action.citrus.it.xml");

        Assertions.assertThrows(TestCaseFailedException.class, testLoader::load);

        TestCase testCase = testLoader.getTestCase();
        Assertions.assertNotNull(((DefaultTestCase) testCase).getTestResult());
        TestSourceLocation location = ((DefaultTestCase) testCase).getTestResult().getSourceLocation();
        Assertions.assertNotNull(location);
        Assertions.assertTrue(location.getFilePath().contains("fail-second-action.citrus.it.xml"), location.toString());
        Assertions.assertEquals(5, location.getLine(), location.toString());
        // The location points at the start of the failed element.
        Assertions.assertEquals(5, location.getColumn(), location.toString());
    }

    @Test
    public void shouldReportNestedActionLineOnFailure() {
        XmlTestLoader testLoader = createTestLoader("classpath:org/citrusframework/xml/source-location/fail-nested-action.citrus.it.xml");

        Assertions.assertThrows(TestCaseFailedException.class, testLoader::load);

        TestCase testCase = testLoader.getTestCase();
        TestSourceLocation location = ((DefaultTestCase) testCase).getTestResult().getSourceLocation();
        Assertions.assertNotNull(location);
        Assertions.assertTrue(location.getFilePath().contains("fail-nested-action.citrus.it.xml"), location.toString());
        Assertions.assertEquals(7, location.getLine(), location.toString());
    }

    @Test
    public void shouldReportMultiLineStartTagLineOnFailure() {
        XmlTestLoader testLoader = createTestLoader("classpath:org/citrusframework/xml/source-location/fail-multiline-action.citrus.it.xml");

        Assertions.assertThrows(TestCaseFailedException.class, testLoader::load);

        TestCase testCase = testLoader.getTestCase();
        TestSourceLocation location = ((DefaultTestCase) testCase).getTestResult().getSourceLocation();
        Assertions.assertNotNull(location);
        // The <fail element starts at line 5, its start tag spans lines 5-6.
        Assertions.assertEquals(5, location.getLine(), location.toString());
        Assertions.assertEquals(5, location.getColumn(), location.toString());
    }

    @Test
    public void shouldAttachLocationToTemplateActions() {
        org.citrusframework.container.Template template = new XmlTemplateLoader()
                .load("classpath:org/citrusframework/xml/source-location/echo-template.citrus.template.xml");

        Assertions.assertEquals(4, template.getActions().get(0).getSourceLocation().getLine());
        Assertions.assertEquals(5, template.getActions().get(1).getSourceLocation().getLine());
    }

    @Test
    public void shouldAttachLocationToBuiltActions() {
        XmlTestLoader testLoader = createTestLoader("classpath:org/citrusframework/xml/source-location/echo-actions.citrus.it.xml");

        testLoader.load();

        TestCase testCase = testLoader.getTestCase();
        Assertions.assertEquals(4, testCase.getTestAction(0).getSourceLocation().getLine());
        Assertions.assertEquals(5, testCase.getTestAction(1).getSourceLocation().getLine());
    }
}
