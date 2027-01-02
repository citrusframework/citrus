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
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Stream;

import org.citrusframework.CitrusContext;
import org.citrusframework.TestCase;
import org.citrusframework.TestIdentity;
import org.citrusframework.TestIdentityAware;
import org.citrusframework.annotations.CitrusTest;
import org.citrusframework.annotations.CitrusTestSource;
import org.citrusframework.api.common.TestLoader;
import org.citrusframework.junit.jupiter.CitrusExtension;
import org.citrusframework.junit.jupiter.CitrusSupport;
import org.citrusframework.junit.jupiter.CitrusTestFactory;
import org.citrusframework.junit.jupiter.CitrusTestFactorySupport;
import org.citrusframework.junit.jupiter.spring.CitrusSpringSupport;
import org.citrusframework.report.AbstractTestListener;
import org.citrusframework.spring.config.CitrusSpringConfig;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.platform.engine.discovery.DiscoverySelectors;
import org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder;
import org.junit.platform.launcher.core.LauncherFactory;
import org.springframework.test.context.ContextConfiguration;

/**
 * Samples used by {@link TestIdentityTest}. They record the identity of each Citrus test that has started.
 */
final class TestIdentitySamples {

    record Started(String testName, TestIdentity identity) {
    }

    static final List<Started> STARTED = new CopyOnWriteArrayList<>();

    private static final AbstractTestListener RECORDER = new AbstractTestListener() {
        @Override
        public void onTestStart(TestCase test) {
            STARTED.add(new Started(test.getName(), ((TestIdentityAware) test).getTestIdentity()));
        }
    };

    private TestIdentitySamples() {
    }

    interface Recording extends CitrusExtension.TestListener {
        @Override
        default void before(CitrusContext context) {
            synchronized (RECORDER) {
                if (!context.getTestListeners().getTestListeners().contains(RECORDER)) {
                    context.getTestListeners().addTestListener(RECORDER);
                }
            }
        }
    }

    @CitrusSupport
    static class MethodsSample implements Recording {

        @Test
        @CitrusTest
        void simple() {
            // does nothing
        }

        @Test
        @DisplayName("Create an order")
        @CitrusTest(name = "custom name")
        void named() {
            // does nothing
        }

        @RepeatedTest(3)
        @CitrusTest
        void repeated() {
            // does nothing
        }

        @ParameterizedTest
        @ValueSource(strings = {"first", "second", "third"})
        @CitrusTest
        void parameterized(String value) {
            // does nothing
        }

        @Test
        @CitrusTestSource(type = TestLoader.XML, name = "echo.citrus.it", packageName = "org.citrusframework.xml.actions")
        void source() {
            // does nothing
        }

        @Nested
        class Inner implements Recording {

            @Test
            @CitrusTest
            void nested() {
                // does nothing
            }
        }
    }

    @CitrusSupport
    static class DynamicSample implements Recording {

        @CitrusTestFactory
        Stream<DynamicTest> byPackageName() {
            return CitrusTestFactorySupport.xml().dynamicTests("org.citrusframework.xml.actions", "echo.citrus.it", "sleep.citrus.it");
        }

        @CitrusTestFactory
        Stream<DynamicTest> byPackageScan() {
            return CitrusTestFactorySupport.xml().packageScan("org.citrusframework.xml.actions");
        }

        @CitrusTestFactory
        Stream<DynamicNode> multiTestFile() {
            return CitrusTestFactorySupport.xml().dynamicNodes("org.citrusframework.xml.multi", "orders.citrus.it");
        }

        @CitrusTestFactory
        Stream<DynamicNode> brokenMultiTestFile() {
            return CitrusTestFactorySupport.xml().dynamicNodes(TestIdentitySamples.class, "broken-before-all.citrus.it");
        }
    }

    /** Each dynamic test runs another dynamic test in the same thread before it runs its own Citrus test. */
    @CitrusSupport
    static class DynamicWithinDynamicSample implements Recording {

        @CitrusTestFactory
        Stream<DynamicTest> outer() {
            return new CitrusTestFactorySupport(TestLoader.XML, testLoader -> {
                LauncherFactory.create().execute(LauncherDiscoveryRequestBuilder.request()
                        .selectors(DiscoverySelectors.selectClass(InnerDynamicSample.class))
                        .build());
                testLoader.load();
            }).dynamicTests("org.citrusframework.xml.actions", "echo.citrus.it");
        }
    }

    @CitrusSupport
    static class InnerDynamicSample implements Recording {

        @CitrusTestFactory
        Stream<DynamicTest> inner() {
            return CitrusTestFactorySupport.xml().dynamicTests("org.citrusframework.xml.actions", "echo.citrus.it");
        }
    }

    @CitrusSupport
    static class MultiTestMethodSample implements Recording {

        @Test
        @CitrusTestSource(type = TestLoader.XML, name = "orders.citrus.it", packageName = "org.citrusframework.xml.multi")
        void orders() {
            // does nothing
        }

        @Test
        @CitrusTestSource(type = TestLoader.XML, name = {"echo.citrus.it", "sleep.citrus.it"}, packageName = "org.citrusframework.xml.actions")
        void twoFiles() {
            // does nothing
        }
    }

    @CitrusSpringSupport
    @ContextConfiguration(classes = CitrusSpringConfig.class)
    static class SpringSample implements Recording {

        @Test
        @CitrusTest
        void simple() {
            // does nothing
        }

        @CitrusTestFactory
        Stream<DynamicTest> dynamic() {
            return CitrusTestFactorySupport.xml().dynamicTests("org.citrusframework.xml.actions", "echo.citrus.it");
        }
    }
}
