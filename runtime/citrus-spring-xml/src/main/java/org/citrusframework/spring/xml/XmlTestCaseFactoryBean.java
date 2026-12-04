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

import java.util.LinkedHashMap;
import java.util.List;

import org.citrusframework.TestAction;
import org.citrusframework.TestActionBuilder;
import org.citrusframework.TestCase;
import org.citrusframework.base.DefaultTestCase;
import org.citrusframework.spi.ReferenceResolver;
import org.citrusframework.spi.ReferenceResolverAware;
import org.citrusframework.xml.XmlTestCase;
import org.springframework.beans.factory.FactoryBean;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;

public class XmlTestCaseFactoryBean implements FactoryBean<TestCase>, ApplicationContextAware, InitializingBean {

    private ApplicationContext applicationContext;
    private XmlTestCase xmlTestCase;
    private List<Object> endpointAwareActions = List.of();
    private TestCase testCase;

    @Override
    public void afterPropertiesSet() {
        ReferenceResolver referenceResolver = SpringXmlBeanSupport.createReferenceResolver(applicationContext);
        SpringXmlBeanSupport.resolveSpringEndpoints(endpointAwareActions, applicationContext);

        DefaultTestCase source = (DefaultTestCase) xmlTestCase.getTestCase();
        SpringXmlTestCase target = new SpringXmlTestCase(applicationContext);
        target.setName(source.getName());
        target.setDescription(source.getDescription());
        target.setMetaInfo(source.getMetaInfo());
        target.setVariableDefinitions(new LinkedHashMap<>(source.getVariableDefinitions()));
        target.getParameters().putAll(source.getParameters());
        target.getEndpointDefinitions().addAll(source.getEndpointDefinitions());
        target.getEndpoints().addAll(source.getEndpoints());
        target.getBeanDefinitions().addAll(source.getBeanDefinitions());
        target.setGroups(source.getGroups());
        target.setTimeout(source.getTimeout());
        target.setPackageName(source.getPackageName());
        target.setTestClass(source.getTestClass());
        target.setActions(buildActions(source.getActionBuilders(), referenceResolver));
        target.setFinalActions(buildActions(source.getFinalActionBuilders(), referenceResolver));
        testCase = target;
    }

    private static List<TestAction> buildActions(List<TestActionBuilder<?>> builders, ReferenceResolver referenceResolver) {
        return builders.stream().<TestAction>map(builder -> {
            if (builder instanceof ReferenceResolverAware resolverAware) {
                resolverAware.setReferenceResolver(referenceResolver);
            }
            return builder.build();
        }).toList();
    }

    @Override
    public TestCase getObject() {
        return testCase;
    }

    @Override
    public Class<?> getObjectType() {
        return TestCase.class;
    }

    @Override
    public void setApplicationContext(ApplicationContext applicationContext) {
        this.applicationContext = applicationContext;
    }

    public void setXmlTestCase(XmlTestCase xmlTestCase) {
        this.xmlTestCase = xmlTestCase;
    }

    public void setEndpointAwareActions(List<Object> endpointAwareActions) {
        this.endpointAwareActions = endpointAwareActions;
    }
}
