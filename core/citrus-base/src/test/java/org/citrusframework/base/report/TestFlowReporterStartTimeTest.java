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

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

import org.citrusframework.TestCaseMetaInfo;
import org.citrusframework.TestResult;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.citrusframework.base.report.FlowReportFixture.step;

/**
 * Verifies the start time of the test in the flow report.
 */
@Timeout(30)
class TestFlowReporterStartTimeTest {

    @Test
    void reportsStartTimeOfTest() {
        Instant before = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        FlowReportFixture fixture = new FlowReportFixture("passed", step("wait", context -> sleep(50))).execute();
        Instant after = Instant.now();

        TestResult result = fixture.entry().getResult();
        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getStartTime()).isBetween(before, after.minusMillis(45));
        assertThat(result.getStartTime()).isBeforeOrEqualTo(fixture.action(0).getStartTime());
        assertThat(result.getStartTime().plus(result.getDuration())).isBeforeOrEqualTo(after.plusMillis(5));
    }

    @Test
    void writesSameStartTimeToJsonAndYaml() {
        FlowReportFixture fixture = new FlowReportFixture("formats", step("a")).execute();

        for (Map<String, Object> report : List.of(fixture.json(), fixture.yaml())) {
            assertThat(Instant.parse((String) ((Map<?, ?>) report.get("result")).get("startTime")))
                    .isEqualTo(fixture.entry().getResult().getStartTime());
        }
    }

    @Test
    void reportsStartTimeOfFailedTest() {
        Instant before = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        FlowReportFixture fixture = new FlowReportFixture("failed", step("broken", context -> {
            throw new CitrusRuntimeException("broken failed");
        })).execute();

        assertThat(fixture.entry().getResult().isFailed()).isTrue();
        assertThat(fixture.entry().getResult().getStartTime()).isBetween(before, fixture.action(0).getStartTime());
    }

    @Test
    void reportsStartTimeWhenInitializationFails() {
        Instant before = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        FlowReportFixture fixture = new FlowReportFixture("init", step("never"));
        fixture.test.setVariableDefinitions(Map.of("broken", "${doesNotExist}"));
        fixture.execute();

        TestResult result = fixture.entry().getResult();
        assertThat(result.isFailed()).isTrue();
        assertThat(fixture.entry().getActions()).isEmpty();
        assertThat(result.getStartTime()).isBetween(before, Instant.now());
    }

    @Test
    void disabledTestHasNoStartTime() {
        FlowReportFixture fixture = new FlowReportFixture("disabled", step("never"));
        fixture.test.getMetaInfo().setStatus(TestCaseMetaInfo.Status.DISABLED);
        fixture.execute();

        assertThat(fixture.test.getTestResult().isSkipped()).isTrue();
        assertThat(fixture.test.getTestResult().getStartTime()).isNull();
    }

    @Test
    void disabledTestHasNoStartTimeAfterAnEnabledRun() {
        FlowReportFixture fixture = new FlowReportFixture("disabled-after-run", step("a")).execute();
        assertThat(fixture.test.getTestResult().getStartTime()).isNotNull();

        fixture.test.getMetaInfo().setStatus(TestCaseMetaInfo.Status.DISABLED);
        fixture.execute();

        assertThat(fixture.test.getTestResult().isSkipped()).isTrue();
        assertThat(fixture.test.getTestResult().getStartTime()).isNull();
    }

    @Test
    void repeatedRunHasItsOwnStartTime() {
        FlowReportFixture fixture = new FlowReportFixture("again", step("a")).execute();
        Instant first = fixture.test.getTestResult().getStartTime();
        sleep(20);

        fixture.execute();

        assertThat(fixture.test.getTestResult().getStartTime()).isAfterOrEqualTo(first.plusMillis(15));
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(Duration.ofMillis(millis));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
