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

import java.beans.Introspector;
import java.io.StringReader;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import jakarta.xml.bind.JAXBContext;
import jakarta.xml.bind.UnmarshalException;
import jakarta.xml.bind.ValidationEvent;
import jakarta.xml.bind.annotation.XmlRootElement;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.validation.SchemaFactory;

import org.citrusframework.TestAction;
import org.citrusframework.TestCase;
import org.citrusframework.actions.CreateEndpointAction;
import org.citrusframework.actions.EchoAction;
import org.citrusframework.actions.SendMessageAction;
import org.citrusframework.container.SequenceBeforeSuite;
import org.citrusframework.container.Template;
import org.citrusframework.endpoint.direct.DirectEndpoint;
import org.citrusframework.spring.xml.SpringXmlBeanSupport;
import org.citrusframework.spring.xml.XmlTestActionFactoryBean;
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
import org.springframework.context.support.GenericXmlApplicationContext;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.DescriptiveResource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.type.classreading.SimpleMetadataReaderFactory;
import org.w3c.dom.Element;
import org.xml.sax.InputSource;
import org.xml.sax.SAXParseException;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CitrusSpringXmlNamespaceHandlerTest {

    private static final String FIXTURE_PATH = "org/citrusframework/spring/xml/config/";

    private static final String SPRING_BEANS = """
            <spring:beans xmlns="http://citrusframework.org/schema/xml/testcase"
                          xmlns:spring="http://www.springframework.org/schema/beans"
                          xmlns:citrus="http://www.citrusframework.org/schema/config"
                          xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                          xsi:schemaLocation="http://www.springframework.org/schema/beans http://www.springframework.org/schema/beans/spring-beans.xsd
                                              http://www.citrusframework.org/schema/config http://www.citrusframework.org/schema/config/citrus-config.xsd
                                              http://citrusframework.org/schema/xml/testcase http://citrusframework.org/schema/xml/testcase/citrus-testcase.xsd">
              %s
            </spring:beans>
            """;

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
    void shouldGenerateBeanNameForNamedTopLevelAction() {
        try (var context = loadSpringBeans("<create-endpoint name=\"newEndpoint\" uri=\"direct:newEndpoint\"/>")) {
            Map<String, CreateEndpointAction> actions = context.getBeansOfType(CreateEndpointAction.class);
            assertThat(actions).hasSize(1);
            assertThat(actions.keySet().iterator().next()).startsWith(XmlTestActionFactoryBean.class.getName() + "#");
            assertThat(context.containsBean("newEndpoint")).isFalse();
        }
    }

    @Test
    void shouldKeepTemplateAndTopLevelApplyTemplateActionWhenNamesMatch() {
        try (var context = loadSpringBeans("""
                <template name="sharedName">
                  <actions><echo message="template body"/></actions>
                </template>
                <apply-template name="sharedName"/>
                """)) {
            Template template = context.getBean("sharedName", Template.class);
            assertEquals("sharedName", template.getTemplateName());
            assertThat(template.getActions()).singleElement().isInstanceOf(EchoAction.class);

            var actions = context.getBeansOfType(TestAction.class);
            assertSame(template, actions.get("sharedName"));
            assertThat(actions).hasSize(2).anySatisfy((name, action) -> {
                assertThat(name).startsWith(XmlTestActionFactoryBean.class.getName() + "#");
                // The apply-template builder produces a second Template instance.
                Template application = assertInstanceOf(Template.class, action);
                assertThat(application).isNotSameAs(template);
                assertEquals("sharedName", application.getTemplateName());
                assertThat(application.getActions()).singleElement().satisfies(templateAction ->
                        assertEquals("template body", assertInstanceOf(EchoAction.class, templateAction).getMessage()));
            });
        }
    }

    @Test
    void shouldLoadTestcaseNamespaceSpiActionsAtTopLevelAndInLifecycleHooks() {
        try (var context = loadSpringBeans("""
                <purge-channels><channel name="top-level"/></purge-channels>
                <citrus:before-suite id="beforeSuite">
                  <citrus:actions>
                    <purge-channels><channel name="before-suite"/></purge-channels>
                  </citrus:actions>
                </citrus:before-suite>
                """)) {
            assertThat(context.getBeansOfType(EchoAction.class).values())
                    .extracting(EchoAction::getMessage).containsExactly("top-level");
            var beforeSuite = context.getBean("beforeSuite", SequenceBeforeSuite.class);
            assertThat(beforeSuite.getActions()).singleElement().satisfies(action ->
                    assertEquals("before-suite", assertInstanceOf(EchoAction.class, action).getMessage()));
        }
    }

    @Test
    void shouldRegisterAllJaxbCoreActionAndContainerRoots() throws Exception {
        var resolver = new PathMatchingResourcePatternResolver();
        var metadataReaderFactory = new SimpleMetadataReaderFactory(resolver);
        Set<String> actionRoots = new HashSet<>();
        for (String actionPackage : new String[] { "actions", "container" }) {
            for (var resource : resolver.getResources("classpath*:org/citrusframework/xml/" + actionPackage + "/*.class")) {
                var metadata = metadataReaderFactory.getMetadataReader(resource).getAnnotationMetadata();
                var root = metadata.getAnnotations().get(XmlRootElement.class);
                if (root.isPresent()) {
                    String name = root.getString("name");
                    String simpleName = metadata.getClassName().substring(metadata.getClassName().lastIndexOf('.') + 1);
                    actionRoots.add("##default".equals(name) ? Introspector.decapitalize(simpleName) : name);
                }
            }
        }
        assertTrue(actionRoots.remove("template"));

        var coreActions = CitrusSpringXmlNamespaceHandler.class.getDeclaredField("CORE_ACTIONS");
        coreActions.setAccessible(true);
        assertEquals(actionRoots, coreActions.get(null));
    }

    @Test
    void shouldPreserveJaxbErrorForMalformedCoreAction() throws Exception {
        Element action = parseElement("""
                <send xmlns="http://citrusframework.org/schema/xml/testcase" endpoint="direct:test">
                  <unexpected-child/>
                </send>
                """);
        // Validate in JAXB so the parser receives the binding error rather than Spring rejecting the DOM.
        var schemaResource = new ClassPathResource("org/citrusframework/schema/xml/testcase/citrus-testcase.xsd");
        var unmarshaller = SpringXmlBeanSupport.createJaxbContext().createUnmarshaller();
        unmarshaller.setSchema(SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI)
                .newSchema(schemaResource.getURL()));
        unmarshaller.setEventHandler(event -> event.getSeverity() == ValidationEvent.WARNING);
        var jaxbContext = mock(JAXBContext.class);
        when(jaxbContext.createUnmarshaller()).thenReturn(unmarshaller);

        var parser = new XmlTestActionBeanDefinitionParser(jaxbContext);
        var failure = assertThrows(BeanCreationException.class,
                () -> parser.parse(action, parserContext(new SimpleBeanDefinitionRegistry())));
        assertThat(failure).hasMessageContaining("Failed to unmarshal Citrus XML element 'send'")
                .hasCauseInstanceOf(UnmarshalException.class)
                .hasRootCauseInstanceOf(SAXParseException.class);
        assertThat(failure.getMostSpecificCause()).hasMessageContaining("unexpected-child");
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

    private static GenericXmlApplicationContext loadSpringBeans(String content) {
        return new GenericXmlApplicationContext(new ByteArrayResource(SPRING_BEANS.formatted(content).getBytes(UTF_8)));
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
