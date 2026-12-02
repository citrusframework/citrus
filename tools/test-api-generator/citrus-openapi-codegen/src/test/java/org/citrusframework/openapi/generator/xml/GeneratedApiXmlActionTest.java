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

package org.citrusframework.openapi.generator.xml;

import jakarta.xml.bind.JAXBContext;
import org.citrusframework.TestAction;
import org.citrusframework.api.container.TestActionContainer;
import org.citrusframework.container.Async;
import org.citrusframework.container.Sequence;
import org.citrusframework.endpoint.Endpoint;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.openapi.generator.rest.petstore.request.PetApi;
import org.citrusframework.openapi.generator.rest.petstore.spring.PetStoreBeanConfiguration;
import org.citrusframework.openapi.testapi.GeneratedApi;
import org.citrusframework.openapi.testapi.xml.GeneratedApiXmlAction;
import org.citrusframework.spi.ReferenceResolver;
import org.citrusframework.spring.context.SpringBeanReferenceResolver;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.support.GenericApplicationContext;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.InputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

class GeneratedApiXmlActionTest {

    private static final String NAMESPACE = "http://www.citrusframework.org/citrus-test-schema/petstore-api";
    private static final String ACTION_NAME = "send-get-pet-by-id";

    @Test
    void buildsNestedReceiveAsSequence() throws Exception {
        try (AnnotationConfigApplicationContext context = contextWithEndpoint()) {
            TestGeneratedAction action = unmarshal(false);
            action.setReferenceResolver(new SpringBeanReferenceResolver(context));

            TestAction built = action.build();

            assertThat(built).isInstanceOf(Sequence.class);
            assertThat(((TestActionContainer) built).getActionCount()).isEqualTo(2);
        }
    }

    @Test
    void buildsForkedNestedReceiveAsAsync() throws Exception {
        try (AnnotationConfigApplicationContext context = contextWithEndpoint()) {
            TestGeneratedAction action = unmarshal(true);
            action.setReferenceResolver(new SpringBeanReferenceResolver(context));

            TestAction built = action.build();

            assertThat(built).isInstanceOf(Async.class);
            assertThat(((TestActionContainer) built).getActionCount()).isEqualTo(2);
        }
    }

    @Test
    void rejectsNonSpringReferenceResolver() throws Exception {
        TestGeneratedAction action = unmarshal(false);
        ReferenceResolver resolver = mock(ReferenceResolver.class);
        action.setReferenceResolver(resolver);

        assertThatThrownBy(action::build)
                .isInstanceOf(CitrusRuntimeException.class)
                .hasMessageContaining("SpringBeanReferenceResolver");
    }

    @Test
    void failsClearlyWhenGeneratedApiBeanIsMissing() throws Exception {
        try (GenericApplicationContext context = new GenericApplicationContext()) {
            context.registerBean("petstore.endpoint", Endpoint.class, () -> mock(Endpoint.class));
            context.refresh();
            TestGeneratedAction action = unmarshal(false);
            action.setReferenceResolver(new SpringBeanReferenceResolver(context));

            assertThatThrownBy(action::build)
                    .isInstanceOf(CitrusRuntimeException.class)
                    .hasMessageContaining(ACTION_NAME)
                    .hasMessageContaining("PetApi");
        }
    }

    @Test
    void doesNotCloseParentContext() throws Exception {
        try (AnnotationConfigApplicationContext context = contextWithEndpoint()) {
            TestGeneratedAction action = unmarshal(false);
            action.setReferenceResolver(new SpringBeanReferenceResolver(context));

            action.build();

            assertThat(context.isActive()).isTrue();
            assertThat(context.getBean(PetApi.class)).isNotNull();
        }
    }

    private AnnotationConfigApplicationContext contextWithEndpoint() {
        AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
        context.register(PetStoreBeanConfiguration.class);
        context.registerBean("petstore.endpoint", Endpoint.class, () -> mock(Endpoint.class));
        context.refresh();
        return context;
    }

    private TestGeneratedAction unmarshal(boolean fork) throws Exception {
        String resource = "/org/citrusframework/openapi/generator/GeneratedApiTest/withNestedReceiveInXmlWithDefaultClientTest.xml";
        try (InputStream input = getClass().getResourceAsStream(resource)) {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            Document document = factory.newDocumentBuilder().parse(input);
            Element element = (Element) document.getElementsByTagNameNS(NAMESPACE, ACTION_NAME).item(0);

            if (fork) {
                element.setAttribute("fork", "true");
            } else {
                element.removeAttribute("fork");
            }

            return JAXBContext.newInstance(TestGeneratedAction.class)
                    .createUnmarshaller()
                    .unmarshal(element, TestGeneratedAction.class)
                    .getValue();
        }
    }

    public static class TestGeneratedAction extends GeneratedApiXmlAction {

        public TestGeneratedAction() {
            super(ACTION_NAME, NAMESPACE, PetApi.class);
        }
    }
}
