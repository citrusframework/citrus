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

package org.citrusframework.testng;

import java.lang.reflect.Method;
import java.util.Date;
import java.util.List;

import org.citrusframework.Citrus;
import org.citrusframework.CitrusContext;
import org.citrusframework.dsl.DefaultTestActions;
import org.citrusframework.GherkinTestActionRunner;
import org.citrusframework.TestAction;
import org.citrusframework.TestActionBuilder;
import org.citrusframework.TestActionContainers;
import org.citrusframework.TestActionRunner;
import org.citrusframework.TestActions;
import org.citrusframework.TestBehavior;
import org.citrusframework.TestCaseMetaInfo;
import org.citrusframework.TestCaseRunner;
import org.citrusframework.TestGroupAware;
import org.citrusframework.base.annotations.CitrusAnnotations;
import org.citrusframework.annotations.CitrusTest;
import org.citrusframework.annotations.CitrusTestSource;
import org.citrusframework.common.DefaultTestLoader;
import org.citrusframework.api.common.TestLoader;
import org.citrusframework.context.TestContext;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.message.DefaultMessageProcessors;
import org.citrusframework.message.DefaultPayloadBuilders;
import org.citrusframework.message.PayloadBuilders;
import org.citrusframework.message.Processors;
import org.citrusframework.validation.DefaultValidations;
import org.citrusframework.validation.Validations;
import org.citrusframework.variable.DefaultVariableExtractors;
import org.citrusframework.variable.VariableExtractors;
import org.testng.IHookCallBack;
import org.testng.IHookable;
import org.testng.ITestResult;
import org.testng.annotations.AfterClass;
import org.testng.annotations.AfterSuite;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.BeforeSuite;
import org.testng.annotations.Listeners;

/**
 * Basic Citrus TestNG support base class automatically handles test case runner creation. Also provides method parameter resolution
 * and resource injection. Users can just extend this class and make use of the action runner methods provided in {@link org.citrusframework.TestActionRunner}
 * and {@link GherkinTestActionRunner}.
 *
 */
@Listeners( { TestNGCitrusMethodInterceptor.class } )
public class TestNGCitrusSupport implements IHookable, GherkinTestActionRunner {

    /** Citrus instance */
    protected volatile Citrus citrus;

    private final Object citrusLock = new Object();

    /** Test builder delegate */
    private final ThreadLocal<TestCaseRunner> delegate = new ThreadLocal<>();

    @Override
    public void run(final IHookCallBack callBack, ITestResult testResult) {
        Method method = testResult.getMethod().getConstructorOrMethod().getMethod();

        if (method == null) {
            callBack.runTestMethod(testResult);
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

            if (testResult.getThrowable() != null) {
                if (testResult.getThrowable() instanceof RuntimeException) {
                    throw (RuntimeException) testResult.getThrowable();
                } else {
                    throw new CitrusRuntimeException(testResult.getThrowable());
                }
            }
        } else {
            callBack.runTestMethod(testResult);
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
        try {
            Citrus currentCitrus = getOrInitializeCitrus(testResult, false);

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
                testLoader = createTestLoader();
            }

            CitrusAnnotations.injectAll(testLoader, currentCitrus, ctx);
            CitrusAnnotations.injectTestRunner(testLoader, runner);
            testLoader.configureTestCase(t -> {
                if (t instanceof TestGroupAware) {
                    ((TestGroupAware) t).setGroups(testResult.getMethod().getGroups());
                }
            });
            TestNGHelper.invokeTestMethod(this, testResult, method, testLoader, ctx, invocationCount);
        } finally {
            testResult.removeAttribute(TestNGHelper.BUILDER_ATTRIBUTE);
            delegate.remove();
        }
    }

    private Citrus getOrInitializeCitrus(ITestResult testResult, boolean injectFramework) {
        Citrus current = citrus;
        if (current != null) {
            return current;
        }

        synchronized (citrusLock) {
            if (citrus == null) {
                var suite = TestNGSuiteState.resolveSuite(testResult);
                Citrus resolved = TestNGSuiteState.resolveCitrus(suite, null, Citrus::newInstance);
                TestNGSuiteState.ensureBeforeSuite(suite, resolved);
                if (injectFramework) {
                    CitrusAnnotations.injectCitrusFramework(this, resolved);
                }
                citrus = resolved;
            }
            return citrus;
        }
    }

    @BeforeClass(alwaysRun = true)
    public final void before() {
        Citrus currentCitrus = getOrInitializeCitrus(null, true);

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
        var suite = TestNGSuiteState.resolveSuite(null);
        Citrus resolved = TestNGSuiteState.resolveCitrus(suite, null, Citrus::newInstance);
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

        return testLoader;
    }

    /**
     * Create default test loader.
     * Subclasses may overwrite in order to provide custom loaders.
     * @return
     */
    protected TestLoader createTestLoader() {
        return new DefaultTestLoader();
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
