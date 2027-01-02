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

import java.lang.reflect.Constructor;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.citrusframework.TestCase;
import org.citrusframework.TestIdentity;
import org.citrusframework.TestIdentityAware;
import org.citrusframework.annotations.CitrusTest;
import org.citrusframework.annotations.CitrusTestSource;
import org.citrusframework.api.common.TestLoader;
import org.citrusframework.context.TestContext;
import org.citrusframework.report.AbstractTestListener;
import org.citrusframework.spring.config.CitrusSpringConfig;
import org.citrusframework.testng.spring.TestNGCitrusSpringSupport;
import org.springframework.test.context.ContextConfiguration;
import org.testng.Assert;
import org.testng.ITest;
import org.testng.ITestObjectFactory;
import org.testng.TestListenerAdapter;
import org.testng.TestNG;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

/**
 * Citrus tests know the TestNG test that runs them.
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
    public void shouldKnowTestMethod() {
        run(SimpleSample.class, 1);

        Assert.assertEquals(STARTED, List.of(identity(SimpleSample.class, "simple", null)));
    }

    @Test
    public void shouldKnowTestMethodOfDataProviderRows() {
        run(RowsSample.class, 2);

        TestIdentity rows = identity(RowsSample.class, "rows", null);
        Assert.assertEquals(STARTED, List.of(rows, rows));
    }

    @Test
    public void shouldKnowNameOfTestInstance() {
        run(NamedInstanceSample.class, 1);

        Assert.assertEquals(STARTED, List.of(identity(NamedInstanceSample.class, "named", "Create order")));
    }

    @Test
    public void shouldNotFailTestWhoseNameCanNotBeRead() {
        run(BrokenNameSample.class, 1);

        Assert.assertEquals(STARTED, List.of(identity(BrokenNameSample.class, "broken", null)));
    }

    @Test
    public void shouldKnowNameInTestAnnotationOfClass() {
        run(NamedClassSample.class, 1);

        Assert.assertEquals(STARTED, List.of(identity(NamedClassSample.class, "named", "Cancel order")));
    }

    @Test
    public void shouldKnowMethodOfTestSources() {
        run(SourcesSample.class, 2);

        // the file has two tests
        TestIdentity yaml = identity(SourcesSample.class, "yaml", null);
        TestIdentity xml = identity(SourcesSample.class, "xml", null);
        Assert.assertEqualsNoOrder(STARTED.toArray(), new Object[] {xml, xml, yaml, yaml});
    }

    @Test
    public void shouldKnowTestsOfSpringSupport() {
        run(SpringSample.class, 2);

        Assert.assertEqualsNoOrder(STARTED.toArray(), new Object[] {
                identity(SpringSample.class, "simple", null), identity(SpringSample.class, "yaml", null)});
    }

    @Test
    public void shouldKnowTestClassCreatedByObjectFactory() {
        STARTED.clear();
        TestListenerAdapter results = new TestListenerAdapter();
        TestNG testNG = new TestNG(false);
        testNG.setTestClasses(new Class<?>[] {FactorySample.class});
        testNG.setObjectFactory(new TestClassFactory());
        testNG.addListener(results);
        testNG.run();

        Assert.assertEquals(results.getPassedTests().size(), 1, results.getFailedTests().toString());
        Assert.assertEquals(STARTED, List.of(identity(FactorySample.class, "simple", null)));
    }

    private static TestIdentity identity(Class<?> testClass, String methodName, String displayName) {
        return TestIdentity.builder("testng")
                .className(testClass.getName())
                .methodName(methodName)
                .displayName(displayName)
                .build();
    }

    private static void run(Class<?> sample, int expectedTests) {
        STARTED.clear();
        TestListenerAdapter results = new TestListenerAdapter();
        TestNG testNG = new TestNG(false);
        testNG.setTestClasses(new Class<?>[] {sample});
        testNG.addListener(results);
        testNG.run();

        Assert.assertEquals(results.getPassedTests().size(), expectedTests, results.getFailedTests().toString());
    }

    private static TestContext record(TestContext context) {
        if (!context.getTestListeners().getTestListeners().contains(RECORDER)) {
            context.getTestListeners().addTestListener(RECORDER);
        }
        return context;
    }

    public abstract static class Sample extends TestNGCitrusSupport {
        @Override
        protected TestContext prepareTestContext(TestContext testContext) {
            return record(testContext);
        }
    }

    public static class SimpleSample extends Sample {
        @Test
        @CitrusTest(name = "custom name")
        public void simple() {
            // does nothing
        }
    }

    public static class RowsSample extends Sample {
        @DataProvider
        public Object[][] values() {
            return new Object[][] {{"first"}, {"second"}};
        }

        @Test(dataProvider = "values")
        @CitrusTest
        public void rows(String value) {
            // does nothing
        }
    }

    public static class NamedInstanceSample extends Sample implements ITest {
        @Override
        public String getTestName() {
            return "Create order";
        }

        @Test
        @CitrusTest
        public void named() {
            // does nothing
        }
    }

    public static class BrokenNameSample extends Sample implements ITest {
        private boolean running;

        @Override
        protected TestContext prepareTestContext(TestContext testContext) {
            running = true;
            return super.prepareTestContext(testContext);
        }

        @Override
        public String getTestName() {
            if (running) {
                running = false;
                throw new IllegalStateException("not known");
            }
            return "Broken";
        }

        @Test
        @CitrusTest
        public void broken() {
            // does nothing
        }
    }

    @Test(testName = "Cancel order")
    public static class NamedClassSample extends Sample {
        @Test
        @CitrusTest
        public void named() {
            // does nothing
        }
    }

    public static class SourcesSample extends Sample {
        @Test
        @CitrusTestSource(type = TestLoader.YAML, name = "multi.citrus.it", packageName = "org.citrusframework.testng.main")
        public void yaml() {
            // does nothing
        }

        @Test
        @CitrusTestSource(type = TestLoader.XML, name = "multi.citrus.it", packageName = "org.citrusframework.testng.main")
        public void xml() {
            // does nothing
        }
    }

    public static class FactorySample extends Sample {
        @Test
        @CitrusTest
        public void simple() {
            // does nothing
        }
    }

    public static class SubclassSample extends FactorySample {
    }

    private static class TestClassFactory implements ITestObjectFactory {
        @Override
        public <T> T newInstance(Class<T> classz, Object... parameters) {
            if (classz == FactorySample.class) {
                return classz.cast(new SubclassSample());
            }
            return ITestObjectFactory.super.newInstance(classz, parameters);
        }

        @Override
        public <T> T newInstance(Constructor<T> constructor, Object... parameters) {
            if (constructor.getDeclaringClass() == FactorySample.class) {
                return constructor.getDeclaringClass().cast(new SubclassSample());
            }
            return ITestObjectFactory.super.newInstance(constructor, parameters);
        }
    }

    @ContextConfiguration(classes = CitrusSpringConfig.class)
    public static class SpringSample extends TestNGCitrusSpringSupport {
        @Override
        protected TestContext prepareTestContext(TestContext testContext) {
            return record(testContext);
        }

        @Test
        @CitrusTest
        public void simple() {
            // does nothing
        }

        @Test
        @CitrusTestSource(type = TestLoader.YAML, name = "echo.citrus.it", packageName = "org.citrusframework.testng.main")
        public void yaml() {
            // does nothing
        }
    }
}
