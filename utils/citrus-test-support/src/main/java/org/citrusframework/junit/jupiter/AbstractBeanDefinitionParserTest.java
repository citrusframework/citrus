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

package org.citrusframework.junit.jupiter;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.TestInstance;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.support.ClassPathXmlApplicationContext;

/**
 * Abstract base JUnit Jupiter test for Citrus bean definition parser unit testing. Provides access to
 * an application context holding bean definitions parsed from Citrus bean definition parsers.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
public abstract class AbstractBeanDefinitionParserTest extends AbstractUnitTest {

    /** Application context holding bean definitions parsed */
    protected ApplicationContext beanDefinitionContext;

    /** All application contexts created by this test class, closed after all tests */
    private final List<ConfigurableApplicationContext> applicationContexts = new ArrayList<>();

    /**
     * Creates the application context with bean definitions parsed. By default searches
     * for SimpleClassName-context.xml application context file in test package and
     * builds child application context.
     */
    @BeforeAll
    protected void parseBeanDefinitions() {
        beanDefinitionContext = createApplicationContext("context");
    }

    /**
     * Creates a new application context with specified child application context. Child application context
     * is named SimpleClassName-[suffix].xml and is located in test class package.
     * @param suffix the application context file suffix
     * @return the application context
     */
    protected ApplicationContext createApplicationContext(String suffix) {
        ApplicationContext context = new ClassPathXmlApplicationContext(
                new String[] {
                        "component-lifecycle-context.xml",
                        this.getClass().getPackage().getName().replace('.', '/')
                                + "/" + getClass().getSimpleName() + "-" + suffix + ".xml"},
                true, applicationContext);

        if (context instanceof ConfigurableApplicationContext configurableContext) {
            applicationContexts.add(configurableContext);
        }

        return context;
    }

    /**
     * Closes all application contexts created by this test class so that auto-started
     * components such as message subscribers do not leak resources.
     */
    @AfterAll
    protected void closeApplicationContexts() {
        for (int i = applicationContexts.size() - 1; i >= 0; i--) {
            applicationContexts.get(i).close();
        }
        applicationContexts.clear();
    }
}
