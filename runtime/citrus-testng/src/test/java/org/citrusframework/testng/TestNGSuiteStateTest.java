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

import org.testng.SuiteRunner;
import org.testng.internal.Configuration;
import org.testng.xml.XmlSuite;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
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
import org.testng.ISuite;
import org.testng.ITestNGMethod;
import org.testng.Assert;
import org.testng.annotations.Test;

public class TestNGSuiteStateTest {

    @Test
    public void shouldAggregatePassedAndFailedResultsAndClearSecondary() {
        ISuite suite = stubSuite("unit-suite");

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

        Citrus resolvedA = TestNGSuiteState.resolveCitrus(suite, scopeA, () -> primary);
        Assert.assertSame(resolvedA, primary);
        TestNGSuiteState.beforeSuite(suite, resolvedA, "unit-suite", new String[0]);

        Citrus resolvedB = TestNGSuiteState.resolveCitrus(suite, scopeB, () -> secondary);
        Assert.assertSame(resolvedB, secondary);
        Assert.assertSame(TestNGSuiteState.resolveCitrus(suite, scopeB, () -> {
            throw new AssertionError("Should reuse cached Citrus for same scope key");
        }), secondary);
        TestNGSuiteState.ensureBeforeSuite(suite, resolvedB);
        TestNGSuiteState.ensureBeforeSuite(suite, resolvedB);

        primaryCtx.getTestResults().addResult(TestResult.success("FirstTest.one", "FirstTest"));
        secondaryCtx.getTestResults().addResult(TestResult.failed("SecondTest.two", "SecondTest", new RuntimeException("boom")));

        TestNGSuiteState.afterSuite(suite, resolvedA, "unit-suite", new String[0]);

        Assert.assertEquals(primaryReports.get(), 1);
        Assert.assertEquals(secondaryReports.get(), 0);
        Assert.assertEquals(secondaryBefore.get(), 1);
        Assert.assertEquals(secondaryAfter.get(), 1);
        Assert.assertEquals(reported.size(), 2);
        Assert.assertEquals(reported.stream().filter(TestResult::isSuccess).count(), 1);
        Assert.assertEquals(reported.stream().filter(TestResult::isFailed).count(), 1);
        Assert.assertTrue(secondaryCtx.getTestResults().asList().isEmpty(),
                "Secondary test results should be cleared after merge");
    }

    @Test
    public void shouldFailAndCleanUpWhenSecondaryAfterSuiteThrows() {
        ISuite suite = stubSuite("failing-suite");

        Citrus primary = Citrus.newInstance(CitrusContext::create);
        CitrusContext secondaryCtx = CitrusContext.create();
        AfterSuite failingAfterSuite = new SequenceAfterSuite.Builder()
                .actions(context -> {
                    throw new IllegalStateException("secondary teardown error");
                })
                .build();
        secondaryCtx.getAfterSuite().add(failingAfterSuite);
        Citrus secondary = Citrus.newInstance(() -> secondaryCtx);

        TestNGSuiteState.resolveCitrus(suite, new Object(), () -> primary);
        TestNGSuiteState.beforeSuite(suite, primary, "failing-suite", new String[0]);
        TestNGSuiteState.resolveCitrus(suite, new Object(), () -> secondary);
        TestNGSuiteState.ensureBeforeSuite(suite, secondary);

        Assert.assertThrows(AssertionError.class,
                () -> TestNGSuiteState.afterSuite(suite, primary, "failing-suite", new String[0]));

        // Suite entry must have been removed in finally block so reusing the suite starts fresh
        AtomicInteger freshBefore = new AtomicInteger();
        CitrusContext freshCtx = CitrusContext.create();
        freshCtx.getBeforeSuite().add(countingBeforeSuite(freshBefore));
        Citrus fresh = Citrus.newInstance(() -> freshCtx);
        TestNGSuiteState.beforeSuite(suite, fresh, "failing-suite", new String[0]);
        TestNGSuiteState.afterSuite(suite, fresh, "failing-suite", new String[0]);
        Assert.assertEquals(freshBefore.get(), 1);
    }

    @Test
    public void shouldDelegateDirectlyWhenSuiteIsNull() {
        AtomicInteger beforeCount = new AtomicInteger();
        AtomicInteger afterCount = new AtomicInteger();

        CitrusContext ctx = CitrusContext.create();
        ctx.getBeforeSuite().add(countingBeforeSuite(beforeCount));
        ctx.getAfterSuite().add(countingAfterSuite(afterCount));
        Citrus citrus = Citrus.newInstance(() -> ctx);

        Citrus resolved = TestNGSuiteState.resolveCitrus(null, new Object(), () -> citrus);
        Assert.assertSame(resolved, citrus);

        TestNGSuiteState.beforeSuite(null, citrus, "direct", new String[0]);
        TestNGSuiteState.ensureBeforeSuite(null, citrus);
        TestNGSuiteState.afterSuite(null, citrus, "direct", new String[0]);

        Assert.assertEquals(beforeCount.get(), 1);
        Assert.assertEquals(afterCount.get(), 1);
    }

    @Test
    public void shouldNotBlockDistinctScopeKeysDuringConcurrentResolveCitrus() throws Exception {
        ISuite suite = stubSuite("concurrent-resolve-suite");
        CountDownLatch supplierAEntered = new CountDownLatch(1);
        CountDownLatch supplierBEntered = new CountDownLatch(1);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Citrus> futureA = pool.submit(() -> TestNGSuiteState.resolveCitrus(suite, new Object(), () -> {
                supplierAEntered.countDown();
                try {
                    if (!supplierBEntered.await(2, TimeUnit.SECONDS)) {
                        throw new AssertionError("Concurrent resolveCitrus for distinct scope keys blocked each other");
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new AssertionError(e);
                }
                return Citrus.newInstance(CitrusContext::create);
            }));

            Assert.assertTrue(supplierAEntered.await(2, TimeUnit.SECONDS), "Supplier A should have entered");

            Future<Citrus> futureB = pool.submit(() -> TestNGSuiteState.resolveCitrus(suite, new Object(), () -> {
                supplierBEntered.countDown();
                return Citrus.newInstance(CitrusContext::create);
            }));

            Citrus citrusA = futureA.get(5, TimeUnit.SECONDS);
            Citrus citrusB = futureB.get(5, TimeUnit.SECONDS);
            Assert.assertNotNull(citrusA);
            Assert.assertNotNull(citrusB);
            Assert.assertNotSame(citrusA, citrusB);

            TestNGSuiteState.beforeSuite(suite, citrusA, "concurrent-resolve-suite", new String[0]);
            TestNGSuiteState.ensureBeforeSuite(suite, citrusB);
            TestNGSuiteState.afterSuite(suite, citrusA, "concurrent-resolve-suite", new String[0]);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    public void shouldInitializeSameScopeKeyAndBeforeSuiteOnceUnderConcurrentContention() throws Exception {
        ISuite suite = stubSuite("shared-scope-contention-suite");
        Citrus primary = Citrus.newInstance(CitrusContext::create);
        TestNGSuiteState.resolveCitrus(suite, new Object(), () -> primary);
        TestNGSuiteState.beforeSuite(suite, primary, "shared-scope-contention-suite", new String[0]);

        Object sharedScope = new Object();
        AtomicInteger supplierCalls = new AtomicInteger();
        AtomicInteger beforeSuiteCalls = new AtomicInteger();
        AtomicBoolean beforeSuiteCompleted = new AtomicBoolean();

        int threads = 8;
        CyclicBarrier startBarrier = new CyclicBarrier(threads);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            List<Future<Citrus>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                futures.add(pool.submit(() -> {
                    startBarrier.await(5, TimeUnit.SECONDS);
                    Citrus resolved = TestNGSuiteState.resolveCitrus(suite, sharedScope, () -> {
                        supplierCalls.incrementAndGet();
                        CitrusContext ctx = CitrusContext.create();
                        ctx.getBeforeSuite().add(new SequenceBeforeSuite.Builder()
                                .actions((TestContext context) -> {
                                    beforeSuiteCalls.incrementAndGet();
                                    try {
                                        Thread.sleep(50);
                                    } catch (InterruptedException e) {
                                        Thread.currentThread().interrupt();
                                    }
                                    beforeSuiteCompleted.set(true);
                                })
                                .build());
                        return Citrus.newInstance(() -> ctx);
                    });
                    TestNGSuiteState.ensureBeforeSuite(suite, resolved);
                    Assert.assertTrue(beforeSuiteCompleted.get(),
                            "ensureBeforeSuite must not return before beforeSuite completes");
                    return resolved;
                }));
            }

            Citrus first = futures.get(0).get(10, TimeUnit.SECONDS);
            for (Future<Citrus> future : futures) {
                Assert.assertSame(future.get(10, TimeUnit.SECONDS), first);
            }

            Assert.assertEquals(supplierCalls.get(), 1, "Supplier must execute once per scope key");
            Assert.assertEquals(beforeSuiteCalls.get(), 1, "BeforeSuite must execute once per context");
        } finally {
            pool.shutdownNow();
            TestNGSuiteState.afterSuite(suite, primary, "shared-scope-contention-suite", new String[0]);
        }
    }

    @Test
    public void shouldIsolateConcurrentSuites() throws Exception {
        ISuite suite1 = stubSuite("suite-one");
        ISuite suite2 = stubSuite("suite-two");

        List<TestResult> results1 = Collections.synchronizedList(new ArrayList<>());
        List<TestResult> results2 = Collections.synchronizedList(new ArrayList<>());
        AtomicInteger reports1 = new AtomicInteger();
        AtomicInteger reports2 = new AtomicInteger();

        CyclicBarrier barrier = new CyclicBarrier(2);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<?> f1 = pool.submit(() -> {
                CitrusContext pCtx = CitrusContext.create();
                pCtx.addTestReporter(new CapturingReporter(reports1, results1));
                Citrus p = Citrus.newInstance(() -> pCtx);
                CitrusContext sCtx = CitrusContext.create();
                Citrus s = Citrus.newInstance(() -> sCtx);

                TestNGSuiteState.resolveCitrus(suite1, new Object(), () -> p);
                TestNGSuiteState.beforeSuite(suite1, p, "suite-one", new String[0]);
                TestNGSuiteState.resolveCitrus(suite1, new Object(), () -> s);
                TestNGSuiteState.ensureBeforeSuite(suite1, s);
                barrier.await(5, TimeUnit.SECONDS);

                pCtx.getTestResults().addResult(TestResult.success("S1.a", "S1"));
                sCtx.getTestResults().addResult(TestResult.success("S1.b", "S1"));
                barrier.await(5, TimeUnit.SECONDS);

                TestNGSuiteState.afterSuite(suite1, p, "suite-one", new String[0]);
                return null;
            });

            Future<?> f2 = pool.submit(() -> {
                CitrusContext pCtx = CitrusContext.create();
                pCtx.addTestReporter(new CapturingReporter(reports2, results2));
                Citrus p = Citrus.newInstance(() -> pCtx);
                CitrusContext sCtx = CitrusContext.create();
                Citrus s = Citrus.newInstance(() -> sCtx);

                TestNGSuiteState.resolveCitrus(suite2, new Object(), () -> p);
                TestNGSuiteState.beforeSuite(suite2, p, "suite-two", new String[0]);
                TestNGSuiteState.resolveCitrus(suite2, new Object(), () -> s);
                TestNGSuiteState.ensureBeforeSuite(suite2, s);
                barrier.await(5, TimeUnit.SECONDS);

                pCtx.getTestResults().addResult(TestResult.success("S2.a", "S2"));
                sCtx.getTestResults().addResult(TestResult.success("S2.b", "S2"));
                barrier.await(5, TimeUnit.SECONDS);

                TestNGSuiteState.afterSuite(suite2, p, "suite-two", new String[0]);
                return null;
            });

            f1.get(10, TimeUnit.SECONDS);
            f2.get(10, TimeUnit.SECONDS);

            Assert.assertEquals(reports1.get(), 1);
            Assert.assertEquals(reports2.get(), 1);
            Assert.assertEquals(Set.copyOf(results1.stream().map(TestResult::getTestName).toList()), Set.of("S1.a", "S1.b"));
            Assert.assertEquals(Set.copyOf(results2.stream().map(TestResult::getTestName).toList()), Set.of("S2.a", "S2.b"));
        } finally {
            pool.shutdownNow();
        }
    }

    private static ISuite stubSuite(String name) {
        XmlSuite xmlSuite = new XmlSuite();
        xmlSuite.setName(name);
        return new SuiteRunner(new Configuration(), xmlSuite, null, null, Comparator.comparing(ITestNGMethod::getMethodName));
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
