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

package org.citrusframework.junit;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.citrusframework.Citrus;
import org.citrusframework.CitrusContext;
import org.citrusframework.TestResult;
import org.citrusframework.api.container.AfterSuite;
import org.citrusframework.api.container.BeforeSuite;
import org.citrusframework.container.SequenceAfterSuite;
import org.citrusframework.container.SequenceBeforeSuite;
import org.citrusframework.context.TestContext;
import org.citrusframework.report.TestReporter;
import org.citrusframework.report.TestResults;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class TestSuiteStateTest {

    @Before
    public void setUp() {
        TestSuiteState.afterSuite("cleanup");
    }

    @After
    public void tearDown() {
        TestSuiteState.afterSuite("cleanup");
    }

    @Test
    public void shouldAggregateResultsAndClearSecondary() {
        AtomicInteger primaryReports = new AtomicInteger();
        AtomicInteger secondaryReports = new AtomicInteger();
        AtomicInteger secondaryBefore = new AtomicInteger();
        AtomicInteger secondaryAfter = new AtomicInteger();
        List<TestResult> reported = new ArrayList<>();

        CitrusContext primaryCtx = CitrusContext.create();
        primaryCtx.addTestReporter(new CapturingReporter(primaryReports, reported));
        Citrus primary = Citrus.newInstance(() -> primaryCtx);

        CitrusContext secondaryCtx = CitrusContext.create();
        secondaryCtx.addTestReporter(new CapturingReporter(secondaryReports, new ArrayList<>()));
        secondaryCtx.getBeforeSuite().add(countingBeforeSuite(secondaryBefore));
        secondaryCtx.getAfterSuite().add(countingAfterSuite(secondaryAfter));
        Citrus secondary = Citrus.newInstance(() -> secondaryCtx);

        Object scopeA = new Object();
        Object scopeB = new Object();

        assertSame(primary, TestSuiteState.resolveCitrus(scopeA, () -> primary));
        TestSuiteState.beforeSuite(primary, "junit4-suite");

        assertSame(secondary, TestSuiteState.resolveCitrus(scopeB, () -> secondary));
        assertSame(secondary, TestSuiteState.resolveCitrus(scopeB, () -> {
            throw new AssertionError("Should reuse cached Citrus for scope key");
        }));
        TestSuiteState.beforeSuite(secondary, "junit4-suite");
        TestSuiteState.beforeSuite(secondary, "junit4-suite");

        primaryCtx.getTestResults().addResult(TestResult.success("FirstTest.one", "FirstTest"));
        secondaryCtx.getTestResults().addResult(TestResult.success("SecondTest.two", "SecondTest"));

        TestSuiteState.afterSuite("junit4-suite");
        // Calling afterSuite again (e.g. from shutdown hook) must be a no-op
        TestSuiteState.afterSuite("junit4-suite");

        assertEquals(1, primaryReports.get());
        assertEquals(0, secondaryReports.get());
        assertEquals(1, secondaryBefore.get());
        assertEquals(1, secondaryAfter.get());
        assertEquals(2, reported.size());
        assertTrue(secondaryCtx.getTestResults().asList().isEmpty());
    }

    @Test
    public void shouldFailAndResetStateWhenSecondaryAfterSuiteThrows() {
        Citrus primary = Citrus.newInstance(CitrusContext::create);
        CitrusContext secondaryCtx = CitrusContext.create();
        secondaryCtx.getAfterSuite().add(new SequenceAfterSuite.Builder()
                .actions(context -> {
                    throw new IllegalStateException("teardown error");
                })
                .build());
        Citrus secondary = Citrus.newInstance(() -> secondaryCtx);

        TestSuiteState.resolveCitrus(new Object(), () -> primary);
        TestSuiteState.beforeSuite(primary, "failing-suite");
        TestSuiteState.resolveCitrus(new Object(), () -> secondary);
        TestSuiteState.beforeSuite(secondary, "failing-suite");

        assertThrows(AssertionError.class, () -> TestSuiteState.afterSuite("failing-suite"));

        // State must be clean after failure
        assertTrue(TestSuiteState.shouldExecuteBeforeSuite());
        assertFalse(TestSuiteState.shouldExecuteBeforeSuite());
    }

    private static BeforeSuite countingBeforeSuite(AtomicInteger counter) {
        return new SequenceBeforeSuite.Builder()
                .actions((TestContext context) -> counter.incrementAndGet())
                .build();
    }

    private static AfterSuite countingAfterSuite(AtomicInteger counter) {
        return new SequenceAfterSuite.Builder()
                .actions((TestContext context) -> counter.incrementAndGet())
                .build();
    }

    private static final class CapturingReporter implements TestReporter {
        private final AtomicInteger calls;
        private final List<TestResult> results;

        private CapturingReporter(AtomicInteger calls, List<TestResult> results) {
            this.calls = calls;
            this.results = results;
        }

        @Override
        public void generateReport(TestResults testResults) {
            calls.incrementAndGet();
            results.addAll(testResults.asList());
        }
    }
}
