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

package org.citrusframework.xml;

import java.io.IOException;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import jakarta.xml.bind.JAXBContext;
import jakarta.xml.bind.JAXBException;
import org.citrusframework.TestSource;
import org.citrusframework.api.common.MultiTestLoader;
import org.citrusframework.api.common.MultiTestRun;
import org.citrusframework.api.common.TestLoader;
import org.citrusframework.api.common.TestSourceAware;
import org.citrusframework.api.xml.StringSource;
import org.citrusframework.base.DefaultTestCaseRunner;
import org.citrusframework.common.DefaultTestLoader;
import org.citrusframework.common.MultiTestDefinition;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.spi.ReferenceResolverAware;
import org.citrusframework.spi.Resource;
import org.citrusframework.spi.Resources;
import org.citrusframework.util.FileUtils;

/**
 * Loads test case from given XML source.
 */
public class XmlTestLoader extends DefaultTestLoader implements TestSourceAware, MultiTestLoader {

    private TestSource source;

    /** Parse result of a single-test source kept by {@link #openMultiTest()} for the next load */
    private XmlTestCase parsed;

    private final JAXBContext jaxbContext;

    public static final String TEST_NS = "http://citrusframework.org/schema/xml/testcase";
    private static final Pattern NAMESPACE_IS_SET = Pattern.compile(".*<(\\w+:)?test(?:-suite)? .*xmlns(:\\w+)?=\\s*\".*>.*", Pattern.DOTALL);
    private static final Pattern ROOT_TEST_ELEMENT = Pattern.compile("(<test(?:-suite)?)(?=[\\s/>])");

    /**
     * Default constructor.
     */
    public XmlTestLoader() {
        try {
            jaxbContext = JAXBContext.newInstance("org.citrusframework.xml");
        } catch (JAXBException e) {
            throw new CitrusRuntimeException("Failed to create XMLTestLoader instance", e);
        }
    }

    /**
     * Constructor with context file and parent application context field.
     */
    public XmlTestLoader(Class<?> testClass, String testName, String packageName) {
        this();

        this.testClass = testClass;
        this.testName = testName;
        this.packageName = packageName;
    }

    @Override
    public Optional<MultiTestRun> openMultiTest() {
        initializeTestContext();

        String xmlSource = readSource();
        Object file = unmarshal(xmlSource);
        if (file instanceof XmlTestFile testFile) {
            return Optional.of(createMultiTestRun(xmlSource, testFile));
        }

        parsed = (XmlTestCase) file;
        return Optional.empty();
    }

    /**
     * Creates the run of a multi-test file. Each test case of the run comes from a new parse of the source.
     */
    private MultiTestRun createMultiTestRun(String xmlSource, XmlTestFile file) {
        MultiTestDefinition definition = file.toDefinition(testName);
        definition.validate(definition.getName());

        return createMultiTestRun(definition, () -> ((XmlTestFile) unmarshal(xmlSource)).toDefinition(testName));
    }

    private String readSource() {
        try {
            return FileUtils.readToString(getSource().getSourceFile());
        } catch (IOException e) {
            throw new CitrusRuntimeException("Failed to load XML test with name '" + testName + "'", e);
        }
    }

    private Object unmarshal(String xmlSource) {
        try {
            return jaxbContext.createUnmarshaller()
                    .unmarshal(new StringSource(applyNamespace(xmlSource)));
        } catch (JAXBException e) {
            throw new CitrusRuntimeException("Failed to load XML test with name '" + testName + "'", e);
        }
    }

    @Override
    public void doLoad() {
        try {
            XmlTestCase tc = parsed;
            parsed = null;

            if (tc == null) {
                String xmlText = FileUtils.readToString(getSource().getSourceFile());
                Object file;
                try {
                    file = unmarshal(xmlText);
                } catch (CitrusRuntimeException e) {
                    if (e.getCause() instanceof JAXBException) {
                        throw context.handleError(testName, packageName,
                                "Failed to load XML test with name '" + testName + "'", e);
                    }
                    throw e;
                }

                if (file instanceof XmlTestFile testFile) {
                    runMultiTest(createMultiTestRun(xmlText, testFile));
                    return;
                }

                tc = (XmlTestCase) file;
            }

            testCase = tc.getTestCase();
            testCase.setTestClass(testClass);
            testCase.setPackageName(packageName);
            if (runner instanceof DefaultTestCaseRunner) {
                ((DefaultTestCaseRunner) runner).setTestCase(testCase);
            }

            Stream.concat(testCase.getActionBuilders().stream(), testCase.getFinalActionBuilders().stream())
                    .filter(action -> ReferenceResolverAware.class.isAssignableFrom(action.getClass()))
                    .map(ReferenceResolverAware.class::cast)
                    .forEach(action -> action.setReferenceResolver(context.getReferenceResolver()));

            configurer.forEach(handler -> handler.accept(testCase));
            citrus.run(testCase, context);
            handler.forEach(handler -> handler.accept(testCase));
        } catch (IOException e) {
            throw context.handleError(testName, packageName, "Failed to load XML test with name '" + testName + "'", e);
        }
    }

    /**
     * Automatically applies Citrus test namespace if non is set on the root element.
     */
    public static String applyNamespace(String xmlSource) {
        if (NAMESPACE_IS_SET.matcher(xmlSource).matches()) {
            return xmlSource;
        }

        return ROOT_TEST_ELEMENT.matcher(xmlSource).replaceFirst("$1 xmlns=\"" + TEST_NS + "\"");
    }

    /**
     * Gets custom source file for the XML test case. If not set creates default
     * source file path from testName and packageName.
     */
    public TestSource getSource() {
        if (source != null) {
            return source;
        } else {
            String path = packageName.replace('.', '/');
            String fileName = testName.endsWith(FileUtils.FILE_EXTENSION_XML) ? testName : testName + FileUtils.FILE_EXTENSION_XML;
            return new TestSource(TestLoader.XML, testName, Resources.CLASSPATH_RESOURCE_PREFIX + path + "/" + fileName);
        }
    }

    /**
     * Sets custom source file for XML test case.
     */
    @Override
    public void setSource(TestSource source) {
        this.source = source;
    }

    public XmlTestLoader source(String sourceFile) {
        setSource(new TestSource(TestLoader.XML, FileUtils.getBaseName(FileUtils.getFileName(sourceFile)), sourceFile));
        return this;
    }
}
