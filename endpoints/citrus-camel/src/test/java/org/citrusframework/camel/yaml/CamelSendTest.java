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

package org.citrusframework.camel.yaml;

import org.apache.camel.CamelContext;
import org.apache.camel.builder.RouteBuilder;
import org.apache.camel.impl.DefaultCamelContext;
import org.citrusframework.TestCase;
import org.citrusframework.TestCaseMetaInfo;
import org.citrusframework.actions.SendMessageAction;
import org.citrusframework.camel.CamelSettings;
import org.citrusframework.yaml.YamlTestLoader;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class CamelSendTest extends AbstractYamlActionTest {

    @Test
    public void shouldLoadCamelSendActions() throws Exception {
        YamlTestLoader testLoader = createTestLoader("classpath:org/citrusframework/camel/yaml/camel-send.citrus.it.yaml");

        CamelContext citrusCamelContext = new DefaultCamelContext();
        citrusCamelContext.addRoutes(new RouteBuilder() {
            @Override
            public void configure() {
                routeTemplate("seda-forwarder")
                        .templateParameter("destinationName", "kamelet-default")
                        .from("kamelet:source")
                        .toD("seda:{{destinationName}}");
            }
        });
        citrusCamelContext.start();

        context.getReferenceResolver().bind(CamelSettings.getContextName(), citrusCamelContext);
        context.getReferenceResolver().bind("camelContext", citrusCamelContext);

        testLoader.load();

        TestCase result = testLoader.getTestCase();
        Assertions.assertEquals("CamelSendTest", result.getName());
        Assertions.assertEquals("Christoph", result.getMetaInfo().getAuthor());
        Assertions.assertEquals(TestCaseMetaInfo.Status.FINAL, result.getMetaInfo().getStatus());
        Assertions.assertEquals(4L, result.getActionCount());

        int actionIndex = 0;

        SendMessageAction action = (SendMessageAction) result.getTestAction(actionIndex++);
        Assertions.assertEquals(SendMessageAction.class, action.getClass());
        Assertions.assertEquals("camel:seda:camel-yaml-send", action.getEndpointUri());

        action = (SendMessageAction) result.getTestAction(actionIndex++);
        Assertions.assertEquals("camel:seda:camel-yaml-send-headers", action.getEndpointUri());

        action = (SendMessageAction) result.getTestAction(actionIndex++);
        Assertions.assertEquals("camel:kamelet:seda-forwarder?destinationName=kamelet-yaml-send", action.getEndpointUri());

        action = (SendMessageAction) result.getTestAction(actionIndex);
        Assertions.assertEquals("camel:seda:camel-yaml-send-extract", action.getEndpointUri());
        Assertions.assertFalse(action.getVariableExtractors().isEmpty());
        Assertions.assertEquals("extract-test", context.getVariable("extractedOperation"));
    }
}
