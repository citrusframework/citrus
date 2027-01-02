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

import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.citrusframework.TestCase;
import org.citrusframework.TestIdentity;
import org.citrusframework.TestIdentityAware;
import org.citrusframework.annotations.CitrusTest;
import org.citrusframework.annotations.CitrusTestSource;
import org.citrusframework.api.common.TestLoader;
import org.citrusframework.context.TestContext;
import org.citrusframework.junit.spring.JUnit4CitrusSpringSupport;
import org.citrusframework.report.AbstractTestListener;
import org.citrusframework.spring.config.CitrusSpringConfig;
import org.junit.Test;
import org.junit.runner.JUnitCore;
import org.junit.runner.Result;
import org.springframework.test.context.ContextConfiguration;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Citrus tests know the JUnit 4 test that runs them.
 */
public class TestIdentityTest {

    private static final List<TestIdentity> STARTED = new CopyOnWriteArrayList<>();

    private static final AbstractTestListener RECORDER = new AbstractTestListener() {
        @Override
        public void onTestStart(TestCase test) {
            STARTED.add(((TestIdentityAware) test).getTestIdentity());
        }
    };

    @Test
    public void shouldKnowTestMethods() {
        run(PlainSample.class);

        assertEquals(List.of(identity(PlainSample.class, "groovy"), identity(PlainSample.class, "simple")), started());
    }

    @Test
    public void shouldKnowTestMethodsOfSpringSupport() {
        run(SpringSample.class);

        assertEquals(List.of(identity(SpringSample.class, "simple"), identity(SpringSample.class, "springXml")), started());
    }

    private static TestIdentity identity(Class<?> testClass, String methodName) {
        return TestIdentity.builder("junit4").className(testClass.getName()).methodName(methodName).build();
    }

    /** JUnit 4 does not run the methods in the order of the class. */
    private static List<TestIdentity> started() {
        return STARTED.stream()
                .sorted(Comparator.comparing(identity -> identity == null ? "" : identity.getMethodName()))
                .toList();
    }

    private static void run(Class<?> sample) {
        STARTED.clear();
        Result result = JUnitCore.runClasses(sample);

        assertTrue(result.getFailures().toString(), result.wasSuccessful());
    }

    private static TestContext record(TestContext context) {
        if (!context.getTestListeners().getTestListeners().contains(RECORDER)) {
            context.getTestListeners().addTestListener(RECORDER);
        }
        return context;
    }

    public static class PlainSample extends JUnit4CitrusSupport {
        @Override
        protected TestContext prepareTestContext(TestContext testContext) {
            return record(testContext);
        }

        @Test
        @CitrusTest(name = "custom name")
        public void simple() {
            // does nothing
        }

        @Test
        @CitrusTestSource(type = TestLoader.GROOVY, name = "echo.citrus.test", packageName = "org.citrusframework.junit.integration.actions")
        public void groovy() {
            // does nothing
        }
    }

    @ContextConfiguration(classes = CitrusSpringConfig.class)
    public static class SpringSample extends JUnit4CitrusSpringSupport {
        @Override
        protected TestContext prepareTestContext(TestContext testContext) {
            return record(testContext);
        }

        @Test
        @CitrusTest(name = "custom name")
        public void simple() {
            // does nothing
        }

        @Test
        @CitrusTestSource(type = TestLoader.SPRING, name = "SpringXmlTestLoaderIT", packageName = "org.citrusframework.junit.integration")
        public void springXml() {
            // does nothing
        }
    }
}
