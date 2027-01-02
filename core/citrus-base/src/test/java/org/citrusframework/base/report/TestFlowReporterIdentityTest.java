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

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.citrusframework.TestIdentity;
import org.citrusframework.base.DefaultTestCase;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.parallel.Isolated;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import uk.org.webcompere.systemstubs.jupiter.SystemStub;
import uk.org.webcompere.systemstubs.jupiter.SystemStubsExtension;
import uk.org.webcompere.systemstubs.properties.SystemProperties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;

/**
 * The flow report names the test of the test engine that it belongs to.
 */
@Isolated("Sets the JVM-wide flow report system properties")
@ExtendWith(SystemStubsExtension.class)
class TestFlowReporterIdentityTest {

    @SystemStub
    private SystemProperties systemProperties;

    private final FlowReportFixture fixture = new FlowReportFixture("identityTest");

    @Test
    void shouldReportIdentity() {
        String uniqueId = "[engine:junit-jupiter]/[class:org.sample.OrderIT]/[method:createOrder()]";
        fixture.test.setTestIdentity(TestIdentity.builder("junit-jupiter")
                .className("org.sample.OrderIT")
                .methodName("createOrder")
                .displayName("Create \"order\": 1")
                .uniqueId(uniqueId)
                .build());

        fixture.execute();

        for (Map<String, Object> report : reports()) {
            assertThat(report.keySet()).containsExactly("name", "test", "result", "actions");
            assertThat(test(report)).containsExactly(
                    entry("engine", "junit-jupiter"),
                    entry("className", "org.sample.OrderIT"),
                    entry("methodName", "createOrder"),
                    entry("displayName", "Create \"order\": 1"),
                    entry("uniqueId", uniqueId));
        }
    }

    @Test
    void shouldLeaveOutUnknownValues() {
        fixture.test.setTestIdentity(TestIdentity.builder("cucumber").displayName("Create order").build());

        fixture.execute();

        for (Map<String, Object> report : reports()) {
            assertThat(test(report)).containsExactly(entry("engine", "cucumber"), entry("displayName", "Create order"));
        }
    }

    @Test
    void shouldNotChangeReportWithoutIdentity() {
        fixture.execute();

        for (Map<String, Object> report : reports()) {
            assertThat(report.keySet()).containsExactly("name", "result", "actions");
        }
    }

    @Test
    void shouldReportIdentityOfTestThatFailsBeforeTheFirstAction() {
        identifyAs("createOrder()");
        fixture.test.getVariableDefinitions().put("broken", "${unknown}");

        fixture.execute();

        assertThat(fixture.entry().getActions()).isEmpty();
        for (Map<String, Object> report : reports()) {
            assertThat(report).extractingByKey("result").asString().contains("FAILURE");
            assertThat(test(report)).containsEntry("displayName", "createOrder()");
        }
    }

    @Test
    void shouldMaskNamedSecrets() {
        identifyAs("[1] password = \"topsecret\"");

        fixture.execute();

        for (Map<String, Object> report : reports()) {
            assertThat(test(report)).containsEntry("displayName", "[1] password = \"****\"");
            assertThat(test(report).get("uniqueId")).asString().contains("password = \"****\"").doesNotContain("topsecret");
        }
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', value = {
        "[1] password2 = \"topsecret\", user = \"joe\"     | [1] password2 = \"****\", user = \"joe\"",
        "[1] user = \"joe\", DB_SECRET_KEY = \"topsecret\" | [1] user = \"joe\", DB_SECRET_KEY = \"****\"",
        "[1] password = \"top\\\"secret\\\\\", user = \"joe\" | [1] password = \"****\", user = \"joe\"",
        "[1] password2 = \"topsec\u2026\"                  | [1] password2 = \"****\"",
        "[1] password2 = \"topsecret                        | [1] password2 = \"****\"",
        "[1] secretKeys = [top, secret], user = \"joe\"    | [1] secretKeys = ****, user = \"joe\"",
        "[1] user = \"joe\", amount = 12                   | [1] user = \"joe\", amount = 12"
    })
    void shouldMaskParametersByTheirNameLikeOtherParameters(String displayName, String expected) {
        identifyAs(displayName);

        fixture.execute();

        for (Map<String, Object> report : reports()) {
            assertThat(test(report)).containsEntry("displayName", expected);
        }
    }

    @Test
    void shouldNotBreakUniqueIdThatContainsTheTextOfASecret() {
        String uniqueId = "[engine:junit-jupiter]/[class:org.sample.OrderIT]/[method:createOrder()]";
        fixture.test.setParameters(new String[] {"password"}, new Object[] {"sample"});
        fixture.test.setTestIdentity(TestIdentity.builder("junit-jupiter").uniqueId(uniqueId).build());

        fixture.execute();

        for (Map<String, Object> report : reports()) {
            assertThat(test(report)).containsEntry("uniqueId", uniqueId);
        }
    }

    @Test
    void shouldMaskSecretParameterThatIsShownWithoutItsName() {
        fixture.test.setParameters(new String[] {"user", "password"}, new Object[] {"joe-smith", "topsecret"});
        fixture.test.addTestAction(FlowReportFixture.step("read", context -> assertMasked("during the test")));
        identifyAs("joe-smith, topsecret");

        fixture.execute();

        assertThat(fixture.test.getTestResult().isSuccess()).isTrue();
        assertMasked("after the test");
    }

    @Test
    void shouldNotExposeSecretWhenReportIsSerializedWhileTestEnds() throws Exception {
        CountDownLatch masking = new CountDownLatch(1);
        CountDownLatch releaseMasking = new CountDownLatch(1);
        CountDownLatch secondMasking = new CountDownLatch(1);
        AtomicBoolean firstMasking = new AtomicBoolean(true);
        FlowReportFixture raced = new FlowReportFixture("raceTest");
        raced.context.setLogModifier(statement -> {
            if ("displayName=value".equals(statement)) {
                if (firstMasking.compareAndSet(true, false)) {
                    masking.countDown();
                    await(releaseMasking);
                } else {
                    secondMasking.countDown();
                }
            }
            return statement;
        });
        raced.test.setParameters(new String[] {"password"}, new Object[] {"topsecret"});
        raced.test.setTestIdentity(TestIdentity.builder("junit-jupiter").displayName("topsecret").build());
        raced.test.start(raced.context);

        TestFlowReporter.ReportEntry entry = raced.entry();
        CompletableFuture<String> report = CompletableFuture.supplyAsync(entry::toJson);
        assertThat(masking.await(5, TimeUnit.SECONDS)).isTrue();

        CompletableFuture<Void> end = CompletableFuture.runAsync(() -> raced.reporter.onTestEnd(raced.test));
        if (secondMasking.await(500, TimeUnit.MILLISECONDS)) {
            end.get(5, TimeUnit.SECONDS);
        }
        releaseMasking.countDown();

        assertThat(report.get(5, TimeUnit.SECONDS)).contains("\"displayName\": \"****\"").doesNotContain("topsecret");
        end.get(5, TimeUnit.SECONDS);
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Timed out waiting for masking");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    @Test
    void shouldNotMaskWhenMaskingIsDisabled() {
        systemProperties.set("citrus.test.flow.report.mask", "false");
        identifyAs("password=topsecret");

        fixture.execute();

        for (Map<String, Object> report : reports()) {
            assertThat(test(report)).containsEntry("displayName", "password=topsecret");
        }
    }

    @Test
    void shouldIgnoreTestCaseThatCanNotTellItsIdentity() {
        DefaultTestCase broken = new DefaultTestCase() {
            @Override
            public TestIdentity getTestIdentity() {
                throw new CitrusRuntimeException("not known");
            }
        };
        broken.setName("broken");

        broken.execute(fixture.context);
        broken.finish(fixture.context);

        assertThat(broken.getTestResult().isSuccess()).isTrue();
        assertThat(fixture.reporter.getFlowReport().get("broken").orElseThrow().toJson()).doesNotContain("\"test\"");
    }

    private void identifyAs(String displayName) {
        fixture.test.setTestIdentity(TestIdentity.builder("junit-jupiter")
                .displayName(displayName)
                .uniqueId("[engine:junit-jupiter]/[invocation:" + displayName + "]")
                .build());
    }

    private void assertMasked(String when) {
        for (Map<String, Object> report : reports()) {
            assertThat(test(report)).as(when).containsEntry("displayName", "joe-smith, ****");
        }
    }

    private List<Map<String, Object>> reports() {
        return List.of(fixture.json(), fixture.yaml());
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> test(Map<String, Object> report) {
        assertThat(report).containsKey("test");
        return (Map<String, Object>) report.get("test");
    }
}
