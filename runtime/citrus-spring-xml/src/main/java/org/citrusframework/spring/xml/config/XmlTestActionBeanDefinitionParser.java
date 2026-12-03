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

import jakarta.xml.bind.JAXBContext;

import org.citrusframework.TestActionBuilder;
import org.citrusframework.spring.xml.SpringXmlBeanSupport;
import org.citrusframework.spring.xml.XmlTestActionFactoryBean;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.BeanDefinitionBuilder;
import org.springframework.beans.factory.xml.BeanDefinitionParser;
import org.springframework.beans.factory.xml.BeanDefinitionParserDelegate;
import org.springframework.beans.factory.xml.ParserContext;
import org.springframework.util.StringUtils;
import org.w3c.dom.Element;

public class XmlTestActionBeanDefinitionParser implements BeanDefinitionParser {

    private final JAXBContext jaxbContext;

    public XmlTestActionBeanDefinitionParser(JAXBContext jaxbContext) {
        this.jaxbContext = jaxbContext;
    }

    @Override
    public BeanDefinition parse(Element element, ParserContext parserContext) {
        var unmarshaled = SpringXmlBeanSupport.unmarshal(element, jaxbContext, TestActionBuilder.class);
        BeanDefinition beanDefinition = BeanDefinitionBuilder.rootBeanDefinition(XmlTestActionFactoryBean.class)
                .addPropertyValue("actionBuilder", unmarshaled.value())
                .addPropertyValue("endpointAwareActions", unmarshaled.endpointAwareActions())
                .getBeanDefinition();

        if (element.getParentNode() instanceof Element parent && "beans".equals(parent.getLocalName())
                && BeanDefinitionParserDelegate.BEANS_NAMESPACE_URI.equals(parent.getNamespaceURI())) {
            String name = element.getAttribute("name");
            String beanName = StringUtils.hasText(name) ? name
                    : parserContext.getReaderContext().generateBeanName(beanDefinition);
            parserContext.getRegistry().registerBeanDefinition(beanName, beanDefinition);
        }

        return beanDefinition;
    }
}
