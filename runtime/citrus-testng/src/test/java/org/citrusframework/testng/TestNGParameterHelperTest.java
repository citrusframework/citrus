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
import java.util.Collections;
import java.util.concurrent.atomic.AtomicInteger;

import org.citrusframework.TestCaseRunner;
import org.citrusframework.TestSource;
import org.citrusframework.annotations.CitrusResource;
import org.citrusframework.api.main.TestRunConfiguration;
import org.citrusframework.context.TestContext;
import org.citrusframework.testng.scan.DataProviderClassSample;
import org.citrusframework.testng.scan.ParallelDataProviderSample;
import org.testng.ISuite;
import org.testng.ISuiteListener;
import org.testng.ITestContext;
import org.testng.ITestResult;
import org.testng.annotations.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.testng.Assert.assertEquals;

public class TestNGParameterHelperTest {

    @Test
    public void shouldResolveParametersFromTestResult() throws NoSuchMethodException {
        TestCaseRunner runner = mock(TestCaseRunner.class);
        TestContext context = mock(TestContext.class);
        ITestContext testContext = mock(ITestContext.class);
        ITestResult testResult = mock(ITestResult.class);
        when(testResult.getParameters()).thenReturn(new Object[] { "Hello", null, null, null });
        when(testResult.getAttribute(TestNGHelper.BUILDER_ATTRIBUTE)).thenReturn(runner);
        when(testResult.getTestContext()).thenReturn(testContext);

        Object[] values = TestNGParameterHelper.resolveParameter(testResult, getSampleMethod(), context);

        assertEquals(values, new Object[] { "Hello", runner, context, testContext });
    }

    @Test
    public void shouldResolveCitrusResourcesWithoutTestParameters() throws NoSuchMethodException {
        TestCaseRunner runner = mock(TestCaseRunner.class);
        TestContext context = mock(TestContext.class);
        ITestContext testContext = mock(ITestContext.class);
        ITestResult testResult = mock(ITestResult.class);
        when(testResult.getParameters()).thenReturn(new Object[0]);
        when(testResult.getAttribute(TestNGHelper.BUILDER_ATTRIBUTE)).thenReturn(runner);
        when(testResult.getTestContext()).thenReturn(testContext);

        Object[] values = TestNGParameterHelper.resolveParameter(testResult, getSampleMethod(), context);

        assertEquals(values, new Object[] { null, runner, context, testContext });
    }

    @Test
    public void shouldResolveParametersOfParallelDataProvider() {
        ParallelDataProviderSample.reset();

        runTestEngine(ParallelDataProviderSample.class, ParallelDataProviderSample.MESSAGES.size());

        assertEquals(ParallelDataProviderSample.RECEIVED_MESSAGES, ParallelDataProviderSample.MESSAGES);
        assertEquals(ParallelDataProviderSample.DATA_PROVIDER_INVOCATIONS.get(), 1);
    }

    @Test
    public void shouldResolveParametersOfDataProviderClass() {
        DataProviderClassSample.RECEIVED_MESSAGES.clear();

        runTestEngine(DataProviderClassSample.class, DataProviderClassSample.MESSAGES.size());

        assertEquals(DataProviderClassSample.RECEIVED_MESSAGES, DataProviderClassSample.MESSAGES);
    }

    private void runTestEngine(Class<?> testClass, int expectedPassed) {
        TestRunConfiguration configuration = new TestRunConfiguration();
        configuration.setTestSources(Collections.singletonList(new TestSource(testClass)));

        AtomicInteger passed = new AtomicInteger();
        AtomicInteger failed = new AtomicInteger();
        TestNGEngine engine = new TestNGEngine(configuration);
        engine.addTestListener(new ISuiteListener() {
            @Override
            public void onFinish(ISuite suite) {
                suite.getResults().values().forEach(result -> {
                    passed.addAndGet(result.getTestContext().getPassedTests().size());
                    failed.addAndGet(result.getTestContext().getFailedTests().size());
                });
            }

            @Override
            public void onStart(ISuite suite) {
            }
        });
        engine.run();

        assertEquals(failed.get(), 0);
        assertEquals(passed.get(), expectedPassed);
    }

    private Method getSampleMethod() throws NoSuchMethodException {
        return getClass().getDeclaredMethod("sample", String.class, TestCaseRunner.class, TestContext.class, ITestContext.class);
    }

    @SuppressWarnings("unused")
    private void sample(String message, @CitrusResource TestCaseRunner runner, @CitrusResource TestContext context, ITestContext testContext) {
    }
}
