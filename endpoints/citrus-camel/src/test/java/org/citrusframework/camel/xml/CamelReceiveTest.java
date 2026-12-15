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

package org.citrusframework.camel.xml;

import org.apache.camel.CamelContext;
import org.apache.camel.ProducerTemplate;
import org.apache.camel.impl.DefaultCamelContext;
import org.citrusframework.TestCase;
import org.citrusframework.TestCaseMetaInfo;
import org.citrusframework.actions.ReceiveMessageAction;
import org.citrusframework.camel.CamelSettings;
import org.citrusframework.xml.XmlTestLoader;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class CamelReceiveTest extends AbstractXmlActionTest {

    @Test
    public void shouldLoadCamelReceiveActions() throws Exception {
        XmlTestLoader testLoader = createTestLoader("classpath:org/citrusframework/camel/xml/camel-receive.citrus.it.xml");

        CamelContext citrusCamelContext = new DefaultCamelContext();
        citrusCamelContext.start();

        context.getReferenceResolver().bind(CamelSettings.getContextName(), citrusCamelContext);
        context.getReferenceResolver().bind("camelContext", citrusCamelContext);

        ProducerTemplate producer = citrusCamelContext.createProducerTemplate();
        producer.sendBody("seda:camel-xml-receive", "Hello from Camel receive");
        producer.sendBodyAndHeader("seda:camel-xml-receive-headers", "Hello with headers", "operation", "greeting");
        producer.sendBodyAndHeader("seda:camel-xml-receive-extract", "Hello with extract", "operation", "extract-test");

        testLoader.load();

        TestCase result = testLoader.getTestCase();
        Assertions.assertEquals("CamelReceiveTest", result.getName());
        Assertions.assertEquals("Christoph", result.getMetaInfo().getAuthor());
        Assertions.assertEquals(TestCaseMetaInfo.Status.FINAL, result.getMetaInfo().getStatus());
        Assertions.assertEquals(3L, result.getActionCount());

        int actionIndex = 0;

        ReceiveMessageAction action = (ReceiveMessageAction) result.getTestAction(actionIndex++);
        Assertions.assertEquals(ReceiveMessageAction.class, action.getClass());
        Assertions.assertEquals("camel:seda:camel-xml-receive", action.getEndpointUri());

        action = (ReceiveMessageAction) result.getTestAction(actionIndex++);
        Assertions.assertEquals("camel:seda:camel-xml-receive-headers", action.getEndpointUri());

        action = (ReceiveMessageAction) result.getTestAction(actionIndex);
        Assertions.assertEquals("camel:seda:camel-xml-receive-extract", action.getEndpointUri());
        Assertions.assertFalse(action.getVariableExtractors().isEmpty());
        Assertions.assertEquals("extract-test", context.getVariable("extractedOperation"));
    }
}
