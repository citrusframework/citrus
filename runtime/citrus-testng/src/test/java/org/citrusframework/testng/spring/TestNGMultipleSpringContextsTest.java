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

import java.util.Arrays;
import java.util.List;
import java.util.Set;

import org.testng.Assert;
import org.testng.TestListenerAdapter;
import org.testng.TestNG;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;
import org.testng.xml.XmlClass;
import org.testng.xml.XmlSuite;
import org.testng.xml.XmlTest;

import static org.citrusframework.testng.spring.MultiContextSamples.AFTER_SUITE_EVENTS;
import static org.citrusframework.testng.spring.MultiContextSamples.BEFORE_SUITE_EVENTS;
import static org.citrusframework.testng.spring.MultiContextSamples.FailingSpringSample;
import static org.citrusframework.testng.spring.MultiContextSamples.FirstSpringSample;
import static org.citrusframework.testng.spring.MultiContextSamples.FourthSpringSample;
import static org.citrusframework.testng.spring.MultiContextSamples.ParallelMethodsPlainSample;
import static org.citrusframework.testng.spring.MultiContextSamples.ParallelMethodsSpringSample;
import static org.citrusframework.testng.spring.MultiContextSamples.PlainSupportSample;
import static org.citrusframework.testng.spring.MultiContextSamples.REPORTED_SUMMARIES;
import static org.citrusframework.testng.spring.MultiContextSamples.REPORTED_RESULTS;
import static org.citrusframework.testng.spring.MultiContextSamples.REPORT_CALLS;
import static org.citrusframework.testng.spring.MultiContextSamples.SecondSpringSample;
import static org.citrusframework.testng.spring.MultiContextSamples.ThirdSpringSample;

public class TestNGMultipleSpringContextsTest {

    @BeforeMethod
    public void resetTracking() {
        MultiContextSamples.reset();
    }

    @Test
    public void shouldAggregateTestResultsAcrossDistinctSpringContexts() {
        TestListenerAdapter adapter = runSuite(FirstSpringSample.class, SecondSpringSample.class);

        Assert.assertEquals(adapter.getFailedTests().size(), 0, "Expected no failed tests");
        Assert.assertEquals(adapter.getPassedTests().size(), 2, "Expected both tests to pass");

        Assert.assertEquals(REPORT_CALLS.get(), 1, "Expected exactly one summary report for the suite");
        Assert.assertEquals(REPORTED_SUMMARIES.size(), 1);
        Assert.assertEquals(
                Set.copyOf(REPORTED_SUMMARIES.get(0)),
                Set.of("FirstSpringSample.firstTest", "SecondSpringSample.secondTest"),
                "Summary report should contain results from both Spring contexts"
        );
        Assert.assertEquals(REPORTED_SUMMARIES.get(0).size(), 2);

        Assert.assertEquals(BEFORE_SUITE_EVENTS.size(), 2, "BeforeSuite should run once per Spring context");
        Assert.assertEquals(Set.copyOf(BEFORE_SUITE_EVENTS), Set.of("configA", "configB"));
        Assert.assertEquals(AFTER_SUITE_EVENTS.size(), 2, "AfterSuite should run once per Spring context");
        Assert.assertEquals(Set.copyOf(AFTER_SUITE_EVENTS), Set.of("configA", "configB"));
    }

    @Test
    public void shouldAggregatePassedAndFailedResultsAcrossDistinctSpringContexts() {
        TestListenerAdapter adapter = runSuite(FirstSpringSample.class, FailingSpringSample.class);

        Assert.assertEquals(adapter.getPassedTests().size(), 1, "Expected first test to pass");
        Assert.assertEquals(adapter.getFailedTests().size(), 1, "Expected second test to fail");

        Assert.assertEquals(REPORT_CALLS.get(), 1, "Expected exactly one summary report for the suite");
        Assert.assertEquals(REPORTED_SUMMARIES.size(), 1);
        Assert.assertEquals(
                Set.copyOf(REPORTED_SUMMARIES.get(0)),
                Set.of("FirstSpringSample.firstTest", "FailingSpringSample.failingTest"),
                "Summary report should contain the passed result from the primary context and the failed result from the secondary context"
        );
        Assert.assertEquals(REPORTED_SUMMARIES.get(0).size(), 2);
        Assert.assertEquals(
                Set.copyOf(REPORTED_RESULTS),
                Set.of("FirstSpringSample.firstTest|SUCCESS", "FailingSpringSample.failingTest|FAILURE"),
                "Summary report should preserve pass/fail outcomes across contexts"
        );
    }

    @Test
    public void shouldReuseCachedContextAcrossNonAdjacentTestClasses() {
        TestListenerAdapter adapter = runSuite(
                FirstSpringSample.class,
                SecondSpringSample.class,
                ThirdSpringSample.class
        );

        Assert.assertEquals(adapter.getFailedTests().size(), 0, "Expected no failed tests");
        Assert.assertEquals(adapter.getPassedTests().size(), 3, "Expected all three tests to pass");

        Assert.assertEquals(REPORT_CALLS.get(), 1, "Expected exactly one summary report for the suite");
        Assert.assertEquals(
                Set.copyOf(REPORTED_SUMMARIES.get(0)),
                Set.of("FirstSpringSample.firstTest", "SecondSpringSample.secondTest", "ThirdSpringSample.thirdTest"),
                "Summary report should contain all three tests"
        );
        Assert.assertEquals(REPORTED_SUMMARIES.get(0).size(), 3);

        Assert.assertEquals(BEFORE_SUITE_EVENTS.size(), 2, "ConfigA BeforeSuite must not execute twice");
        Assert.assertEquals(AFTER_SUITE_EVENTS.size(), 2, "ConfigA AfterSuite must not execute twice");
    }

    @Test
    public void shouldNotLeakResultsAcrossSequentialSuites() {
        TestListenerAdapter firstRun = runSuite(FirstSpringSample.class, SecondSpringSample.class);
        Assert.assertEquals(firstRun.getPassedTests().size(), 2);
        Assert.assertEquals(REPORT_CALLS.get(), 1);
        Assert.assertEquals(REPORTED_SUMMARIES.get(0).size(), 2);

        MultiContextSamples.reset();

        TestListenerAdapter secondRun = runSuite(FirstSpringSample.class, SecondSpringSample.class);
        Assert.assertEquals(secondRun.getFailedTests().size(), 0);
        Assert.assertEquals(secondRun.getPassedTests().size(), 2);
        Assert.assertEquals(REPORT_CALLS.get(), 1, "Expected one summary report in second suite");
        Assert.assertEquals(REPORTED_SUMMARIES.get(0).size(), 2, "Second suite must not contain stale results");
        Assert.assertEquals(
                Set.copyOf(REPORTED_SUMMARIES.get(0)),
                Set.of("FirstSpringSample.firstTest", "SecondSpringSample.secondTest")
        );
    }

    @Test
    public void shouldAggregateResultsAcrossMixedSpringAndPlainSupportClasses() {
        TestListenerAdapter adapter = runSuite(FirstSpringSample.class, PlainSupportSample.class);

        Assert.assertEquals(adapter.getFailedTests().size(), 0, "Expected no failed tests");
        Assert.assertEquals(adapter.getPassedTests().size(), 2, "Expected both tests to pass");

        Assert.assertEquals(REPORT_CALLS.get(), 1, "Expected exactly one summary report for mixed suite");
        Assert.assertEquals(
                Set.copyOf(REPORTED_SUMMARIES.get(0)),
                Set.of("FirstSpringSample.firstTest", "PlainSupportSample.plainTest"),
                "Summary report should include both Spring and plain TestNG support tests"
        );
    }

    @Test
    public void shouldAggregateTestResultsAcrossParallelClasses() {
        XmlSuite xmlSuite = new XmlSuite();
        xmlSuite.setName("parallel-classes-suite");
        xmlSuite.setParallel(XmlSuite.ParallelMode.CLASSES);
        xmlSuite.setThreadCount(4);

        XmlTest xmlTest = new XmlTest(xmlSuite);
        xmlTest.setName("parallel-classes");
        xmlTest.setXmlClasses(Arrays.asList(
                new XmlClass(FirstSpringSample.class),
                new XmlClass(SecondSpringSample.class),
                new XmlClass(ThirdSpringSample.class),
                new XmlClass(FourthSpringSample.class)
        ));

        TestListenerAdapter adapter = runXmlSuite(xmlSuite);

        Assert.assertEquals(adapter.getFailedTests().size(), 0, "Expected no failed tests");
        Assert.assertEquals(adapter.getPassedTests().size(), 4, "Expected all four tests to pass");
        Assert.assertEquals(REPORT_CALLS.get(), 1, "Expected exactly one summary report for parallel classes");
        Assert.assertEquals(
                Set.copyOf(REPORTED_SUMMARIES.get(0)),
                Set.of("FirstSpringSample.firstTest", "SecondSpringSample.secondTest",
                        "ThirdSpringSample.thirdTest", "FourthSpringSample.fourthTest")
        );
        Assert.assertEquals(REPORTED_SUMMARIES.get(0).size(), 4);
        Assert.assertEquals(BEFORE_SUITE_EVENTS.size(), 2, "BeforeSuite should run once per Spring context");
        Assert.assertEquals(AFTER_SUITE_EVENTS.size(), 2, "AfterSuite should run once per Spring context");
    }

    @Test
    public void shouldIsolateRunnerAndTestCaseAcrossParallelMethods() {
        XmlSuite xmlSuite = new XmlSuite();
        xmlSuite.setName("parallel-methods-suite");
        xmlSuite.setParallel(XmlSuite.ParallelMode.METHODS);
        xmlSuite.setThreadCount(4);

        XmlTest xmlTest = new XmlTest(xmlSuite);
        xmlTest.setName("parallel-methods");
        xmlTest.setXmlClasses(Arrays.asList(
                new XmlClass(ParallelMethodsSpringSample.class),
                new XmlClass(ParallelMethodsPlainSample.class)
        ));

        TestListenerAdapter adapter = runXmlSuite(xmlSuite);

        Assert.assertEquals(adapter.getFailedTests().size(), 0, "Expected no failed tests in parallel methods");
        Assert.assertEquals(adapter.getPassedTests().size(), 4, "Expected all four parallel methods to pass");
        Assert.assertEquals(REPORT_CALLS.get(), 1, "Expected exactly one summary report for parallel methods");
        Assert.assertEquals(
                Set.copyOf(REPORTED_SUMMARIES.get(0)),
                Set.of("ParallelMethodsSpringSample.methodOne", "ParallelMethodsSpringSample.methodTwo",
                        "ParallelMethodsPlainSample.plainMethodOne", "ParallelMethodsPlainSample.plainMethodTwo")
        );
    }

    @Test
    public void shouldAggregateTestResultsAcrossParallelTests() {
        XmlSuite xmlSuite = new XmlSuite();
        xmlSuite.setName("parallel-tests-suite");
        xmlSuite.setParallel(XmlSuite.ParallelMode.TESTS);
        xmlSuite.setThreadCount(2);

        XmlTest testA = new XmlTest(xmlSuite);
        testA.setName("test-a");
        testA.setXmlClasses(List.of(new XmlClass(FirstSpringSample.class)));

        XmlTest testB = new XmlTest(xmlSuite);
        testB.setName("test-b");
        testB.setXmlClasses(List.of(new XmlClass(SecondSpringSample.class)));

        TestListenerAdapter adapter = runXmlSuite(xmlSuite);

        Assert.assertEquals(adapter.getFailedTests().size(), 0, "Expected no failed tests");
        Assert.assertEquals(adapter.getPassedTests().size(), 2, "Expected both parallel <test> blocks to pass");
        Assert.assertEquals(REPORT_CALLS.get(), 1, "Expected exactly one summary report for parallel tests");
        Assert.assertEquals(
                Set.copyOf(REPORTED_SUMMARIES.get(0)),
                Set.of("FirstSpringSample.firstTest", "SecondSpringSample.secondTest")
        );
        Assert.assertEquals(BEFORE_SUITE_EVENTS.size(), 2);
        Assert.assertEquals(AFTER_SUITE_EVENTS.size(), 2);
    }

    private TestListenerAdapter runXmlSuite(XmlSuite xmlSuite) {
        TestNG testNG = new TestNG();
        testNG.setUseDefaultListeners(false);
        TestListenerAdapter adapter = new TestListenerAdapter();
        testNG.addListener(adapter);
        testNG.setXmlSuites(List.of(xmlSuite));
        testNG.run();
        return adapter;
    }

    private TestListenerAdapter runSuite(Class<?>... testClasses) {
        TestNG testNG = new TestNG();
        testNG.setUseDefaultListeners(false);
        TestListenerAdapter adapter = new TestListenerAdapter();
        testNG.addListener(adapter);
        testNG.setTestClasses(testClasses);
        testNG.run();
        return adapter;
    }
}
