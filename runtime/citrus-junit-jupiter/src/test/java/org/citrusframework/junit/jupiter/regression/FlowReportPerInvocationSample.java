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

import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import org.citrusframework.CitrusContext;
import org.citrusframework.TestCase;
import org.citrusframework.TestCaseRunner;
import org.citrusframework.annotations.CitrusResource;
import org.citrusframework.annotations.CitrusTest;
import org.citrusframework.base.report.TestFlowReportLocation;
import org.citrusframework.junit.jupiter.CitrusExtension;
import org.citrusframework.junit.jupiter.CitrusSupport;
import org.citrusframework.report.AbstractTestListener;
import org.junit.jupiter.api.RepeatedTest;

import static org.citrusframework.actions.FailAction.Builder.fail;

/**
 * Sample used by {@link FlowReportPerInvocationTest}. All repetitions have the same Citrus test name and fail on purpose.
 */
@CitrusSupport
class FlowReportPerInvocationSample implements CitrusExtension.TestListener {

    static final AtomicInteger RUNS = new AtomicInteger();

    /** The report path that each failed test run has printed, by the message of its failure */
    static final Map<String, String> PRINTED = new ConcurrentHashMap<>();

    private static final AbstractTestListener RECORDER = new AbstractTestListener() {
        @Override
        public void onTestFailure(TestCase test, Throwable cause) {
            Arrays.stream(cause.getSuppressed())
                    .map(Throwable::getMessage)
                    .filter(message -> message.startsWith(TestFlowReportLocation.MESSAGE_PREFIX))
                    .forEach(message -> PRINTED.put(cause.getMessage(), message.substring(TestFlowReportLocation.MESSAGE_PREFIX.length())));
        }
    };

    @Override
    public void before(CitrusContext context) {
        if (!context.getTestListeners().getTestListeners().contains(RECORDER)) {
            context.getTestListeners().addTestListener(RECORDER);
        }
    }

    @RepeatedTest(2)
    @CitrusTest
    void repeated(@CitrusResource TestCaseRunner runner) {
        runner.$(fail("failure " + RUNS.incrementAndGet()));
    }
}
