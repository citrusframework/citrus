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

import java.util.Set;

import jakarta.xml.bind.JAXBContext;

import org.citrusframework.spring.xml.SpringXmlBeanSupport;
import org.citrusframework.xml.actions.XmlTestActionBuilder;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.xml.NamespaceHandlerSupport;
import org.springframework.beans.factory.xml.ParserContext;
import org.w3c.dom.Element;

public class CitrusSpringXmlNamespaceHandler extends NamespaceHandlerSupport {

    private static final String TEST = "test";
    private static final String TEMPLATE = "template";
    private static final Set<String> CORE_ACTIONS = Set.of(
            "action", "ant", "apply-template", "assert", "async", "catch", "conditional",
            "create-endpoint", "create-variables", "delay", "echo", "expect-timeout", "fail",
            "finally", "input", "iterate", "java", "load", "parallel", "print", "purge-endpoint",
            "receive", "repeat", "repeat-on-error", "send", "sequential", "sleep", "start", "stop",
            "stop-time", "stop-timer", "timer", "trace", "trace-variables", "transform", "wait-for");

    private JAXBContext jaxbContext;
    private XmlTestActionBeanDefinitionParser actionParser;

    @Override
    public void init() {
        jaxbContext = SpringXmlBeanSupport.createJaxbContext();
        actionParser = new XmlTestActionBeanDefinitionParser(jaxbContext);

        registerBeanDefinitionParser(TEST, new XmlTestCaseBeanDefinitionParser(jaxbContext));
        registerBeanDefinitionParser(TEMPLATE, new XmlTemplateBeanDefinitionParser(jaxbContext));
        CORE_ACTIONS.forEach(name -> registerBeanDefinitionParser(name, actionParser));
    }

    @Override
    public BeanDefinition parse(Element element, ParserContext parserContext) {
        String name = parserContext.getDelegate().getLocalName(element);
        // Spring's parser lookup is private and reports unknown names as fatal errors.
        if (!TEST.equals(name) && !TEMPLATE.equals(name) && !CORE_ACTIONS.contains(name)
                && XmlTestActionBuilder.lookup(name, element.getNamespaceURI()).isPresent()) {
            return actionParser.parse(element, parserContext);
        }

        return super.parse(element, parserContext);
    }
}
