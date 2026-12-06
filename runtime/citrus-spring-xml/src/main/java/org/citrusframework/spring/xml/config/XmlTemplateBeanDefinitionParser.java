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

import org.citrusframework.spring.xml.SpringXmlBeanSupport;
import org.citrusframework.spring.xml.XmlTemplateFactoryBean;
import org.citrusframework.xml.container.Template;
import org.springframework.beans.factory.BeanCreationException;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.BeanDefinitionBuilder;
import org.springframework.beans.factory.xml.BeanDefinitionParser;
import org.springframework.beans.factory.xml.ParserContext;
import org.springframework.util.StringUtils;
import org.w3c.dom.Element;

public class XmlTemplateBeanDefinitionParser implements BeanDefinitionParser {

    private final JAXBContext jaxbContext;

    public XmlTemplateBeanDefinitionParser(JAXBContext jaxbContext) {
        this.jaxbContext = jaxbContext;
    }

    @Override
    public BeanDefinition parse(Element element, ParserContext parserContext) {
        String name = element.getAttribute("name");
        if (!StringUtils.hasText(name)) {
            throw new BeanCreationException("Must specify proper template name attribute");
        }

        var unmarshaled = SpringXmlBeanSupport.unmarshal(element, jaxbContext, Template.class);
        BeanDefinition beanDefinition = BeanDefinitionBuilder.rootBeanDefinition(XmlTemplateFactoryBean.class)
                .addPropertyValue("template", unmarshaled.value())
                .addPropertyValue("endpointAwareActions", unmarshaled.endpointAwareActions())
                .getBeanDefinition();
        parserContext.getRegistry().registerBeanDefinition(name, beanDefinition);
        return null;
    }
}
