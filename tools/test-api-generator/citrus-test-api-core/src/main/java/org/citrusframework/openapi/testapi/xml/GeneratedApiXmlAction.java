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

package org.citrusframework.openapi.testapi.xml;

import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import jakarta.xml.bind.JAXBElement;
import jakarta.xml.bind.annotation.XmlAnyAttribute;
import jakarta.xml.bind.annotation.XmlAnyElement;
import jakarta.xml.bind.annotation.XmlMixed;
import javax.xml.namespace.QName;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;

import org.citrusframework.TestAction;
import org.citrusframework.TestActionBuilder;
import org.citrusframework.TestCase;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.openapi.testapi.GeneratedApi;
import org.citrusframework.spi.ReferenceResolver;
import org.citrusframework.spi.ReferenceResolverAware;
import org.citrusframework.spring.context.SpringBeanReferenceResolver;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.beans.factory.xml.XmlBeanDefinitionReader;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.AnnotationConfigUtils;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ByteArrayResource;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

/**
 * Adapts generated OpenAPI XML actions to the existing Spring namespace parsers.
 *
 * <p>The plain Citrus XML DSL has no operation-specific generated bindings. This adapter captures
 * the generated action as DOM content and delegates parsing to the generated Spring namespace
 * handler, preserving generated parameter handling and nested receive semantics.</p>
 *
 * <p><strong>Limitations:</strong> the action can only be built with a {@link SpringBeanReferenceResolver},
 * because the generated API beans are looked up in the Spring application context. Other reference
 * resolvers fail with a {@link CitrusRuntimeException}. Every {@link #build()} call also creates and
 * refreshes a short-lived child application context.</p>
 *
 * <p>This is a temporary inverse of the parser direction planned for issue #2122. Once Spring
 * parsers share the plain XML DSL marshal/unmarshal implementation, this bridge can be removed.</p>
 */
public abstract class GeneratedApiXmlAction implements TestActionBuilder<TestAction>, ReferenceResolverAware {

    private static final String SPRING_NAMESPACE = "http://www.springframework.org/schema/beans";
    private static final String TESTCASE_NAMESPACE = "http://www.citrusframework.org/schema/testcase";
    private static final String XMLNS_NAMESPACE = "http://www.w3.org/2000/xmlns/";
    private static final String ACTION_PREFIX = "generated";
    private static final String TESTCASE_NAME = "generated-xml-action";

    @XmlAnyAttribute
    private Map<QName, String> attributes = new HashMap<>();

    @XmlMixed
    @XmlAnyElement
    private List<Object> content = new ArrayList<>();

    private final String actionName;
    private final String namespaceUri;
    private final Class<? extends GeneratedApi> apiType;
    private ReferenceResolver referenceResolver;

    protected GeneratedApiXmlAction(String actionName, String namespaceUri, Class<? extends GeneratedApi> apiType) {
        this.actionName = actionName;
        this.namespaceUri = namespaceUri;
        this.apiType = apiType;
    }

    @Override
    public void setReferenceResolver(ReferenceResolver referenceResolver) {
        this.referenceResolver = referenceResolver;
    }

    @Override
    public TestAction build() {
        if (!(referenceResolver instanceof SpringBeanReferenceResolver springResolver)) {
            throw new CitrusRuntimeException("Generated XML action '" + actionName +
                    "' requires a SpringBeanReferenceResolver");
        }

        ApplicationContext parent = springResolver.getApplicationContext();
        GenericApplicationContext context = new GenericApplicationContext(parent);
        try {
            ConfigurableEnvironment environment = parent instanceof ConfigurableApplicationContext configurable
                    ? configurable.getEnvironment()
                    : new StandardEnvironment();
            configureContext(context, environment, referenceResolver);
            String beanDefinitionXml = createBeanDefinitionXml();
            XmlBeanDefinitionReader reader = new XmlBeanDefinitionReader(context);
            reader.setValidationMode(XmlBeanDefinitionReader.VALIDATION_NONE);
            reader.setNamespaceAware(true);
            reader.loadBeanDefinitions(new ByteArrayResource(beanDefinitionXml.getBytes(StandardCharsets.UTF_8)));

            for (String beanName : context.getBeanDefinitionNames()) {
                context.getBeanDefinition(beanName).setScope("prototype");
            }

            context.refresh();

            String[] testCaseBeanNames = Arrays.stream(context.getBeanNamesForType(TestCase.class))
                    .filter(context::containsBeanDefinition)
                    .toArray(String[]::new);

            if (testCaseBeanNames.length != 1) {
                throw new CitrusRuntimeException("Expected exactly one generated XML test case for '" +
                        actionName + "' but found " + testCaseBeanNames.length);
            }

            TestCase testCase = context.getBean(testCaseBeanNames[0], TestCase.class);
            if (testCase.getActionCount() != 1) {
                throw new CitrusRuntimeException("Expected exactly one generated XML action for '" +
                        actionName + "' but found " + testCase.getActionCount());
            }

            return testCase.getTestAction(0);
        } catch (Exception e) {
            throw new CitrusRuntimeException("Failed to build generated XML action '" + actionName +
                    "' for API type " + apiType.getName(), e);
        } finally {
            context.close();
        }
    }

    private void configureContext(GenericApplicationContext context, ConfigurableEnvironment environment,
                                  ReferenceResolver resolver) {
        context.setEnvironment(environment);
        context.setAllowBeanDefinitionOverriding(false);
        AnnotationConfigUtils.registerAnnotationConfigProcessors(context);
        context.getBeanFactory().addBeanPostProcessor(new BeanPostProcessor() {
            @Override
            public Object postProcessBeforeInitialization(Object bean, String beanName) {
                if (bean instanceof ReferenceResolverAware aware) {
                    aware.setReferenceResolver(resolver);
                }
                return bean;
            }

            @Override
            public Object postProcessAfterInitialization(Object bean, String beanName) {
                return bean;
            }
        });
    }

    private String createBeanDefinitionXml() throws Exception {
        Document document = DocumentBuilderFactory.newInstance().newDocumentBuilder().newDocument();
        Element beans = document.createElementNS(SPRING_NAMESPACE, "spring:beans");
        beans.setAttributeNS(XMLNS_NAMESPACE, "xmlns:spring", SPRING_NAMESPACE);
        beans.setAttributeNS(XMLNS_NAMESPACE, "xmlns:testcase", TESTCASE_NAMESPACE);
        beans.setAttributeNS(XMLNS_NAMESPACE, "xmlns:" + ACTION_PREFIX, namespaceUri);
        document.appendChild(beans);

        Element testCase = document.createElementNS(TESTCASE_NAMESPACE, "testcase:testcase");
        testCase.setAttribute("name", TESTCASE_NAME);
        Element actions = document.createElementNS(TESTCASE_NAMESPACE, "testcase:actions");
        Element action = document.createElementNS(namespaceUri, ACTION_PREFIX + ":" + actionName);
        copyAttributes(action);
        copyContent(document, action);
        actions.appendChild(action);
        testCase.appendChild(actions);
        beans.appendChild(testCase);

        Transformer transformer = TransformerFactory.newInstance().newTransformer();
        transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes");
        StringWriter writer = new StringWriter();
        transformer.transform(new DOMSource(document), new StreamResult(writer));
        return writer.toString();
    }

    private void copyAttributes(Element action) {
        attributes.forEach((name, value) -> {
            if (name.getNamespaceURI() == null || name.getNamespaceURI().isEmpty()) {
                action.setAttribute(name.getLocalPart(), value);
            } else if (name.getPrefix() == null || name.getPrefix().isEmpty()) {
                action.setAttributeNS(name.getNamespaceURI(), name.getLocalPart(), value);
            } else {
                action.setAttributeNS(name.getNamespaceURI(), name.getPrefix() + ":" + name.getLocalPart(), value);
            }
        });
    }

    private void copyContent(Document document, Element action) {
        for (Object item : content) {
            if (item == null) {
                continue;
            }

            Node node = switch (item) {
                case String text -> document.createTextNode(text);
                case Element element -> document.importNode(element, true);
                case JAXBElement<?> element when element.getValue() instanceof Element value ->
                        document.importNode(value, true);
                default -> throw new CitrusRuntimeException("Unsupported generated XML action content: " +
                        item.getClass().getName());
            };
            action.appendChild(node);
        }
    }
}
