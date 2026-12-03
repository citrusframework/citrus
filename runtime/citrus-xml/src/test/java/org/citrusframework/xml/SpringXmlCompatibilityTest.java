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

import java.io.StringReader;
import java.util.List;
import javax.xml.XMLConstants;
import javax.xml.transform.stream.StreamSource;
import javax.xml.validation.SchemaFactory;

import org.citrusframework.TestAction;
import org.citrusframework.TestActionBuilder;
import org.citrusframework.actions.ReceiveMessageAction;
import org.citrusframework.actions.ReceiveTimeoutAction;
import org.citrusframework.actions.SendMessageAction;
import org.citrusframework.endpoint.Endpoint;
import org.citrusframework.spi.ReferenceResolver;
import org.citrusframework.spi.ReferenceResolverAware;
import org.citrusframework.spi.SimpleReferenceResolver;
import org.citrusframework.xml.actions.ExpectTimeout;
import org.citrusframework.xml.actions.Receive;
import org.citrusframework.xml.actions.Send;
import org.citrusframework.xml.container.Async;
import org.citrusframework.xml.container.Template;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpringXmlCompatibilityTest {

    @Test
    void shouldExposeEndpointAccessorsOnSendReceiveAndExpectTimeout() {
        Endpoint endpoint = Mockito.mock(Endpoint.class);

        Send send = new Send();
        send.setEndpoint("myEndpoint");
        assertEquals("myEndpoint", send.getEndpoint());
        send.setEndpoint(endpoint);
        SendMessageAction sendAction = send.build();
        assertSame(endpoint, sendAction.getEndpoint());
        assertNull(sendAction.getEndpointUri());

        Receive receive = new Receive();
        receive.setEndpoint("myEndpoint");
        assertEquals("myEndpoint", receive.getEndpoint());
        receive.setEndpoint(endpoint);
        ReceiveMessageAction receiveAction = receive.build();
        assertSame(endpoint, receiveAction.getEndpoint());
        assertNull(receiveAction.getEndpointUri());

        ExpectTimeout expectTimeout = new ExpectTimeout();
        expectTimeout.setEndpoint("myEndpoint");
        assertEquals("myEndpoint", expectTimeout.getEndpoint());
        expectTimeout.setEndpoint(endpoint);
        ReceiveTimeoutAction timeoutAction = expectTimeout.build();
        assertSame(endpoint, timeoutAction.getEndpoint());
        assertNull(timeoutAction.getEndpointUri());
    }

    @Test
    void shouldPropagateReferenceResolverToAsyncSuccessAndErrorActions() {
        ReferenceResolver resolver = new SimpleReferenceResolver();
        TrackingBuilder mainBuilder = new TrackingBuilder();
        TrackingBuilder successBuilder = new TrackingBuilder();
        TrackingBuilder errorBuilder = new TrackingBuilder();

        TestActions mainActions = actionsOf(mainBuilder);
        TestActions successActions = actionsOf(successBuilder);
        TestActions errorActions = actionsOf(errorBuilder);

        TrackingBuilder additionalSuccessBuilder = new TrackingBuilder();
        TrackingBuilder additionalErrorBuilder = new TrackingBuilder();

        Async async = new Async();
        async.setActions(mainActions);
        async.setSuccess(successActions);
        async.setError(errorActions);
        async.setSuccess(actionsOf(additionalSuccessBuilder));
        async.setError(actionsOf(additionalErrorBuilder));
        async.setReferenceResolver(resolver);
        async.build();

        assertSame(resolver, mainBuilder.resolver);
        assertSame(resolver, successBuilder.resolver);
        assertSame(resolver, errorBuilder.resolver);
        assertSame(resolver, additionalSuccessBuilder.resolver);
        assertSame(resolver, additionalErrorBuilder.resolver);
    }

    @Test
    void shouldAllowTemplateWithoutGlobalContextAttributeInModelAndXsd() throws Exception {
        Template template = new Template();
        template.setTemplateName("sample");
        template.setGlobalContext(null);
        assertTrue(template.build().isGlobalContext());

        String xml = """
                <template xmlns="http://citrusframework.org/schema/xml/testcase" name="sample">
                    <actions><echo><message>hi</message></echo></actions>
                </template>
                """;
        var schemaFactory = SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI);
        for (String xsd : new String[]{
                "org/citrusframework/schema/xml/testcase/citrus-testcase.xsd",
                "org/citrusframework/schema/xml/testcase/citrus-testcase-5.3.0-SNAPSHOT.xsd"
        }) {
            var schema = schemaFactory.newSchema(getClass().getClassLoader().getResource(xsd));
            assertDoesNotThrow(() -> schema.newValidator().validate(new StreamSource(new StringReader(xml))));
        }
    }

    private static TestActions actionsOf(TestActionBuilder<?> action) {
        return new TestActions() {
            @Override
            public List<Object> getActions() {
                return List.of(action);
            }
        };
    }

    private static class TrackingBuilder implements TestActionBuilder<TestAction>, ReferenceResolverAware {
        ReferenceResolver resolver;

        @Override
        public TestAction build() {
            return Mockito.mock(TestAction.class);
        }

        @Override
        public void setReferenceResolver(ReferenceResolver referenceResolver) {
            this.resolver = referenceResolver;
        }
    }
}
