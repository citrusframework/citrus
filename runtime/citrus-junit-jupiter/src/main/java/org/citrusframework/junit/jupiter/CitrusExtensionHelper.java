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

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import org.citrusframework.Citrus;
import org.citrusframework.CitrusInstanceManager;
import org.citrusframework.dsl.DefaultTestActions;
import org.citrusframework.base.DefaultTestCase;
import org.citrusframework.GherkinTestActionRunner;
import org.citrusframework.TestActionRunner;
import org.citrusframework.dsl.TestActionSupport;
import org.citrusframework.TestCase;
import org.citrusframework.TestCaseRunner;
import org.citrusframework.TestCaseRunnerFactory;
import org.citrusframework.TestIdentity;
import org.citrusframework.TestIdentityAware;
import org.citrusframework.base.annotations.CitrusAnnotations;
import org.citrusframework.annotations.CitrusTest;
import org.citrusframework.annotations.CitrusTestSource;
import org.citrusframework.common.CompositeTestLoader;
import org.citrusframework.common.DefaultTestLoader;
import org.citrusframework.common.ResolvedTestSource;
import org.citrusframework.common.TestSourceResolver;
import org.citrusframework.api.common.TestLoader;
import org.citrusframework.api.common.TestSourceAware;
import org.citrusframework.common.TestSourceHelper;
import org.citrusframework.context.TestContext;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.spi.Resource;
import org.citrusframework.spi.Resources;
import org.citrusframework.util.FileUtils;
import org.citrusframework.util.ObjectHelper;
import org.citrusframework.util.StringUtils;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.ParameterContext;
import org.junit.jupiter.api.extension.ParameterResolutionException;

public final class CitrusExtensionHelper {

    /** Name of the test engine in the test identity */
    private static final String ENGINE_NAME = "junit-jupiter";

    private static final ThreadLocal<Citrus> CURRENT_CITRUS = new ThreadLocal<>();

    /** Identity of the dynamic test that runs in the current thread */
    private static final ThreadLocal<TestIdentity> CURRENT_DYNAMIC_TEST = new ThreadLocal<>();

    /**
     * Prevent instantiation of utility class
     */
    private CitrusExtensionHelper() {
        // prevent instantiation
    }

    /**
     * Checks for test factory annotations on test method.
     */
    public static boolean isTestFactoryMethod(Method method) {
        return method.isAnnotationPresent(CitrusTestFactory.class);
    }

    /**
     * Checks for Citrus test source annotations on test method.
     */
    public static boolean isTestSourceMethod(Method method) {
        return method.isAnnotationPresent(CitrusTestSource.class);
    }

    /**
     * Gets the test name that is set in the {@link CitrusTest} annotation of the test method.
     */
    private static Optional<String> getCustomTestName(Method method) {
        return Optional.ofNullable(method.getAnnotation(CitrusTest.class))
                .map(CitrusTest::name)
                .filter(StringUtils::hasText);
    }

    /**
     * Creates new test runner instance for this test method.
     */
    public static TestCaseRunner createTestRunner(String testName, ExtensionContext extensionContext) {
        TestCaseRunner testCaseRunner = TestCaseRunnerFactory.createRunner(
            new DefaultTestCase(), getTestContext(extensionContext));
        testCaseRunner.testClass(extensionContext.getRequiredTestClass());
        testCaseRunner.name(testName);
        testCaseRunner.packageName(extensionContext.getRequiredTestClass().getPackage().getName());

        return testCaseRunner;
    }

    /**
     * Get the {@link TestCaseRunner} associated with the supplied {@code ExtensionContext} and its required test class name.
     * @return the {@code TestCaseRunner} (never {@code null})
     */
    @SuppressWarnings("deprecation")
    public static TestCaseRunner getTestRunner(ExtensionContext extensionContext) {
        ObjectHelper.assertNotNull(extensionContext, "ExtensionContext must not be null");

        return extensionContext.getStore(CitrusExtension.NAMESPACE).getOrComputeIfAbsent(getBaseKey(extensionContext) + TestCaseRunner.class.getSimpleName(), key -> {
            String testName = getCustomTestName(extensionContext.getRequiredTestMethod())
                    .orElseGet(() -> extensionContext.getRequiredTestClass().getSimpleName() + "." + extensionContext.getRequiredTestMethod().getName());

            return createTestRunner(testName, extensionContext);
        }, TestCaseRunner.class);
    }

    /**
     * Get the {@link TestLoader} associated with the supplied {@code ExtensionContext} and its required test class name.
     * @return the {@code TestLoader} (never {@code null})
     */
    @SuppressWarnings("deprecation")
    public static TestLoader getTestLoader(ExtensionContext extensionContext) {
        ObjectHelper.assertNotNull(extensionContext, "ExtensionContext must not be null");

        return extensionContext.getStore(CitrusExtension.NAMESPACE).getOrComputeIfAbsent(getBaseKey(extensionContext) + TestLoader.class.getSimpleName(),
                key -> {
                    TestLoader testLoader = createTestLoader(extensionContext);
                    TestIdentity testIdentity = getTestIdentity(extensionContext);
                    testLoader.configureTestCase(testCase -> setTestIdentity(testCase, testIdentity));
                    return testLoader;
                }, TestLoader.class);
    }

    /**
     * Get the {@link TestCase} associated with the supplied {@code ExtensionContext} and its required test class name.
     * @return the {@code TestCase} (never {@code null})
     */
    @SuppressWarnings("deprecation")
    public static TestCase getTestCase(ExtensionContext extensionContext) {
        ObjectHelper.assertNotNull(extensionContext, "ExtensionContext must not be null");
        return extensionContext.getStore(CitrusExtension.NAMESPACE).getOrComputeIfAbsent(getBaseKey(extensionContext) + TestCase.class.getSimpleName(), key -> {
            if (CitrusExtensionHelper.isTestSourceMethod(extensionContext.getRequiredTestMethod())) {
                return getTestLoader(extensionContext).getTestCase();
            } else {
                return getTestRunner(extensionContext).getTestCase();
            }
        }, TestCase.class);
    }

    /**
     * Creates new test loader which has TestNG test annotations set for test execution. Only
     * suitable for tests that get created at runtime through factory method. Subclasses
     * may overwrite this in order to provide custom test loader with custom test annotations set.
     */
    public static TestLoader createTestLoader(ExtensionContext extensionContext) {
        Method method = extensionContext.getRequiredTestMethod();

        if (isTestFactoryMethod(method)) {
            TestLoader testLoader = new DefaultTestLoader();
            configure(testLoader, extensionContext, method, new String[]{}, null, new String[]{}, new String[]{});
            return testLoader;
        }

        TestLoader testLoader;
        if (CitrusExtensionHelper.isTestSourceMethod(method)) {
            CitrusTestSource citrusTestAnnotation = method.getAnnotation(CitrusTestSource.class);

            List<ResolvedTestSource> resolvedTestSources = TestSourceResolver.resolve(citrusTestAnnotation, method);
            if (resolvedTestSources.size() > 1) {
                List<String> testNames = new ArrayList<>();
                List<TestLoader> delegates = new ArrayList<>();

                for (ResolvedTestSource resolvedTestSource : resolvedTestSources) {
                    TestLoader delegate = TestLoader.lookup(citrusTestAnnotation.type())
                            .orElseThrow(() -> new CitrusRuntimeException(String.format("Missing test loader for type '%s'", citrusTestAnnotation.type())));

                    delegate.setTestClass(extensionContext.getRequiredTestClass());
                    delegate.setTestName(resolvedTestSource.getTestName());
                    delegate.setPackageName(resolvedTestSource.getPackageName());
                    CitrusAnnotations.injectAll(delegate, getCitrus(extensionContext));

                    if (resolvedTestSource.getSource() != null && delegate instanceof TestSourceAware testSourceAware) {
                        testSourceAware.setSource(TestSourceHelper.create(resolvedTestSource.getSource()));
                    }

                    testNames.add(resolvedTestSource.getTestName());
                    delegates.add(delegate);
                }

                return new CompositeTestLoader(testNames, delegates);
            }

            testLoader = TestLoader.lookup(citrusTestAnnotation.type())
                    .orElseThrow(() -> new CitrusRuntimeException(String.format("Missing test loader for type '%s'", citrusTestAnnotation.type())));

            ResolvedTestSource resolvedTestSource = resolvedTestSources.get(0);
            configure(testLoader, extensionContext, method, new String[]{ resolvedTestSource.getTestName() },
                    resolvedTestSource.getPackageName(), new String[]{},
                    resolvedTestSource.getSource() != null ? new String[]{ resolvedTestSource.getSource() } : new String[]{});
        } else {
            testLoader = new DefaultTestLoader();
            configure(testLoader, extensionContext, method, new String[]{}, null, new String[]{}, new String[]{});
        }

        return testLoader;
    }

    /**
     * Get the {@link TestContext} associated with the supplied {@code ExtensionContext} and its required test class name.
     * @return the {@code TestContext} (never {@code null})
     */
    @SuppressWarnings("deprecation")
    public static TestContext getTestContext(ExtensionContext extensionContext) {
        ObjectHelper.assertNotNull(extensionContext, "ExtensionContext must not be null");
        return extensionContext.getStore(CitrusExtension.NAMESPACE).getOrComputeIfAbsent(getBaseKey(extensionContext) + TestContext.class.getSimpleName(),
                key -> getCitrus(extensionContext).getCitrusContext().createTestContext(), TestContext.class);
    }

    /**
     * Removes all stored objects related to the current test execution.
     */
    public static void clearStoredObjects(ExtensionContext extensionContext) {
        ExtensionContext.Store store = extensionContext.getStore(CitrusExtension.NAMESPACE);
        String baseKey = getBaseKey(extensionContext);
        store.remove(baseKey + TestLoader.class.getSimpleName());
        store.remove(baseKey + TestContext.class.getSimpleName());
        store.remove(baseKey + TestCase.class.getSimpleName());
        store.remove(baseKey + TestCaseRunner.class.getSimpleName());
    }

    /**
     * Gets base key for store.
     */
    public static String getBaseKey(ExtensionContext extensionContext) {
        String uniqueId = extensionContext.getUniqueId();
        if (StringUtils.hasText(uniqueId)) {
            return uniqueId + "#";
        }
        Method method = extensionContext.getRequiredTestMethod();
        String parameterTypes = Arrays.stream(method.getParameterTypes())
                .map(Class::getName)
                .collect(Collectors.joining(","));
        return extensionContext.getRequiredTestClass().getName() + "." + method.getName() + "(" + parameterTypes + ")#";
    }

    /**
     * Get the {@link Citrus} associated with the supplied {@code ExtensionContext}.
     * @return the {@code Citrus} (never {@code null})
     */
    public static Citrus getCitrus(ExtensionContext extensionContext) {
        ObjectHelper.assertNotNull(extensionContext, "ExtensionContext must not be null");
        Citrus citrus = extensionContext.getStore(CitrusExtension.NAMESPACE).get(Citrus.class.getName(), Citrus.class);

        if (citrus == null) {
            throw new CitrusRuntimeException("Missing Citrus instance in JUnit Jupiter extension context");
        }

        return citrus;
    }

    /**
     * Sets the {@link Citrus} instance on the root {@code ExtensionContext}.
     */
    public static void setCitrus(Citrus citrus, ExtensionContext extensionContext) {
        ObjectHelper.assertNotNull(extensionContext, "ExtensionContext must not be null");
        extensionContext.getRoot().getStore(CitrusExtension.NAMESPACE).put(Citrus.class.getName(), citrus);
    }

    /**
     * Sets the {@link Citrus} instance on the current scoped {@code ExtensionContext} without overwriting root context.
     */
    public static void setScopedCitrus(Citrus citrus, ExtensionContext extensionContext) {
        ObjectHelper.assertNotNull(extensionContext, "ExtensionContext must not be null");
        extensionContext.getStore(CitrusExtension.NAMESPACE).put(Citrus.class.getName(), citrus);
    }

    /**
     * Removes the {@link Citrus} instance on the {@code ExtensionContext}.
     */
    public static void removeCitrus(ExtensionContext extensionContext) {
        ObjectHelper.assertNotNull(extensionContext, "ExtensionContext must not be null");
        extensionContext.getStore(CitrusExtension.NAMESPACE).remove(Citrus.class.getName());
        extensionContext.getRoot().getStore(CitrusExtension.NAMESPACE).remove(Citrus.class.getName());
    }

    static void bindCurrentCitrus(Citrus citrus) {
        CURRENT_CITRUS.set(citrus);
    }

    static void clearCurrentCitrus() {
        CURRENT_CITRUS.remove();
    }

    static Citrus getCurrentCitrusOrDefault() {
        Citrus current = CURRENT_CITRUS.get();
        return current != null ? current : CitrusInstanceManager.getOrDefault();
    }

    /**
     * Gets the identity of the JUnit test with the given context. A dynamic test has no class and method of its own, so
     * it gets those of its test factory.
     */
    private static TestIdentity getTestIdentity(ExtensionContext extensionContext) {
        ExtensionContext declaring = extensionContext;
        while (declaring.getTestMethod().isEmpty() && declaring.getParent().isPresent()) {
            declaring = declaring.getParent().get();
        }

        return TestIdentity.builder(ENGINE_NAME)
                .className(declaring.getTestClass().map(Class::getName).orElse(null))
                .methodName(declaring.getTestMethod().map(Method::getName).orElse(null))
                .displayName(extensionContext.getDisplayName())
                .uniqueId(extensionContext.getUniqueId())
                .build();
    }

    private static void setTestIdentity(TestCase testCase, TestIdentity testIdentity) {
        if (testIdentity != null && testCase instanceof TestIdentityAware identityAware) {
            identityAware.setTestIdentity(testIdentity);
        }
    }

    /**
     * Sets the dynamic test that runs in the current thread.
     * @return the dynamic test that has run another one in the same thread, or null
     */
    static TestIdentity bindCurrentDynamicTest(ExtensionContext extensionContext) {
        TestIdentity outer = CURRENT_DYNAMIC_TEST.get();
        CURRENT_DYNAMIC_TEST.set(getTestIdentity(extensionContext));
        return outer;
    }

    static void restoreCurrentDynamicTest(TestIdentity outer) {
        if (outer == null) {
            CURRENT_DYNAMIC_TEST.remove();
        } else {
            CURRENT_DYNAMIC_TEST.set(outer);
        }
    }

    /**
     * The test cases of the given loader get the identity of the dynamic test that runs them. JUnit does not tell the
     * identity before the dynamic test runs.
     */
    static void identifyDynamicTest(TestLoader testLoader) {
        testLoader.configureTestCase(testCase -> setTestIdentity(testCase, CURRENT_DYNAMIC_TEST.get()));
    }

    public static Object resolveParameter(ParameterContext parameterContext, ExtensionContext extensionContext) throws ParameterResolutionException {
        TestCaseRunner runner = CitrusExtensionHelper.getTestRunner(extensionContext);
        if (TestCaseRunner.class.isAssignableFrom(parameterContext.getParameter().getType())) {
            return runner;
        } else if (GherkinTestActionRunner.class.isAssignableFrom(parameterContext.getParameter().getType())) {
            return runner;
        } else if (TestActionRunner.class.isAssignableFrom(parameterContext.getParameter().getType())) {
            return runner;
        } else if (TestContext.class.isAssignableFrom(parameterContext.getParameter().getType())) {
            return CitrusExtensionHelper.getTestContext(extensionContext);
        } else if (TestActionSupport.class.isAssignableFrom(parameterContext.getParameter().getType())) {
            return new DefaultTestActions();
        }

        throw new CitrusRuntimeException(String.format("Failed to resolve parameter %s", parameterContext.getParameter()));
    }

    /**
     * Checks if Citrus instance is present in given extension context.
     */
    public static boolean requiresCitrus(ExtensionContext extensionContext) {
        ObjectHelper.assertNotNull(extensionContext, "ExtensionContext must not be null");
        Citrus citrus = extensionContext.getStore(CitrusExtension.NAMESPACE).get(Citrus.class.getName(), Citrus.class);
        return citrus == null;
    }

    /**
     * Configure given test loader instance with proper test name, package name and optional sources based on
     * Citrus test annotation information.
     */
    private static void configure(TestLoader testLoader, ExtensionContext extensionContext, Method method,
                                  String[] methodNames, String methodPackageName, String[] packagesToScan, String[] sources) {
        String testClassName = extensionContext.getRequiredTestClass().getSimpleName();
        String packageName = method.getDeclaringClass().getPackage().getName();
        String source = null;

        if (StringUtils.hasText(methodPackageName)) {
            packageName = methodPackageName;
        }

        String testName;
        if (methodNames.length > 0) {
            testName = methodNames[0];
        } else if (packagesToScan.length == 0 && sources.length == 0) {
            testName = method.getName();
        } else {
            testName = testClassName;
        }

        if (sources.length > 0) {
            source = sources[0];

            Resource file = FileUtils.getFileResource(source);
            testName = FileUtils.getBaseName(FileUtils.getFileName(file.location()));

            packageName = source;
            if (packageName.startsWith(Resources.CLASSPATH_RESOURCE_PREFIX)) {
                packageName = source.substring(Resources.CLASSPATH_RESOURCE_PREFIX.length());
            }

            if (StringUtils.hasText(packageName) && packageName.contains("/")) {
                packageName = packageName.substring(0, packageName.lastIndexOf("/"));
            }

            packageName = packageName.replace("/", ".");
        }

        if (!isTestFactoryMethod(method) && !isTestSourceMethod(method)) {
            Optional<String> customTestName = getCustomTestName(method);
            if (customTestName.isPresent()) {
                testName = customTestName.get();
            } else if (!testClassName.equals(testName)) {
                testName = testClassName + "." + testName;
            }
        }

        if (extensionContext.getDisplayName().startsWith("[")) {
            // seems to be a parameterized test
            testName = "%s (%s)".formatted(testName, extensionContext.getDisplayName());
        }

        testLoader.setTestClass(extensionContext.getRequiredTestClass());
        testLoader.setTestName(testName);
        testLoader.setPackageName(packageName);

        CitrusAnnotations.injectAll(testLoader, CitrusExtensionHelper.getCitrus(extensionContext));

        if (testLoader instanceof TestSourceAware) {
            ((TestSourceAware) testLoader).setSource(TestSourceHelper.create(source));
        }
    }
}
