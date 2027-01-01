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

import org.citrusframework.CitrusContext;
import org.citrusframework.TestCase;
import org.citrusframework.annotations.CitrusTest;
import org.citrusframework.junit.jupiter.CitrusExtension;
import org.citrusframework.junit.jupiter.CitrusSupport;
import org.citrusframework.report.AbstractTestListener;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Sample used by {@link CustomTestNameTest}. Records the name of each Citrus test when it starts and when it succeeds.
 */
@CitrusSupport
class CustomTestNameSample implements CitrusExtension.TestListener {

    static final List<String> STARTED = new CopyOnWriteArrayList<>();
    static final List<String> RESULTS = new CopyOnWriteArrayList<>();

    private static final AbstractTestListener RECORDER = new AbstractTestListener() {
        @Override
        public void onTestStart(TestCase test) {
            STARTED.add(test.getName());
        }

        @Override
        public void onTestSuccess(TestCase test) {
            RESULTS.add(test.getTestResult().getTestName());
        }
    };

    @Override
    public void before(CitrusContext context) {
        if (!context.getTestListeners().getTestListeners().contains(RECORDER)) {
            context.getTestListeners().addTestListener(RECORDER);
        }
    }

    @Test
    @CitrusTest(name = "Create order")
    void named() {
        // does nothing
    }

    @Test
    @CitrusTest
    void unnamed() {
        // does nothing
    }

    @ParameterizedTest(name = "[{index}] {0}")
    @ValueSource(strings = {"first", "second"})
    @CitrusTest(name = "Cancel order")
    void namedRows(String value) {
        // does nothing
    }
}
