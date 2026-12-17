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
