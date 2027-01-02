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

package org.citrusframework.junit.jupiter.regression;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import org.citrusframework.CitrusInstanceManager;
import org.citrusframework.TestIdentity;
import org.citrusframework.junit.jupiter.CitrusExtension;
import org.citrusframework.junit.jupiter.regression.TestIdentitySamples.DynamicSample;
import org.citrusframework.junit.jupiter.regression.TestIdentitySamples.DynamicWithinDynamicSample;
import org.citrusframework.junit.jupiter.regression.TestIdentitySamples.InnerDynamicSample;
import org.citrusframework.junit.jupiter.regression.TestIdentitySamples.MethodsSample;
import org.citrusframework.junit.jupiter.regression.TestIdentitySamples.MultiTestMethodSample;
import org.citrusframework.junit.jupiter.regression.TestIdentitySamples.SpringSample;
import org.citrusframework.junit.jupiter.regression.TestIdentitySamples.Started;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.platform.engine.discovery.DiscoverySelectors;
import org.junit.platform.launcher.TestExecutionListener;
import org.junit.platform.launcher.TestIdentifier;
import org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder;
import org.junit.platform.launcher.core.LauncherFactory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Citrus tests know the JUnit Jupiter test that runs them.
 */
@Isolated
class TestIdentityTest {

    /** Display names of the tests that JUnit has started, by their unique id */
    private final Map<String, String> junitTests = new ConcurrentHashMap<>();

    @BeforeEach
    @AfterEach
    void reset() {
        TestIdentitySamples.STARTED.clear();
        CitrusExtension.reset();
        CitrusInstanceManager.reset();
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void shouldKnowTestMethodsAndTheirInvocations(boolean parallel) {
        run(MethodsSample.class, parallel);

        assertEquals(10, junitTests.size());
        assertSameTestsAsJUnit();
        assertMethods(MethodsSample.class, Map.of("simple", 1, "named", 1, "repeated", 3, "parameterized", 3, "source", 1));
        assertMethods(MethodsSample.Inner.class, Map.of("nested", 1));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void shouldKnowDynamicTests(boolean parallel) {
        run(DynamicSample.class, parallel);

        assertSameTestsAsJUnit();
        assertEquals(Set.of("byPackageName", "byPackageScan", "multiTestFile", "brokenMultiTestFile"),
                methods(DynamicSample.class).keySet());
    }

    @Test
    void shouldKnowMethodThatRunsSeveralTests() {
        run(MultiTestMethodSample.class, false);

        assertEquals(2, junitTests.size());
        assertMethods(MultiTestMethodSample.class, Map.of("orders", 2, "twoFiles", 2));
        assertEquals(junitTests.keySet(), identities().stream().map(TestIdentity::getUniqueId).collect(Collectors.toSet()));
    }

    @Test
    void shouldKnowDynamicTestThatRunsAnotherOne() {
        run(DynamicWithinDynamicSample.class, false);

        assertMethods(InnerDynamicSample.class, Map.of("inner", 1));
        assertMethods(DynamicWithinDynamicSample.class, Map.of("outer", 1));
    }

    @Test
    void shouldKnowTestsOfSpringExtension() {
        run(SpringSample.class, false);

        assertSameTestsAsJUnit();
        assertMethods(SpringSample.class, Map.of("simple", 1, "dynamic", 1));
    }

    private void run(Class<?> sample, boolean parallel) {
        LauncherFactory.create().execute(LauncherDiscoveryRequestBuilder.request()
                .selectors(DiscoverySelectors.selectClass(sample))
                .configurationParameter("junit.jupiter.execution.parallel.enabled", String.valueOf(parallel))
                .configurationParameter("junit.jupiter.execution.parallel.mode.default", "concurrent")
                .build(), new TestExecutionListener() {
            @Override
            public void executionStarted(TestIdentifier test) {
                if (test.isTest()) {
                    junitTests.put(test.getUniqueId(), test.getDisplayName());
                }
            }
        });
    }

    /** Each JUnit test has run one Citrus test, which knows its id and display name. */
    private void assertSameTestsAsJUnit() {
        List<TestIdentity> identities = identities();
        Map<String, String> citrusTests = new TreeMap<>();
        identities.forEach(identity -> citrusTests.put(identity.getUniqueId(), identity.getDisplayName()));

        assertEquals(new TreeMap<>(junitTests), citrusTests);
        assertEquals(junitTests.size(), identities.size());
    }

    private static void assertMethods(Class<?> testClass, Map<String, Integer> expected) {
        assertEquals(new TreeMap<>(expected), methods(testClass));
    }

    /** Counts the tests of each method of the class. */
    private static Map<String, Integer> methods(Class<?> testClass) {
        return identities().stream()
                .filter(identity -> testClass.getName().equals(identity.getClassName()))
                .collect(Collectors.toMap(TestIdentity::getMethodName, identity -> 1, Integer::sum, TreeMap::new));
    }

    private static List<TestIdentity> identities() {
        for (Started started : TestIdentitySamples.STARTED) {
            assertNotNull(started.identity(), "no identity: " + started.testName());
            assertEquals("junit-jupiter", started.identity().getEngine());
        }
        return TestIdentitySamples.STARTED.stream().map(Started::identity).toList();
    }
}
