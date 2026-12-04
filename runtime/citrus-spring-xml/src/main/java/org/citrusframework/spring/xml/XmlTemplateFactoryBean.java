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

package org.citrusframework.spring.xml;

import java.util.List;

import org.citrusframework.container.Template;
import org.springframework.beans.factory.FactoryBean;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;

public class XmlTemplateFactoryBean implements FactoryBean<Template>, ApplicationContextAware, InitializingBean {

    private ApplicationContext applicationContext;
    private org.citrusframework.xml.container.Template template;
    private List<Object> endpointAwareActions = List.of();
    private Template builtTemplate;

    @Override
    public void afterPropertiesSet() {
        SpringXmlBeanSupport.resolveSpringEndpoints(endpointAwareActions, applicationContext);
        template.setReferenceResolver(SpringXmlBeanSupport.createReferenceResolver(applicationContext));
        builtTemplate = template.build();
    }

    @Override
    public Template getObject() {
        return builtTemplate;
    }

    @Override
    public Class<?> getObjectType() {
        return Template.class;
    }

    @Override
    public void setApplicationContext(ApplicationContext applicationContext) {
        this.applicationContext = applicationContext;
    }

    public void setTemplate(org.citrusframework.xml.container.Template template) {
        this.template = template;
    }

    public void setEndpointAwareActions(List<Object> endpointAwareActions) {
        this.endpointAwareActions = endpointAwareActions;
    }
}
