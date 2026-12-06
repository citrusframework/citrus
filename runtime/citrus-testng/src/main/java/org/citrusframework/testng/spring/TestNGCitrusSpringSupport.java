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

package org.citrusframework.testng.spring;

import java.lang.reflect.Method;
import java.util.Date;
import java.util.List;
import java.util.Optional;

import org.citrusframework.*;
import org.citrusframework.CitrusContext;
import org.citrusframework.base.annotations.CitrusAnnotations;
import org.citrusframework.annotations.CitrusTest;
import org.citrusframework.annotations.CitrusTestSource;
import org.citrusframework.common.DefaultTestLoader;
import org.citrusframework.api.common.TestLoader;
import org.citrusframework.dsl.DefaultTestActions;
import org.citrusframework.message.DefaultPayloadBuilders;
import org.citrusframework.message.PayloadBuilders;
import org.citrusframework.spring.config.CitrusSpringConfig;
import org.citrusframework.context.TestContext;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.message.DefaultMessageProcessors;
import org.citrusframework.message.Processors;
import org.citrusframework.spring.CitrusSpringContext;
import org.citrusframework.spring.CitrusSpringContextProvider;
import org.citrusframework.testng.TestNGHelper;
import org.citrusframework.testng.TestNGSuiteState;
import org.citrusframework.util.ObjectHelper;
import org.citrusframework.validation.DefaultValidations;
import org.citrusframework.validation.Validations;
import org.citrusframework.variable.DefaultVariableExtractors;
import org.citrusframework.variable.VariableExtractors;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.testng.AbstractTestNGSpringContextTests;
import org.testng.IHookCallBack;
import org.testng.ITestResult;
import org.testng.annotations.AfterClass;
import org.testng.annotations.AfterSuite;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.BeforeSuite;
import org.testng.annotations.Listeners;

/**
 * Basic Citrus TestNG support base class with Spring support automatically handles test case runner creation. Also provides method parameter resolution
 * and resource injection. Users can just extend this class and make use of the action runner methods provided in {@link org.citrusframework.TestActionRunner}
 * and {@link GherkinTestActionRunner}. Provides Spring test listener support and
 * loads basic Spring application context for Citrus.
 *
 */
@Listeners( { TestNGCitrusSpringMethodInterceptor.class } )
@ContextConfiguration(classes =  {CitrusSpringConfig.class})
public class TestNGCitrusSpringSupport extends AbstractTestNGSpringContextTests
        implements GherkinTestActionRunner {

    /** Citrus instance */
    protected volatile Citrus citrus;

    private final Object citrusLock = new Object();

    /** Test builder delegate */
    private final ThreadLocal<TestCaseRunner> delegate = new ThreadLocal<>();
    private final ThreadLocal<TestCase> testCase = new ThreadLocal<>();

    @Override
    public void run(final IHookCallBack callBack, ITestResult testResult) {
        Method method = testResult.getMethod().getConstructorOrMethod().getMethod();

        if (method == null) {
            super.run(callBack, testResult);
            return;
        }

        List<TestLoader> methodTestLoaders = TestNGHelper.createMethodTestLoaders(method, this::createTestLoader);
        if (method.getAnnotation(CitrusTest.class) != null ||
                method.getAnnotation(CitrusTestSource.class) != null) {
            try {
                run(testResult, method, methodTestLoaders, testResult.getMethod().getCurrentInvocationCount());
                testResult.setStatus(ITestResult.SUCCESS);
            } catch (Exception e) {
                testResult.setThrowable(e);
                testResult.setStatus(ITestResult.FAILURE);
            }

            super.run(new TestNGHelper.FakeExecutionCallBack(callBack.getParameters()), testResult);

            if (testResult.getThrowable() != null) {
                if (testResult.getThrowable() instanceof RuntimeException runtimeException) {
                    throw runtimeException;
                } else {
                    throw new CitrusRuntimeException(testResult.getThrowable());
                }
            }
        } else {
            super.run(callBack, testResult);
        }
    }

    /**
     * Run method prepares and executes test case.
     * @param testResult
     * @param method
     * @param methodTestLoaders
     * @param invocationCount
     */
    protected void run(ITestResult testResult, Method method, List<TestLoader> methodTestLoaders, int invocationCount) {
        Citrus currentCitrus = getOrInitializeCitrus(testResult);

        try {
            TestContext ctx = prepareTestContext(currentCitrus.getCitrusContext().createTestContext());

            TestCaseRunner runner = TestNGHelper.createTestCaseRunner(this, method, ctx);
            runner.groups(testResult.getMethod().getGroups());
            testResult.setAttribute(TestNGHelper.BUILDER_ATTRIBUTE, runner);

            delegate.set(runner);

            CitrusAnnotations.injectAll(this, currentCitrus, ctx);

            TestLoader testLoader;
            if (method.getAnnotation(CitrusTestSource.class) != null && !methodTestLoaders.isEmpty()) {
                testLoader = methodTestLoaders.get(invocationCount % methodTestLoaders.size());
            } else {
                testLoader = new DefaultTestLoader();
            }

            CitrusAnnotations.injectAll(testLoader, currentCitrus, ctx);
            CitrusAnnotations.injectTestRunner(testLoader, runner);
            testLoader.configureTestCase(t -> {
                if (t instanceof TestGroupAware testGroupAware) {
                    testGroupAware.setGroups(testResult.getMethod().getGroups());
                }
            });
            testLoader.configureTestCase(testCase::set);

            TestNGHelper.invokeTestMethod(this, testResult, method, testLoader, ctx, invocationCount);
        } finally {
            testResult.removeAttribute(TestNGHelper.BUILDER_ATTRIBUTE);
            delegate.remove();
            testCase.remove();
        }
    }

    private Citrus getOrInitializeCitrus(ITestResult testResult) {
        Citrus current = citrus;
        if (current != null) {
            return current;
        }

        synchronized (citrusLock) {
            if (citrus == null) {
                var suite = TestNGSuiteState.resolveSuite(testResult);
                Citrus resolved = TestNGSuiteState.resolveCitrus(suite, applicationContext,
                        () -> Citrus.newInstance(new CitrusSpringContextProvider(applicationContext)));
                TestNGSuiteState.ensureBeforeSuite(suite, resolved);
                CitrusAnnotations.injectCitrusFramework(this, resolved);
                citrus = resolved;
            }
            return citrus;
        }
    }

    @BeforeClass(alwaysRun = true)
    public final void before() {
        // TODO
        // We need to consider the possibility, that one test has meanwhile modified the current citrus instance,
        // as there can be plenty of tests running between @BeforeSuite and the execution of an actual subclass of
        // this support. The citrus instance may even have a mocked context.
        Citrus currentCitrus = getOrInitializeCitrus(null);

        before(currentCitrus.getCitrusContext());
    }

    /**
     * Subclasses may add before test actions on the provided context.
     * @param context the Citrus context.
     */
    protected void before(CitrusContext context) {
    }

    @AfterClass(alwaysRun = true)
    public final void after() {
        Citrus currentCitrus = citrus;
        if (currentCitrus != null) {
            after(currentCitrus.getCitrusContext());
        }
    }

    /**
     * Subclasses may add after test actions on the provided context.
     * @param context the Citrus context.
     */
    protected void after(CitrusContext context) {
    }

    @BeforeSuite(alwaysRun = true)
    public final void beforeSuite() {
        try {
            springTestContextPrepareTestInstance();
        } catch (Exception e) {
            throw new CitrusRuntimeException("Failed to initialize Spring test context", e);
        }
        ObjectHelper.assertNotNull(applicationContext, "Missing proper application context in before suite initialization");

        var suite = TestNGSuiteState.resolveSuite(null);
        Citrus resolved = TestNGSuiteState.resolveCitrus(suite, applicationContext,
                () -> Citrus.newInstance(new CitrusSpringContextProvider(applicationContext)));
        CitrusAnnotations.injectCitrusFramework(this, resolved);
        citrus = resolved;
        beforeSuite(resolved.getCitrusContext());
        TestNGSuiteState.beforeSuite(suite, resolved,
                TestNGSuiteState.resolveSuiteName(null),
                TestNGSuiteState.resolveTestGroups(null));
    }

    /**
     * Subclasses may add before suite actions on the provided context.
     * @param context the Citrus context.
     */
    protected void beforeSuite(CitrusContext context) {
    }

    @AfterSuite(alwaysRun = true)
    public final void afterSuite() {
        Citrus currentCitrus = citrus;
        if (currentCitrus != null) {
            afterSuite(currentCitrus.getCitrusContext());
            TestNGSuiteState.afterSuite(TestNGSuiteState.resolveSuite(null), currentCitrus,
                    TestNGSuiteState.resolveSuiteName(null),
                    TestNGSuiteState.resolveTestGroups(null));
        }
    }

    /**
     * Subclasses may add after suite actions on the provided context.
     * @param context the Citrus context.
     */
    protected void afterSuite(CitrusContext context) {
    }

    /**
     * Prepares the test context.
     *
     * Provides a hook for test context modifications before the test gets executed.
     *
     * @param testContext the test context.
     * @return the (prepared) test context.
     */
    protected TestContext prepareTestContext(final TestContext testContext) {
        return testContext;
    }

    /**
     * Creates new test loader which has TestNG test annotations set for test execution. Only
     * suitable for tests that get created at runtime through factory method. Subclasses
     * may overwrite this in order to provide custom test loader with custom test annotations set.
     * @param testName
     * @param packageName
     * @return
     */
    protected TestLoader createTestLoader(String testName, String packageName, String type) {
        TestLoader testLoader = TestLoader.lookup(type)
                .orElseThrow(() -> new CitrusRuntimeException(String.format("Missing test loader for type '%s'", type)));

        testLoader.setTestClass(getClass());
        testLoader.setTestName(testName);
        testLoader.setPackageName(packageName);

        CitrusAnnotations.injectCitrusContext(testLoader, Optional.ofNullable(citrus)
                .map(Citrus::getCitrusContext)
                .orElseGet(() -> CitrusSpringContext.create(applicationContext)));
        return testLoader;
    }

    /**
     * Constructs the test case to execute.
     * @return
     */
    protected TestCase getTestCase() {
        TestCase currentTestCase = testCase.get();
        if (currentTestCase != null) {
            return currentTestCase;
        }

        TestCaseRunner currentDelegate = delegate.get();
        if (currentDelegate != null) {
            return currentDelegate.getTestCase();
        }

        return null;
    }

    @Override
    public TestActions actions() {
        return new DefaultTestActions();
    }

    @Override
    public TestActionContainers containers() {
        return new DefaultTestActions();
    }

    public Validations validation() {
        return new DefaultValidations();
    }

    public VariableExtractors extractor() {
        return new DefaultVariableExtractors();
    }

    @Override
    public Processors processor() {
        return new DefaultMessageProcessors();
    }

    @Override
    public PayloadBuilders buildPayload() {
        return new DefaultPayloadBuilders();
    }

    @Override
    public <T extends TestAction> TestActionRunner run(TestActionBuilder<T> builder) {
        return delegate.get().run(builder);
    }

    @Override
    public <T extends TestAction> TestActionBuilder<T> applyBehavior(TestBehavior behavior) {
        return delegate.get().applyBehavior(behavior);
    }

    public <T> T variable(String name, T value) {
        return delegate.get().variable(name, value);
    }

    public void name(String name) {
        delegate.get().name(name);
    }

    public void description(String description) {
        delegate.get().description(description);
    }

    public void author(String author) {
        delegate.get().author(author);
    }

    public void status(TestCaseMetaInfo.Status status) {
        delegate.get().status(status);
    }

    public void creationDate(Date date) {
        delegate.get().creationDate(date);
    }
}
