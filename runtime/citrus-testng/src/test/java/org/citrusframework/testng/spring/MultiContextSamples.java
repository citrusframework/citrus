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

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

import org.citrusframework.TestResult;
import org.citrusframework.annotations.CitrusTest;
import org.citrusframework.api.container.AfterSuite;
import org.citrusframework.api.container.BeforeSuite;
import org.citrusframework.container.SequenceAfterSuite;
import org.citrusframework.container.SequenceBeforeSuite;
import org.citrusframework.context.TestContext;
import org.citrusframework.report.TestReporter;
import org.citrusframework.spring.config.CitrusSpringConfig;
import org.citrusframework.testng.TestNGCitrusSupport;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.context.ContextConfiguration;
import org.testng.annotations.Test;

import static org.citrusframework.actions.EchoAction.Builder.echo;
import static org.citrusframework.actions.FailAction.Builder.fail;

public final class MultiContextSamples {

    static final List<List<String>> REPORTED_SUMMARIES = new CopyOnWriteArrayList<>();
    static final List<String> REPORTED_RESULTS = new CopyOnWriteArrayList<>();
    static final List<String> BEFORE_SUITE_EVENTS = new CopyOnWriteArrayList<>();
    static final List<String> AFTER_SUITE_EVENTS = new CopyOnWriteArrayList<>();
    static final AtomicInteger REPORT_CALLS = new AtomicInteger();
    static volatile CountDownLatch PARALLEL_METHODS_BARRIER = new CountDownLatch(2);
    static volatile CountDownLatch PLAIN_PARALLEL_METHODS_BARRIER = new CountDownLatch(2);

    private MultiContextSamples() {
    }

    static void reset() {
        REPORTED_SUMMARIES.clear();
        REPORTED_RESULTS.clear();
        BEFORE_SUITE_EVENTS.clear();
        AFTER_SUITE_EVENTS.clear();
        REPORT_CALLS.set(0);
        PARALLEL_METHODS_BARRIER = new CountDownLatch(2);
        PLAIN_PARALLEL_METHODS_BARRIER = new CountDownLatch(2);
    }

    private static TestReporter capturingReporter() {
        return testResults -> {
            REPORT_CALLS.incrementAndGet();
            List<String> names = testResults.asList().stream()
                    .map(TestResult::getTestName)
                    .collect(Collectors.toCollection(ArrayList::new));
            REPORTED_SUMMARIES.add(names);
            testResults.asList().forEach(result -> REPORTED_RESULTS.add(
                    result.getTestName() + "|" + (result.isSuccess() ? "SUCCESS" : result.isFailed() ? "FAILURE" : "SKIP")));
        };
    }

    private static BeforeSuite trackingBeforeSuite(String label) {
        return new SequenceBeforeSuite.Builder()
                .actions((TestContext context) -> BEFORE_SUITE_EVENTS.add(label))
                .build();
    }

    private static AfterSuite trackingAfterSuite(String label) {
        return new SequenceAfterSuite.Builder()
                .actions((TestContext context) -> AFTER_SUITE_EVENTS.add(label))
                .build();
    }

    @Configuration
    public static class ConfigA {
        @Bean
        public TestReporter capturingReporterA() {
            return capturingReporter();
        }

        @Bean
        public BeforeSuite beforeSuiteA() {
            return trackingBeforeSuite("configA");
        }

        @Bean
        public AfterSuite afterSuiteA() {
            return trackingAfterSuite("configA");
        }
    }

    @Configuration
    public static class ConfigB {
        @Bean
        public TestReporter capturingReporterB() {
            return capturingReporter();
        }

        @Bean
        public BeforeSuite beforeSuiteB() {
            return trackingBeforeSuite("configB");
        }

        @Bean
        public AfterSuite afterSuiteB() {
            return trackingAfterSuite("configB");
        }
    }

    @ContextConfiguration(classes = {CitrusSpringConfig.class, ConfigA.class})
    public static class FirstSpringSample extends TestNGCitrusSpringSupport {
        @Test
        @CitrusTest
        public void firstTest() {
            run(echo("first"));
        }
    }

    @ContextConfiguration(classes = {CitrusSpringConfig.class, ConfigB.class})
    public static class SecondSpringSample extends TestNGCitrusSpringSupport {
        @Test
        @CitrusTest
        public void secondTest() {
            run(echo("second"));
        }
    }

    @ContextConfiguration(classes = {CitrusSpringConfig.class, ConfigB.class})
    public static class FailingSpringSample extends TestNGCitrusSpringSupport {
        @Test
        @CitrusTest
        public void failingTest() {
            run(echo("before failure"));
            run(fail("intentional failure from secondary context"));
        }
    }

    @ContextConfiguration(classes = {CitrusSpringConfig.class, ConfigA.class})
    public static class ThirdSpringSample extends TestNGCitrusSpringSupport {
        @Test
        @CitrusTest
        public void thirdTest() {
            run(echo("third"));
        }
    }

    @ContextConfiguration(classes = {CitrusSpringConfig.class, ConfigB.class})
    public static class FourthSpringSample extends TestNGCitrusSpringSupport {
        @Test
        @CitrusTest
        public void fourthTest() {
            run(echo("fourth"));
        }
    }

    @ContextConfiguration(classes = {CitrusSpringConfig.class, ConfigA.class})
    public static class ParallelMethodsSpringSample extends TestNGCitrusSpringSupport {
        @Test
        @CitrusTest
        public void methodOne() throws InterruptedException {
            PARALLEL_METHODS_BARRIER.countDown();
            if (!PARALLEL_METHODS_BARRIER.await(5, TimeUnit.SECONDS)) {
                throw new AssertionError("Expected parallel methods to overlap");
            }
            run(echo("methodOne"));
            org.testng.Assert.assertEquals(getTestCase().getName(), "ParallelMethodsSpringSample.methodOne");
        }

        @Test
        @CitrusTest
        public void methodTwo() throws InterruptedException {
            PARALLEL_METHODS_BARRIER.countDown();
            if (!PARALLEL_METHODS_BARRIER.await(5, TimeUnit.SECONDS)) {
                throw new AssertionError("Expected parallel methods to overlap");
            }
            run(echo("methodTwo"));
            org.testng.Assert.assertEquals(getTestCase().getName(), "ParallelMethodsSpringSample.methodTwo");
        }
    }

    public static class PlainSupportSample extends TestNGCitrusSupport {
        @Override
        protected void before(org.citrusframework.CitrusContext context) {
            context.addTestReporter(capturingReporter());
        }

        @Test
        @CitrusTest
        public void plainTest() {
            run(echo("plain"));
        }
    }

    public static class ParallelMethodsPlainSample extends TestNGCitrusSupport {
        @Override
        protected void before(org.citrusframework.CitrusContext context) {
            context.addTestReporter(capturingReporter());
        }

        @Test
        @CitrusTest
        public void plainMethodOne() throws InterruptedException {
            PLAIN_PARALLEL_METHODS_BARRIER.countDown();
            if (!PLAIN_PARALLEL_METHODS_BARRIER.await(5, TimeUnit.SECONDS)) {
                throw new AssertionError("Expected parallel plain methods to overlap");
            }
            variable("who", "one");
            run(echo("${who}"));
        }

        @Test
        @CitrusTest
        public void plainMethodTwo() throws InterruptedException {
            PLAIN_PARALLEL_METHODS_BARRIER.countDown();
            if (!PLAIN_PARALLEL_METHODS_BARRIER.await(5, TimeUnit.SECONDS)) {
                throw new AssertionError("Expected parallel plain methods to overlap");
            }
            variable("who", "two");
            run(echo("${who}"));
        }
    }
}
