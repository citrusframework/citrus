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

package org.citrusframework.spring.xml.config;

import java.io.StringReader;
import java.util.Map;

import javax.xml.parsers.DocumentBuilderFactory;

import org.citrusframework.TestAction;
import org.citrusframework.TestCase;
import org.citrusframework.actions.EchoAction;
import org.citrusframework.actions.SendMessageAction;
import org.citrusframework.container.Template;
import org.citrusframework.endpoint.direct.DirectEndpoint;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.BeanCreationException;
import org.springframework.beans.factory.BeanDefinitionStoreException;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.parsing.BeanDefinitionParsingException;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.beans.factory.support.SimpleBeanDefinitionRegistry;
import org.springframework.beans.factory.xml.BeanDefinitionParserDelegate;
import org.springframework.beans.factory.xml.ParserContext;
import org.springframework.beans.factory.xml.XmlBeanDefinitionReader;
import org.springframework.beans.factory.xml.XmlReaderContext;
import org.springframework.context.support.ClassPathXmlApplicationContext;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.DescriptiveResource;
import org.w3c.dom.Element;
import org.xml.sax.InputSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CitrusSpringXmlNamespaceHandlerTest {

    private static final String FIXTURE_PATH = "org/citrusframework/spring/xml/config/";

    @Test
    void shouldLoadTestTemplateAndTopLevelActionsWithXsdValidation() {
        try (var context = new ClassPathXmlApplicationContext(FIXTURE_PATH + "namespace-valid-ctx.xml")) {
            TestCase testCase = context.getBean("SampleNamespaceTest", TestCase.class);
            assertEquals("SampleNamespaceTest", testCase.getName());
            assertEquals(2, testCase.getActionCount());
            var send = assertInstanceOf(SendMessageAction.class, testCase.getActions().get(1));
            assertSame(context.getBean("localEndpoint", DirectEndpoint.class), send.getEndpoint());

            Template template = context.getBean("sampleTemplate", Template.class);
            assertEquals("sampleTemplate", template.getTemplateName());
            assertTrue(template.isGlobalContext());

            Map<String, EchoAction> echoes = context.getBeansOfType(EchoAction.class);
            assertEquals(1, echoes.size());
            assertEquals("top-level", echoes.values().iterator().next().getMessage());
        }
    }

    @Test
    void shouldFailWhenTestNameIsMissing() {
        assertMissingName("missing-test-name-ctx.xml", "Test case name attribute is required");
    }

    @Test
    void shouldFailWhenTemplateNameIsMissing() {
        assertMissingName("missing-template-name-ctx.xml", "Must specify proper template name attribute");
    }

    @Test
    void shouldNotRegisterTopLevelBeanWhenActionIsNested() throws Exception {
        Element actions = parseElement("""
                <citrus:actions xmlns:citrus="http://www.citrusframework.org/schema/config"
                                xmlns="http://citrusframework.org/schema/xml/testcase">
                    <echo><message>nested</message></echo>
                </citrus:actions>
                """);
        var registry = new SimpleBeanDefinitionRegistry();

        BeanDefinition definition = namespaceHandler().parse((Element) actions.getElementsByTagNameNS("*", "echo").item(0),
                parserContext(registry));

        assertNotNull(definition);
        assertEquals(0, registry.getBeanDefinitionCount());
    }

    @Test
    void shouldRegisterNamedActionDirectlyUnderSpringBeans() throws Exception {
        Element beans = parseElement("""
                <spring:beans xmlns:spring="http://www.springframework.org/schema/beans"
                              xmlns="http://citrusframework.org/schema/xml/testcase">
                    <echo name="namedEcho"><message>named</message></echo>
                </spring:beans>
                """);
        var registry = new SimpleBeanDefinitionRegistry();

        BeanDefinition definition = namespaceHandler().parse((Element) beans.getElementsByTagNameNS("*", "echo").item(0),
                parserContext(registry));

        assertSame(definition, registry.getBeanDefinition("namedEcho"));
        assertEquals(1, registry.getBeanDefinitionCount());
    }

    @Test
    void shouldParseAnSpiRegisteredAction() throws Exception {
        Element spiElement = parseElement("""
                <custom-spi xmlns="http://citrusframework.org/schema/xml/test-ext" beanRef="fixtureBean"/>
                """);
        try (var context = new GenericApplicationContext()) {
            BeanDefinition definition = namespaceHandler().parse(spiElement, parserContext(context));
            assertNotNull(definition);
            assertEquals(0, context.getBeanDefinitionCount());

            context.registerBeanDefinition("customAction", definition);
            context.refresh();
            assertInstanceOf(TestAction.class, context.getBean("customAction"));
        }
    }

    @Test
    void shouldRejectAnUnregisteredElement() throws Exception {
        Element unknown = parseElement("""
                <unknown xmlns="http://citrusframework.org/schema/xml/testcase"/>
                """);
        var registry = new SimpleBeanDefinitionRegistry();
        var handler = namespaceHandler();

        assertThrows(BeanDefinitionParsingException.class, () -> handler.parse(unknown, parserContext(registry)));
        assertEquals(0, registry.getBeanDefinitionCount());
    }

    private static void assertMissingName(String fixture, String message) {
        var reader = new XmlBeanDefinitionReader(new SimpleBeanDefinitionRegistry());
        var resource = new ClassPathResource(FIXTURE_PATH + fixture);

        var exception = assertThrows(BeanDefinitionStoreException.class, () -> reader.loadBeanDefinitions(resource));
        var cause = assertInstanceOf(BeanCreationException.class, exception.getCause());
        assertEquals(message, cause.getMessage());
    }

    private static CitrusSpringXmlNamespaceHandler namespaceHandler() {
        var handler = new CitrusSpringXmlNamespaceHandler();
        handler.init();
        return handler;
    }

    private static ParserContext parserContext(BeanDefinitionRegistry registry) {
        var reader = new XmlBeanDefinitionReader(registry);
        XmlReaderContext readerContext = reader.createReaderContext(new DescriptiveResource("Citrus XML test element"));
        return new ParserContext(readerContext, new BeanDefinitionParserDelegate(readerContext));
    }

    private static Element parseElement(String xml) throws Exception {
        var factory = DocumentBuilderFactory.newDefaultNSInstance();
        return factory.newDocumentBuilder().parse(new InputSource(new StringReader(xml))).getDocumentElement();
    }
}
