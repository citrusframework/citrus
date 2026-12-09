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

import org.citrusframework.Citrus;
import org.citrusframework.junit.TestSuiteState;
import org.citrusframework.spring.CitrusSpringContextProvider;
import org.springframework.test.context.TestContext;
import org.springframework.test.context.support.AbstractTestExecutionListener;

/**
 * Spring test execution listener responsible for initializing Citrus suite lifecycle hooks for every
 * distinct Spring {@link org.springframework.context.ApplicationContext} participating in a JUnit 4 run.
 *
 * @since 2.2
 */
public class TestSuiteExecutionListener extends AbstractTestExecutionListener {

    private static final String SUITE_NAME = "citrus-junit4-suite";

    @Override
    public void prepareTestInstance(TestContext testContext) {
        Citrus citrus = TestSuiteState.resolveCitrus(testContext.getApplicationContext(),
                () -> Citrus.newInstance(new CitrusSpringContextProvider(testContext.getApplicationContext())));
        TestSuiteState.beforeSuite(citrus, SUITE_NAME);
    }
}
