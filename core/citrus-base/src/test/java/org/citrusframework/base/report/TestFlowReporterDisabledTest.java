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

package org.citrusframework.base.report;

import java.util.ArrayList;
import java.util.List;

import org.citrusframework.TestActionResult;
import org.citrusframework.actions.EchoAction;
import org.citrusframework.container.Iterate;
import org.citrusframework.container.SequenceAfterTest;
import org.citrusframework.container.SequenceBeforeTest;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.parallel.Isolated;
import uk.org.webcompere.systemstubs.jupiter.SystemStub;
import uk.org.webcompere.systemstubs.jupiter.SystemStubsExtension;
import uk.org.webcompere.systemstubs.properties.SystemProperties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.citrusframework.base.report.FlowReportFixture.step;

/**
 * Verifies that the flow reporter collects nothing when the report is disabled at the start of a test.
 */
@Timeout(30)
@Isolated("Sets the JVM-wide flow report system properties")
@ExtendWith(SystemStubsExtension.class)
class TestFlowReporterDisabledTest {

    @SystemStub
    private SystemProperties systemProperties;

    @BeforeEach
    void disableReport() {
        systemProperties.set("citrus.test.flow.report.enabled", "false");
    }

    @Test
    void collectsNothingForTestWithAllPhases() {
        List<String> executed = new ArrayList<>();
        SequenceBeforeTest before = new SequenceBeforeTest();
        before.addTestAction(step("before", context -> executed.add("before")));
        SequenceAfterTest after = new SequenceAfterTest();
        after.addTestAction(step("after", context -> executed.add("after")));
        FlowReportFixture fixture = new FlowReportFixture("disabled",
                new Iterate.Builder().times(2).actions(step("nested", context -> executed.add("nested"))).build());
        fixture.test.addFinalAction(step("final", context -> executed.add("final")));
        fixture.context.setBeforeTest(List.of(before));
        fixture.context.setAfterTest(List.of(after));

        fixture.execute();

        assertThat(executed).containsExactly("before", "nested", "nested", "final", "after");
        assertThat(fixture.test.getTestResult().isSuccess()).isTrue();
        assertThat(fixture.reporter.getFlowReport().getEntries()).isEmpty();
    }

    @Test
    void collectsNothingForFailedTest() {
        FlowReportFixture fixture = new FlowReportFixture("disabled", step("fail", context -> {
            throw new CitrusRuntimeException("boom");
        })).execute();

        assertThat(fixture.test.getTestResult().isFailed()).isTrue();
        assertThat(fixture.test.getTestResult().getErrorMessage()).contains("boom");
        assertThat(fixture.reporter.getFlowReport().getEntries()).isEmpty();
    }

    @Test
    void keepsEarlierEntryWhenReportIsDisabled() {
        TestFlowReporter reporter = new TestFlowReporter();
        systemProperties.set("citrus.test.flow.report.enabled", "true");
        FlowReportFixture enabled = new FlowReportFixture(reporter, "same-name", step("recorded")).execute();
        assertThat(enabled.entry().getActions()).extracting(TestActionResult::getName).containsExactly("recorded");

        systemProperties.set("citrus.test.flow.report.enabled", "false");
        new FlowReportFixture(reporter, "same-name", step("ignored")).execute();

        assertThat(reporter.getFlowReport().getEntries()).singleElement().satisfies(entry ->
                assertThat(entry.getActions()).extracting(TestActionResult::getName).containsExactly("recorded"));
    }

    @Test
    void keepsRecordingWhenReportIsDisabledDuringTest() {
        systemProperties.set("citrus.test.flow.report.enabled", "true");
        FlowReportFixture fixture = new FlowReportFixture("disabled-later",
                step("disable", context -> systemProperties.set("citrus.test.flow.report.enabled", "false")),
                step("next")).execute();

        assertThat(fixture.entry().getActions()).extracting(TestActionResult::getName).containsExactly("disable", "next");
    }

    @Test
    void collectsNextTestWhenReportIsEnabledAgain() {
        FlowReportFixture fixture = new FlowReportFixture("enabled-again", new EchoAction.Builder().message("hello").build());

        fixture.execute();
        assertThat(fixture.reporter.getFlowReport().getEntries()).isEmpty();

        systemProperties.set("citrus.test.flow.report.enabled", "true");
        fixture.execute();
        assertThat(fixture.action(0).getName()).isEqualTo("echo");
    }
}
