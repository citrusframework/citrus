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

package org.citrusframework.yaml;

import java.io.IOException;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import java.util.logging.Level;

import org.citrusframework.TestActionBuilder;
import org.citrusframework.TestSource;
import org.citrusframework.api.common.MultiTestLoader;
import org.citrusframework.api.common.MultiTestRun;
import org.citrusframework.api.common.TestLoader;
import org.citrusframework.api.common.TestSourceAware;
import org.citrusframework.base.DefaultTestCaseRunner;
import org.citrusframework.common.DefaultTestLoader;
import org.citrusframework.common.MultiTestDefinition;
import org.citrusframework.endpoint.EndpointBuilder;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.spi.ReferenceResolverAware;
import org.citrusframework.spi.Resource;
import org.citrusframework.spi.Resources;
import org.citrusframework.util.FileUtils;
import org.citrusframework.yaml.actions.CreateEndpoint;
import org.citrusframework.yaml.actions.YamlTestActionBuilder;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.TypeDescription;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.error.YAMLException;
import org.yaml.snakeyaml.introspector.BeanAccess;
import org.yaml.snakeyaml.introspector.Property;
import org.yaml.snakeyaml.introspector.PropertyUtils;

/**
 * Loads test case from given YAML source.
 */
public class YamlTestLoader extends DefaultTestLoader implements TestSourceAware, MultiTestLoader {

    private TestSource source;

    /** Parse result of a single-test source kept by {@link #openMultiTest()} for the next load */
    private YamlTestFile parsed;

    private final Yaml yaml;

    private final CitrusYamlConstructor yamlConstructor;

    /**
     * Default constructor.
     */
    public YamlTestLoader() {
        CitrusYamlConstructor constructor = new CitrusYamlConstructor(YamlTestFile.class, new LoaderOptions());
        this.yamlConstructor = constructor;

        constructor.setPropertyUtils(new PropertyUtils() {
            @Override
            public Property getProperty(Class<?> type, String name, BeanAccess beanAccess) {
                return super.getProperty(type, camelCase(name), beanAccess);
            }
        });

        try {
            Level original = java.util.logging.Logger.getLogger("org.yaml.snakeyaml.introspector").getLevel();
            if (!Level.SEVERE.equals(original)) {
                // Avoid snakeyaml warning messages due to missing methods in org.citrusframework.yaml.TestActions
                java.util.logging.Logger.getLogger("org.yaml.snakeyaml.introspector").setLevel(java.util.logging.Level.SEVERE);
            }
        } catch (Exception e) {
            // ignore and keep the original log level
        }

        Map<String, TestActionBuilder<?>> builders = YamlTestActionBuilder.lookup();
        if (!builders.isEmpty()) {
            TypeDescription actions = new TypeDescription(TestActions.class);
            for (Map.Entry<String, TestActionBuilder<?>> builder : builders.entrySet()) {
                actions.substituteProperty(camelCase(builder.getKey().replaceAll("\\.", "-")),
                        builder.getValue().getClass(), "getAction", "setAction", TestActionBuilder.class);
            }
            constructor.addTypeDescription(actions);
        }

        Map<String, EndpointBuilder<?>> endpointBuilders = EndpointBuilder.lookup();
        if (!endpointBuilders.isEmpty()) {
            TypeDescription createEndpoint = new TypeDescription(CreateEndpoint.class);
            TypeDescription endpoint = new TypeDescription(YamlTestCase.Endpoint.class);
            for (Map.Entry<String, EndpointBuilder<?>> builder : endpointBuilders.entrySet()) {
                endpoint.substituteProperty(camelCase(builder.getKey().replaceAll("\\.", "-")),
                        builder.getValue().getClass(), "getBuilder", "setBuilder", EndpointBuilder.class);

                createEndpoint.substituteProperty(camelCase(builder.getKey().replaceAll("\\.", "-")),
                        builder.getValue().getClass(), "getEndpoint", "setEndpoint", EndpointBuilder.class);
            }

            constructor.addTypeDescription(endpoint);
            constructor.addTypeDescription(createEndpoint);
        }

        yaml = new Yaml(constructor);
    }

    /**
     * Constructor with context file and parent application context field.
     */
    public YamlTestLoader(Class<?> testClass, String testName, String packageName) {
        this();

        this.testClass = testClass;
        this.testName = testName;
        this.packageName = packageName;
    }

    @Override
    public Optional<MultiTestRun> openMultiTest() {
        initializeTestContext();

        String yamlSource = readSource();
        YamlTestFile file;
        try {
            yamlConstructor.setSourceFilePath(getSource().getFilePath());
            file = yaml.load(yamlSource);
        } catch (YAMLException e) {
            throw YamlErrorTranslator.translate(e);
        }
        file.validateRoot(testName);
        if (!file.isMultiTest()) {
            parsed = file;
            return Optional.empty();
        }

        return Optional.of(createMultiTestRun(yamlSource, file));
    }

    /**
     * Creates the run of a multi-test file. Each test case of the run comes from a new parse of the source.
     */
    private MultiTestRun createMultiTestRun(String yamlSource, YamlTestFile file) {
        MultiTestDefinition definition = file.toDefinition(testName);
        definition.validate(definition.getName());

        return createMultiTestRun(definition, () -> {
            try {
                yamlConstructor.setSourceFilePath(getSource().getFilePath());
                return yaml.<YamlTestFile>load(yamlSource).toDefinition(testName);
            } catch (YAMLException e) {
                throw YamlErrorTranslator.translate(e);
            }
        });
    }

    private String readSource() {
        try {
            return FileUtils.readToString(getSource().getSourceFile());
        } catch (IOException e) {
            throw new CitrusRuntimeException("Failed to load YAML test with name '" + testName + "'", e);
        }
    }

    @Override
    public void doLoad() {
        try {
            YamlTestFile tc = parsed;
            parsed = null;

            if (tc == null) {
                Resource yamlSource = getSource().getSourceFile();
                String yamlText = FileUtils.readToString(yamlSource);
                yamlConstructor.setSourceFilePath(getSource().getFilePath());
                tc = yaml.load(yamlText);
                tc.validateRoot(testName);

                if (tc.isMultiTest()) {
                    runMultiTest(createMultiTestRun(yamlText, tc));
                    return;
                }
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
            throw context.handleError(testName, packageName, "Failed to load YAML test with name '" + testName + "'", e);
        } catch (YAMLException e) {
            throw YamlErrorTranslator.translate(e);
        }
    }

    /**
     * Gets custom source file for the YAML test case. If not set creates default
     * source file path from testName and packageName.
     */
    public TestSource getSource() {
        if (source != null) {
            return source;
        } else {
            String path = packageName.replace('.', '/');
            String fileName = testName.endsWith(FileUtils.FILE_EXTENSION_YAML) ? testName : testName + FileUtils.FILE_EXTENSION_YAML;
            return new TestSource(TestLoader.YAML, testName, Resources.CLASSPATH_RESOURCE_PREFIX + path + "/" + fileName);
        }
    }

    /**
     * Sets custom source file for YAML test case.
     */
    @Override
    public void setSource(TestSource source) {
        this.source = source;
    }

    /**
     * Convert dash style to camel case.
     */
    private static String camelCase(String input) {
        if (input.indexOf('-') < 0) {
            return input;
        }

        StringBuilder result = new StringBuilder();
        for (int i = 0; i < input.length(); i++) {
            if (input.charAt(i) == '-') {
                if (i == input.length() - 1) {
                    continue;
                }
                result.append(String.valueOf(input.charAt(++i)).toUpperCase());
            } else {
                result.append(input.charAt(i));
            }
        }
        return result.toString();
    }
}
