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

package org.citrusframework.spring;

import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.List;

import org.citrusframework.base.DefaultTestCaseRunner;
import org.citrusframework.TestCase;
import org.citrusframework.TestSource;
import org.citrusframework.api.common.TestLoader;
import org.citrusframework.api.common.TestSourceAware;
import org.citrusframework.common.DefaultTestLoader;
import org.citrusframework.spring.config.CitrusNamespaceParserRegistry;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.util.FileUtils;
import org.springframework.beans.factory.NoSuchBeanDefinitionException;
import org.springframework.beans.factory.xml.BeanDefinitionParser;
import org.springframework.context.ApplicationContext;
import org.springframework.context.support.ClassPathXmlApplicationContext;

import static java.lang.String.format;

/**
 * Loads test case as Spring bean from XML application context file. Loader holds application context file
 * for test case and a parent application context. At runtime this class loads the Spring application context and gets
 * test case bean instance from context.
 *
 * @since 2.1
 */
public class SpringXmlTestLoader extends DefaultTestLoader implements TestSourceAware {

    private TestSource source;

    @Override
    protected void doLoad() {
        ApplicationContext ctx = loadApplicationContext();

        try {
            testCase = ctx.getBean(testName, TestCase.class);
            if (runner instanceof DefaultTestCaseRunner defaultTestCaseRunner) {
                defaultTestCaseRunner.setTestCase(testCase);
            }

            configurer.forEach(handler -> handler.accept(testCase));
            citrus.run(testCase, context);
            handler.forEach(handler -> handler.accept(testCase));
        } catch (NoSuchBeanDefinitionException e) {
            logger.error(
                """
                The bean test representation could not be found in the context. This means, that either
                the name of the test does not match the expected name '{}' or there was a failure parsing
                 the xml representation. Failed to load Spring XML test with name '
                """, testName, e);
            throw context.handleError(testName, packageName,
                "Failed to load Spring XML test with name '" + testName + "'", e);
        }
    }

    /**
     * Create new Spring bean application context with test case XML file,
     * helper and parent context file.
     */
    private ApplicationContext loadApplicationContext() {
        try {
            ApplicationContext parentApplicationContext = getParentApplicationContext();
            configureCustomParsers(parentApplicationContext);

            return new ClassPathXmlApplicationContext(
                new String[]{
                    getSource().getFilePath(),
                    "org/citrusframework/spring/annotation-config-ctx.xml"},
                true, parentApplicationContext);
        } catch (Exception e) {
            throw citrusContext.getTestContextFactory().getObject()
                .handleError(testName, packageName, "Failed to load test case", e);
        }
    }

    /**
     * Configures the CitrusNamespaceParserRegistry with custom parsers
     */
    @SuppressWarnings("deprecation")
    private void configureCustomParsers(ApplicationContext parentApplicationContext) {
        List<SpringXmlTestLoaderConfiguration> beanDefinitionParserConfigurationList = retrieveSpringXmlTestLoaderConfigurations(
            parentApplicationContext);

        for (SpringXmlTestLoaderConfiguration loaderConfiguration : beanDefinitionParserConfigurationList) {
            for (BeanDefinitionParserConfiguration beanDefinitionParserConfiguration : loaderConfiguration.parserConfigurations()) {
                Class<? extends BeanDefinitionParser> parserClass = beanDefinitionParserConfiguration.parser();
                try {
                    if (parserClass != null) {
                        BeanDefinitionParser parserOverride = parserClass.getDeclaredConstructor()
                            .newInstance();
                        CitrusNamespaceParserRegistry.registerParser(
                            beanDefinitionParserConfiguration.name(), parserOverride);
                    }
                } catch (NoSuchMethodException | InstantiationException |
                         InvocationTargetException | IllegalAccessException e) {
                    throw new CitrusRuntimeException(
                        format("Could not install custom BeanDefinitionParser '%s'",
                            parserClass), e);
                }
            }
        }

    }

    /**
     * Retrieves a collection of optional SpringXmlTestLoaderConfigurations. This collection is composed of:
     * <ul>
     *     <li>Annotations at the class level of the current test being executed.</li>
     *     <li>Annotations provided by all {@link SpringXmlTestLoaderConfigurer} beans found in the application context.</li>
     * </ul>
     *
     * @param applicationContext the application context that optionally provides {@link SpringXmlTestLoaderConfigurer} beans
     * @return a collection of SpringXmlTestLoaderConfigurations
     *
     * @see SpringXmlTestLoaderConfigurer
     */
    private List<SpringXmlTestLoaderConfiguration> retrieveSpringXmlTestLoaderConfigurations(
        ApplicationContext applicationContext) {
        List<SpringXmlTestLoaderConfiguration> beanDefinitionParserConfigurationList = new ArrayList<>();

        addOptionalTestClassLevelAnnotation(
            testClass,
            beanDefinitionParserConfigurationList);
        addOptionalConfigurerClassLevelAnnotations(applicationContext,
            beanDefinitionParserConfigurationList);

        return beanDefinitionParserConfigurationList;
    }

    private void addOptionalConfigurerClassLevelAnnotations(ApplicationContext applicationContext,
        List<SpringXmlTestLoaderConfiguration> beanDefinitionParserConfigurationList) {
        if (applicationContext != null) {
            applicationContext.getBeansOfType(
                SpringXmlTestLoaderConfigurer.class).values().forEach(configurer ->
                addOptionalTestClassLevelAnnotation(configurer.getClass(),
                    beanDefinitionParserConfigurationList)
            );
        }
    }

    private void addOptionalTestClassLevelAnnotation(Class<?> testClass,
        List<SpringXmlTestLoaderConfiguration> beanDefinitionParserConfigurationList) {

        SpringXmlTestLoaderConfiguration loaderConfiguration = testClass.getAnnotation(
            SpringXmlTestLoaderConfiguration.class);
        if (loaderConfiguration != null) {
            beanDefinitionParserConfigurationList.add(loaderConfiguration);
        }
    }

    private ApplicationContext getParentApplicationContext() {
        if (citrusContext instanceof CitrusSpringContext citrusSpringContext) {
            return citrusSpringContext.getApplicationContext();
        }

        return null;
    }

    /**
     * Gets custom Spring application context file for the XML test case. If not set creates default
     * context file path from testName and packageName.
     */
    public TestSource getSource() {
        if (source != null) {
            return source;
        } else {
            String path = packageName.replace('.', '/');
            String fileName = testName.endsWith(FileUtils.FILE_EXTENSION_XML) ? testName
                : testName + FileUtils.FILE_EXTENSION_XML;
            return new TestSource(TestLoader.XML, testName, path + "/" + fileName);
        }
    }

    /**
     * Sets custom Spring application context file for XML test case.
     */
    @Override
    public void setSource(TestSource source) {
        this.source = source;
    }

    public SpringXmlTestLoader source(String sourceFile) {
        setSource(
            new TestSource(TestLoader.XML, FileUtils.getBaseName(FileUtils.getFileName(sourceFile)),
                sourceFile));
        return this;
    }
}
