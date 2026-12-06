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

import org.citrusframework.TestResult;
import org.citrusframework.junit.TestSuiteState;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.JUnitCore;
import org.junit.runner.Result;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class JUnit4MultipleSpringContextsTest {

    @Before
    public void setUp() {
        TestSuiteState.afterSuite("citrus-junit4-suite");
        JUnit4MultiContextSamples.reset();
    }

    @After
    public void tearDown() {
        TestSuiteState.afterSuite("citrus-junit4-suite");
    }

    @Test
    public void shouldAggregateResultsAndRunSuiteHooksAcrossDistinctSpringContexts() {
        Result result = JUnitCore.runClasses(
                JUnit4MultiContextSamples.FirstSpringSample.class,
                JUnit4MultiContextSamples.SecondSpringSample.class);

        assertTrue("Expected both tests to pass", result.wasSuccessful());
        assertEquals(2, result.getRunCount());

        TestSuiteState.afterSuite("citrus-junit4-suite");

        assertEquals("Summary report should be generated exactly once",
                1, JUnit4MultiContextSamples.REPORT_CALLS.get());
        List<String> names = JUnit4MultiContextSamples.REPORTED_RESULTS.stream()
                .map(TestResult::getTestName)
                .toList();
        assertEquals("Expected both test results in summary: " + names, 2, names.size());
        assertTrue(names.contains("FirstSpringSample.firstTest"));
        assertTrue(names.contains("SecondSpringSample.secondTest"));
        assertEquals("BeforeSuite should run once for ConfigA", 1, JUnit4MultiContextSamples.BEFORE_SUITE_A.get());
        assertEquals("BeforeSuite should run once for ConfigB", 1, JUnit4MultiContextSamples.BEFORE_SUITE_B.get());
        assertEquals("AfterSuite should run once for ConfigA", 1, JUnit4MultiContextSamples.AFTER_SUITE_A.get());
        assertEquals("AfterSuite should run once for ConfigB", 1, JUnit4MultiContextSamples.AFTER_SUITE_B.get());
    }

    @Test
    public void shouldReuseScopedCitrusAcrossNonAdjacentSpringContexts() {
        Result result = JUnitCore.runClasses(
                JUnit4MultiContextSamples.FirstSpringSample.class,
                JUnit4MultiContextSamples.SecondSpringSample.class,
                JUnit4MultiContextSamples.ThirdSpringSample.class);

        assertTrue("Expected all three tests to pass", result.wasSuccessful());
        assertEquals(3, result.getRunCount());

        TestSuiteState.afterSuite("citrus-junit4-suite");

        assertEquals(1, JUnit4MultiContextSamples.REPORT_CALLS.get());
        List<String> names = JUnit4MultiContextSamples.REPORTED_RESULTS.stream()
                .map(TestResult::getTestName)
                .toList();
        assertEquals("Expected all three test results in summary: " + names, 3, names.size());
        assertTrue(names.contains("FirstSpringSample.firstTest"));
        assertTrue(names.contains("SecondSpringSample.secondTest"));
        assertTrue(names.contains("ThirdSpringSample.thirdTest"));
        assertEquals("BeforeSuite should run once for ConfigA even when revisited",
                1, JUnit4MultiContextSamples.BEFORE_SUITE_A.get());
        assertEquals("BeforeSuite should run once for ConfigB",
                1, JUnit4MultiContextSamples.BEFORE_SUITE_B.get());
        assertEquals("AfterSuite should run once for ConfigA even when revisited",
                1, JUnit4MultiContextSamples.AFTER_SUITE_A.get());
        assertEquals("AfterSuite should run once for ConfigB",
                1, JUnit4MultiContextSamples.AFTER_SUITE_B.get());
    }

    @Test
    public void shouldAggregatePassedAndFailedResultsAcrossSpringContexts() {
        Result result = JUnitCore.runClasses(
                JUnit4MultiContextSamples.FirstSpringSample.class,
                JUnit4MultiContextSamples.FailingSpringSample.class);

        assertFalse("Expected suite to contain failing test", result.wasSuccessful());
        assertEquals(2, result.getRunCount());
        assertEquals(1, result.getFailureCount());

        TestSuiteState.afterSuite("citrus-junit4-suite");

        assertEquals(1, JUnit4MultiContextSamples.REPORT_CALLS.get());
        assertEquals(2, JUnit4MultiContextSamples.REPORTED_RESULTS.size());
        assertEquals(1, JUnit4MultiContextSamples.REPORTED_RESULTS.stream().filter(TestResult::isSuccess).count());
        assertEquals(1, JUnit4MultiContextSamples.REPORTED_RESULTS.stream().filter(TestResult::isFailed).count());
    }

    @Test
    public void shouldIsolateSequentialSuiteRunsWithoutResultLeakage() {
        Result first = JUnitCore.runClasses(
                JUnit4MultiContextSamples.FirstSpringSample.class,
                JUnit4MultiContextSamples.SecondSpringSample.class);
        assertTrue(first.wasSuccessful());
        TestSuiteState.afterSuite("citrus-junit4-suite");
        assertEquals(2, JUnit4MultiContextSamples.REPORTED_RESULTS.size());

        JUnit4MultiContextSamples.reset();

        Result second = JUnitCore.runClasses(JUnit4MultiContextSamples.FirstSpringSample.class);
        assertTrue(second.wasSuccessful());
        TestSuiteState.afterSuite("citrus-junit4-suite");

        assertEquals(1, JUnit4MultiContextSamples.REPORT_CALLS.get());
        assertEquals("Second run must not leak secondary results from first run",
                1, JUnit4MultiContextSamples.REPORTED_RESULTS.size());
        assertEquals("FirstSpringSample.firstTest",
                JUnit4MultiContextSamples.REPORTED_RESULTS.get(0).getTestName());
    }
}
