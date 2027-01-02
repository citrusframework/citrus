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

import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.citrusframework.TestCase;
import org.citrusframework.annotations.CitrusTest;
import org.citrusframework.base.report.TestFlowReportLocation;
import org.citrusframework.context.TestContext;
import org.citrusframework.report.AbstractTestListener;
import org.testng.IRetryAnalyzer;
import org.testng.ITestResult;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import static org.citrusframework.actions.FailAction.Builder.fail;

/**
 * Samples used by {@link FlowReportPerInvocationTest}. All tests fail on purpose.
 */
final class FlowReportPerInvocationSamples {

    /** The report path that each failed test run has printed, by the message of its failure */
    static final Map<String, String> PRINTED = new ConcurrentHashMap<>();

    private static final AbstractTestListener RECORDER = new AbstractTestListener() {
        @Override
        public void onTestFailure(TestCase test, Throwable cause) {
            Arrays.stream(cause.getSuppressed())
                    .map(Throwable::getMessage)
                    .filter(message -> message.startsWith(TestFlowReportLocation.MESSAGE_PREFIX))
                    .forEach(message -> PRINTED.put(cause.getMessage(), message.substring(TestFlowReportLocation.MESSAGE_PREFIX.length())));
        }
    };

    private FlowReportPerInvocationSamples() {
    }

    public abstract static class Sample extends TestNGCitrusSupport {
        @Override
        protected TestContext prepareTestContext(TestContext testContext) {
            if (!testContext.getTestListeners().getTestListeners().contains(RECORDER)) {
                testContext.getTestListeners().addTestListener(RECORDER);
            }
            return testContext;
        }
    }

    public static class RowsSample extends Sample {
        @DataProvider
        public Object[][] values() {
            return new Object[][] {{"first"}, {"second"}, {"third"}};
        }

        @Test(dataProvider = "values")
        @CitrusTest
        public void rows(String value) {
            run(fail("row " + value));
        }
    }

    public static class RetrySample extends Sample {
        private int attempts;

        @Test(retryAnalyzer = RetryOnce.class)
        @CitrusTest
        public void flaky() {
            run(fail("attempt " + ++attempts));
        }
    }

    public static class RetryOnce implements IRetryAnalyzer {
        private boolean retried;

        @Override
        public boolean retry(ITestResult result) {
            boolean retry = !retried;
            retried = true;
            return retry;
        }
    }
}
