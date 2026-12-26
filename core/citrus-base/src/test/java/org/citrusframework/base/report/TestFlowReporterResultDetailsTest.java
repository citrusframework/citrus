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

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import org.citrusframework.TestActionBuilder;
import org.citrusframework.TestCase;
import org.citrusframework.TestCaseMetaInfo;
import org.citrusframework.TestResult;
import org.citrusframework.TestResultInstanceProvider;
import org.citrusframework.base.DefaultTestCase;
import org.citrusframework.context.TestContext;
import org.citrusframework.context.TestContextFactory;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.exceptions.TestCaseFailedException;
import org.citrusframework.exceptions.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Runs real test cases and checks the failure details and the test parameters of their flow reports.
 */
public class TestFlowReporterResultDetailsTest {

    private static final int MAX_STACK_BYTES = 64 * 1024;

    private final TestFlowReporter reporter = new TestFlowReporter();
    private final TestContext context = TestContextFactory.newInstance().getObject();
    private final DefaultTestCase test = new DefaultTestCase();

    @BeforeEach
    void setUp() {
        context.getTestListeners().addTestListener(reporter);
        context.getTestActionListeners().addTestActionListener(reporter);
        test.setName("detailsTest");
    }

    @Test
    void shouldWriteFailureTypeAndStackWithCausesAndSuppressed() {
        ValidationException failure = new ValidationException("outer", new IllegalStateException("root cause"));
        failure.addSuppressed(new IllegalArgumentException("cleanup failed"));

        runFailing(failure);

        assertThat(json().at("/failureType").asString()).isEqualTo(ValidationException.class.getName());
        assertThat(json().at("/cause").asString()).isEqualTo(failure.toString());
        for (String stack : List.of(json().at("/failureStack").asString(), yaml().at("/failureStack").asString())) {
            assertThat(stack)
                    .startsWith(ValidationException.class.getName() + ": outer")
                    .contains("\tat " + getClass().getName())
                    .contains("Suppressed: java.lang.IllegalArgumentException: cleanup failed")
                    .contains("Caused by: java.lang.IllegalStateException: root cause");
        }
        assertThat(yaml().at("/failureType").asString()).isEqualTo(ValidationException.class.getName());
    }

    @Test
    void shouldNotWriteFailureDetailsForSuccessfulTest() {
        runSuccessful();

        assertThat(json().has("failureType")).isFalse();
        assertThat(json().has("failureStack")).isFalse();
    }

    @Test
    void shouldMaskSecretsInStackAndKeepFrames() {
        runFailing(new CitrusRuntimeException("login failed password=topsecret",
                new IllegalStateException("denied secret=hidden")));

        for (JsonNode result : List.of(json(), yaml())) {
            assertThat(result.at("/failureStack").asString())
                    .doesNotContain("topsecret")
                    .doesNotContain("hidden")
                    .contains("login failed password=****")
                    .contains("denied secret=****")
                    .contains("\tat " + getClass().getName())
                    .contains("Caused by: java.lang.IllegalStateException");
        }
    }

    @Test
    void shouldMaskSecretsInStructuredMessage() {
        runFailing(new CitrusRuntimeException("{\n  \"user\": \"joe\",\n  \"password\": \"topsecret\"\n}"));

        assertThat(json().at("/failureStack").asString())
                .doesNotContain("topsecret")
                .contains("\"user\": \"joe\"")
                .contains("\tat " + getClass().getName());
    }

    @Test
    void shouldMaskStackWithLogModifierOfContext() {
        context.setLogModifier(statement -> statement.replace("joe", "<user>"));

        runFailing(new CitrusRuntimeException("no access for joe"));

        assertThat(json().at("/failureStack").asString()).contains("no access for <user>").doesNotContain("joe");
    }

    @Test
    void shouldNotWriteStackThatCannotBeMasked() {
        context.setLogModifier(statement -> {
            throw new IllegalStateException("broken modifier");
        });

        runFailing(new CitrusRuntimeException("password=topsecret"));

        assertThat(json().has("failureStack")).isFalse();
        assertThat(json().at("/failureType").asString()).isEqualTo(CitrusRuntimeException.class.getName());
    }

    @Test
    void shouldLimitStackAndKeepRootCause() {
        // characters of three bytes, so the limit is checked in bytes and not in characters
        runFailing(new CitrusRuntimeException("\u20ac".repeat(MAX_STACK_BYTES), new IllegalStateException("root cause")));

        String stack = json().at("/failureStack").asString();
        assertThat(stack.getBytes(StandardCharsets.UTF_8).length)
                .isLessThanOrEqualTo(MAX_STACK_BYTES)
                .isGreaterThan(MAX_STACK_BYTES - 100);
        assertThat(stack)
                .startsWith(CitrusRuntimeException.class.getName())
                .contains("truncated")
                .contains("Caused by: java.lang.IllegalStateException: root cause")
                .doesNotContain("\ufffd");
        assertThat(yaml().at("/failureStack").asString()).contains("root cause");
    }

    @Test
    void shouldKeepFailureDetailsOfRemoteResult() {
        test.start(context);
        test.setTestResult(TestResult.failed("detailsTest", "RemoteTest", new CitrusRuntimeException("local"))
                .withFailureType("org.example.RemoteException")
                .withFailureStack("remote stack"));
        test.finish(context);

        assertThat(json().at("/failureType").asString()).isEqualTo("org.example.RemoteException");
        assertThat(json().at("/failureStack").asString()).isEqualTo("remote stack");
    }

    @Test
    void shouldNotInventFailureDetailsWithoutCause() {
        test.start(context);
        test.setTestResult(TestResult.failed("detailsTest", "RemoteTest", "remote error")
                .withFailureType("org.example.RemoteException"));
        test.finish(context);

        assertThat(json().at("/failureType").asString()).isEqualTo("org.example.RemoteException");
        assertThat(json().has("failureStack")).isFalse();
    }

    @Test
    void shouldWriteParametersOfSuccessfulTestInOrder() {
        test.setParameters(new String[] { "zulu", "alpha", "mike" }, new Object[] { "z", 1, List.of("a", "b") });

        runSuccessful();

        assertParameters(Map.entry("zulu", "z"), Map.entry("alpha", "1"), Map.entry("mike", "[a, b]"));
    }

    @Test
    void shouldWriteParametersOfFailedTest() {
        test.setParameters(new String[] { "user" }, new Object[] { "joe" });

        runFailing(new CitrusRuntimeException("boom"));

        assertParameters(Map.entry("user", "joe"));
    }

    @Test
    void shouldWriteParametersAndStackOfTestFailedByTestEngine() {
        test.setParameters(new String[] { "user" }, new Object[] { "joe" });

        test.start(context);
        test.fail(new AssertionError("assertion in the test method"));
        test.finish(context);

        assertParameters(Map.entry("user", "joe"));
        assertThat(json().at("/failureStack").asString()).contains("assertion in the test method");
    }

    @Test
    void shouldSetParametersOfSkippedTest() {
        test.setParameters(new String[] { "user" }, new Object[] { "joe" });
        test.getMetaInfo().setStatus(TestCaseMetaInfo.Status.DISABLED);

        test.execute(context);

        assertThat(test.getTestResult().isSkipped()).isTrue();
        assertThat(test.getTestResult().getParameters()).containsExactly(Map.entry("user", "joe"));
    }

    @Test
    void shouldNotWriteParametersWhenTestHasNone() {
        runSuccessful();

        assertThat(json().has("parameters")).isFalse();
        assertThat(yaml().has("parameters")).isFalse();
    }

    @Test
    void shouldSurviveNullAndThrowingParameterValues() {
        Object throwing = new Object() {
            @Override
            public String toString() {
                throw new IllegalStateException("no text");
            }
        };
        Object nullText = new Object() {
            @Override
            public String toString() {
                return null;
            }
        };
        test.setParameters(new String[] { "throwing", "nullText", "last" }, new Object[] { throwing, nullText, "value" });
        test.start(context);
        test.getParameters().put("nothing", null);
        test.finish(context);

        assertThat(test.getTestResult().isSuccess()).isTrue();
        assertParameters(Map.entry("throwing", "<not available: java.lang.IllegalStateException>"),
                Map.entry("nullText", "null"), Map.entry("last", "value"), Map.entry("nothing", "null"));
    }

    @Test
    void shouldMaskParameters() {
        test.setParameters(new String[] { "password", "login", "map", "payload" }, new Object[] {
                "top,secret", "user=joe,secret=hidden", Map.of("password", "inmap"), "{\"password\": \"injson\"}" });

        runSuccessful();

        assertParameters(Map.entry("password", "****"), Map.entry("login", "user=joe,secret=****"),
                Map.entry("map", "{password=****"), Map.entry("payload", "{\"password\": \"****\"}"));
    }

    @Test
    void shouldLimitParameterValue() {
        test.setParameters(new String[] { "long" }, new Object[] { "x".repeat(100_000) });

        runSuccessful();

        String value = json().at("/parameters/0/value").asString();
        assertThat(value).hasSizeLessThanOrEqualTo(1024).startsWith("xxx").endsWith("(truncated)");
        assertThat(yaml().at("/parameters/0/value").asString()).isEqualTo(value);
    }

    @Test
    void shouldLeaveResultOfCustomProviderAsIs() {
        Object value = new Object();
        context.getReferenceResolver().bind("customProvider", new TestResultInstanceProvider() {
            @Override
            public TestResult createSuccess(TestCase testCase) {
                return TestResult.success(testCase.getName(), "Custom", Map.of("custom", value));
            }

            @Override
            public TestResult createFailed(TestCase testCase, Throwable throwable) {
                return TestResult.failed(testCase.getName(), "Custom", throwable);
            }

            @Override
            public TestResult createSkipped(TestCase testCase) {
                return TestResult.skipped(testCase.getName(), "Custom");
            }
        });
        test.setParameters(new String[] { "user" }, new Object[] { "joe" });

        runSuccessful();

        assertThat(test.getTestResult().getParameters()).containsExactly(Map.entry("custom", value));
    }

    private void runSuccessful() {
        test.execute(context);
        test.finish(context);
    }

    private void runFailing(RuntimeException failure) {
        test.addTestAction((TestActionBuilder<?>) () -> actionContext -> {
            throw failure;
        });
        assertThatThrownBy(() -> test.execute(context)).isInstanceOf(TestCaseFailedException.class);
        test.finish(context);
    }

    @SafeVarargs
    private void assertParameters(Map.Entry<String, String>... expected) {
        for (JsonNode result : List.of(json(), yaml())) {
            assertThat(result.at("/parameters").valueStream()
                    .map(parameter -> Map.entry(parameter.at("/name").asString(), parameter.at("/value").asString())))
                    .containsExactly(expected);
        }
    }

    private JsonNode json() {
        return JsonMapper.shared().readTree(reporter.getJsonReport()).at("/0/result");
    }

    private JsonNode yaml() {
        Object entry = new Yaml().load(reporter.getFlowReport().get("detailsTest").orElseThrow().toYaml());
        return JsonMapper.shared().valueToTree(entry).at("/result");
    }
}
