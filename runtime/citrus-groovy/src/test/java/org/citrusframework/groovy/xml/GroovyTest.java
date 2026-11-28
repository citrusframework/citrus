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

package org.citrusframework.groovy.xml;

import org.citrusframework.TestCase;
import org.citrusframework.TestCaseMetaInfo;
import org.citrusframework.container.Template;
import org.citrusframework.groovy.actions.GroovyAction;
import org.citrusframework.xml.XmlTemplateLoader;
import org.citrusframework.xml.XmlTestLoader;
import org.citrusframework.xml.actions.XmlTestActionBuilder;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class GroovyTest extends AbstractXmlActionTest {

    @Test
    public void shouldLoadGroovyActions() {
        XmlTestLoader testLoader = createTestLoader("classpath:org/citrusframework/groovy/xml/groovy.citrus.it.xml");

        testLoader.load();
        TestCase result = testLoader.getTestCase();
        Assertions.assertEquals("GroovyTest", result.getName());
        Assertions.assertEquals("Christoph", result.getMetaInfo().getAuthor());
        Assertions.assertEquals(TestCaseMetaInfo.Status.FINAL, result.getMetaInfo().getStatus());
        Assertions.assertEquals(4L, result.getActionCount());
        Assertions.assertEquals(GroovyAction.class, result.getTestAction(0).getClass());

        int actionIndex = 0;

        GroovyAction action = (GroovyAction) result.getTestAction(actionIndex++);
        Assertions.assertNull(action.getScriptResourcePath());
        Assertions.assertEquals("classpath:org/citrusframework/script/script-template.groovy", action.getScriptTemplatePath());
        Assertions.assertEquals("println 'Hello Citrus'", action.getScript().trim());

        action = (GroovyAction) result.getTestAction(actionIndex++);
        Assertions.assertNull(action.getScriptResourcePath());
        Assertions.assertNotNull(action.getScript());
        Assertions.assertFalse(action.isUseScriptTemplate());

        action = (GroovyAction) result.getTestAction(actionIndex++);
        Assertions.assertNull(action.getScriptResourcePath());
        Assertions.assertEquals("classpath:org/citrusframework/groovy/script/custom-script-template.groovy", action.getScriptTemplatePath());
        Assertions.assertNotNull(action.getScript());

        action = (GroovyAction) result.getTestAction(actionIndex);
        Assertions.assertNotNull(action.getScriptResourcePath());
        Assertions.assertEquals("classpath:org/citrusframework/groovy/script/example.groovy", action.getScriptResourcePath());
        Assertions.assertNull(action.getScript());
    }

    @Test
    public void shouldLoadAndExecuteGroovyTemplate() {
        Template template = new XmlTemplateLoader()
                .withReferenceResolver(context.getReferenceResolver())
                .load("classpath:org/citrusframework/groovy/xml/groovy-template.citrus.it.xml");

        Assertions.assertEquals("groovyTemplate", template.getTemplateName());
        Assertions.assertEquals(1, template.getActions().size());
        Assertions.assertInstanceOf(GroovyAction.class, template.getActions().get(0));

        template.execute(context);

        Assertions.assertEquals("Groovy template executed", context.getVariable("templateResult"));
    }

    @Test
    public void shouldLookupTestActionBuilder() {
        Assertions.assertTrue(XmlTestActionBuilder.lookup("groovy").isPresent());
        Assertions.assertEquals(Groovy.class, XmlTestActionBuilder.lookup("groovy").get().getClass());
    }
}
