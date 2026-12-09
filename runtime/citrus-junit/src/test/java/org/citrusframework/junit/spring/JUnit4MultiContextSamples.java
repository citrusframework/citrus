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

package org.citrusframework.junit.spring;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import org.citrusframework.TestResult;
import org.citrusframework.annotations.CitrusTest;
import org.citrusframework.api.container.AfterSuite;
import org.citrusframework.api.container.BeforeSuite;
import org.citrusframework.container.SequenceAfterSuite;
import org.citrusframework.container.SequenceBeforeSuite;
import org.citrusframework.context.TestContext;
import org.citrusframework.report.TestReporter;
import org.citrusframework.report.TestResults;
import org.citrusframework.spring.config.CitrusSpringConfig;
import org.junit.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.context.ContextConfiguration;

import static org.citrusframework.actions.EchoAction.Builder.echo;
import static org.citrusframework.actions.FailAction.Builder.fail;

/**
 * Sample JUnit 4 test classes using distinct Spring application contexts, invoked programmatically
 * by {@link JUnit4MultipleSpringContextsTest}.
 */
public final class JUnit4MultiContextSamples {

    static final AtomicInteger REPORT_CALLS = new AtomicInteger();
    static final List<TestResult> REPORTED_RESULTS = new CopyOnWriteArrayList<>();
    static final AtomicInteger BEFORE_SUITE_A = new AtomicInteger();
    static final AtomicInteger BEFORE_SUITE_B = new AtomicInteger();
    static final AtomicInteger AFTER_SUITE_A = new AtomicInteger();
    static final AtomicInteger AFTER_SUITE_B = new AtomicInteger();

    private JUnit4MultiContextSamples() {
        // helper holder
    }

    static void reset() {
        REPORT_CALLS.set(0);
        REPORTED_RESULTS.clear();
        BEFORE_SUITE_A.set(0);
        BEFORE_SUITE_B.set(0);
        AFTER_SUITE_A.set(0);
        AFTER_SUITE_B.set(0);
    }

    static TestReporter capturingReporter() {
        return new TestReporter() {
            @Override
            public void generateReport(TestResults testResults) {
                REPORT_CALLS.incrementAndGet();
                REPORTED_RESULTS.addAll(testResults.asList());
            }
        };
    }

    @Configuration
    public static class ConfigA {
        @Bean
        public TestReporter capturingReporterA() {
            return capturingReporter();
        }

        @Bean
        public BeforeSuite beforeSuiteA() {
            return new SequenceBeforeSuite.Builder()
                    .actions((TestContext context) -> BEFORE_SUITE_A.incrementAndGet())
                    .build();
        }

        @Bean
        public AfterSuite afterSuiteA() {
            return new SequenceAfterSuite.Builder()
                    .actions((TestContext context) -> AFTER_SUITE_A.incrementAndGet())
                    .build();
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
            return new SequenceBeforeSuite.Builder()
                    .actions((TestContext context) -> BEFORE_SUITE_B.incrementAndGet())
                    .build();
        }

        @Bean
        public AfterSuite afterSuiteB() {
            return new SequenceAfterSuite.Builder()
                    .actions((TestContext context) -> AFTER_SUITE_B.incrementAndGet())
                    .build();
        }
    }

    @ContextConfiguration(classes = { CitrusSpringConfig.class, ConfigA.class })
    public static class FirstSpringSample extends JUnit4CitrusSpringSupport {
        @Test
        @CitrusTest
        public void firstTest() {
            run(echo("first"));
        }
    }

    @ContextConfiguration(classes = { CitrusSpringConfig.class, ConfigB.class })
    public static class SecondSpringSample extends JUnit4CitrusSpringSupport {
        @Test
        @CitrusTest
        public void secondTest() {
            run(echo("second"));
        }
    }

    @ContextConfiguration(classes = { CitrusSpringConfig.class, ConfigA.class })
    public static class ThirdSpringSample extends JUnit4CitrusSpringSupport {
        @Test
        @CitrusTest
        public void thirdTest() {
            run(echo("third"));
        }
    }

    @ContextConfiguration(classes = { CitrusSpringConfig.class, ConfigB.class })
    public static class FailingSpringSample extends JUnit4CitrusSpringSupport {
        @Test
        @CitrusTest
        public void failingTest() {
            run(fail("expected failure"));
        }
    }
}
