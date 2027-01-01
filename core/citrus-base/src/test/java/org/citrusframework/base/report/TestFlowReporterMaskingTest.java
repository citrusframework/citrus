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

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.citrusframework.ReceivedMessageAware;
import org.citrusframework.TestAction;
import org.citrusframework.TestActionBuilder;
import org.citrusframework.TestCase;
import org.citrusframework.TestResource;
import org.citrusframework.TestResourceAware;
import org.citrusframework.TestResult;
import org.citrusframework.TestResultInstanceProvider;
import org.citrusframework.base.DefaultTestCase;
import org.citrusframework.container.Sequence;
import org.citrusframework.container.SequenceBeforeTest;
import org.citrusframework.context.TestContext;
import org.citrusframework.context.TestContextFactory;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.exceptions.TestCaseFailedException;
import org.citrusframework.log.LogMessageModifier;
import org.citrusframework.message.DefaultMessage;
import org.citrusframework.message.Message;
import org.citrusframework.message.MessageAwareTestAction;
import org.citrusframework.report.TestResults;
import org.citrusframework.validation.DefaultTextEqualsMessageValidator;
import org.citrusframework.validation.context.DefaultMessageValidationContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Isolated;
import org.yaml.snakeyaml.Yaml;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import uk.org.webcompere.systemstubs.jupiter.SystemStub;
import uk.org.webcompere.systemstubs.jupiter.SystemStubsExtension;
import uk.org.webcompere.systemstubs.properties.SystemProperties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Secrets must not reach the flow report, neither as JSON nor as YAML.
 */
@Isolated("Sets the JVM-wide flow report and log modifier system properties")
@ExtendWith(SystemStubsExtension.class)
class TestFlowReporterMaskingTest {

    private static final String MASK_PROPERTY = "citrus.test.flow.report.mask";

    @SystemStub
    private SystemProperties systemProperties;

    @TempDir
    private Path reportDirectory;

    private final TestFlowReporter reporter = new TestFlowReporter();
    private final TestContext context = TestContextFactory.newInstance().getObject();
    private final DefaultTestCase test = new DefaultTestCase();

    TestFlowReporterMaskingTest() {
        test.setName("maskingTest");
        context.getTestListeners().addTestListener(reporter);
        context.getTestActionListeners().addTestActionListener(reporter);
    }

    @Test
    void shouldMaskPayload() {
        Message message = new DefaultMessage("{\"user\": \"joe\", \"password\": \"topsecret\"}");

        run(new MessageAction(message));

        assertPayload("/actions/0", "{\"user\": \"joe\", \"password\": \"****\"}");
        assertThat(message.getPayload(String.class)).contains("topsecret");
    }

    @Test
    void shouldMaskXmlPayload() {
        run(new MessageAction(new DefaultMessage("<login><user>joe</user><password>topsecret</password></login>")));

        assertPayload("/actions/0", "<login><user>joe</user><password>****</password></login>");
    }

    @Test
    void shouldMaskTextPayloadGivenAsBytes() {
        run(new MessageAction(new DefaultMessage("{\"user\": \"j\u00f6\", \"password\": \"topsecret\"}".getBytes(StandardCharsets.UTF_8))));

        assertThat(decode(json().at("/actions/0/message/payload"))).isEqualTo("{\"user\": \"j\u00f6\", \"password\": \"****\"}");
        assertNotInReport("topsecret");
    }

    @Test
    void shouldMaskTextPayloadInOtherCharset() {
        run(new MessageAction(new DefaultMessage("{\"user\": \"j\u00f6\", \"password\": \"topsecret\"}".getBytes(StandardCharsets.ISO_8859_1))));

        assertThat(Base64.getDecoder().decode(json().at("/actions/0/message/payload").asString()))
                .isEqualTo("{\"user\": \"j\u00f6\", \"password\": \"****\"}".getBytes(StandardCharsets.ISO_8859_1));
    }

    @Test
    void shouldLeaveBinaryPayloadAlone() {
        byte[] binary = new byte[300];
        for (int i = 0; i < binary.length; i++) {
            binary[i] = (byte) i;
        }
        System.arraycopy("password=topsecret".getBytes(StandardCharsets.US_ASCII), 0, binary, 200, 18);

        run(new MessageAction(new DefaultMessage(binary)));

        assertThat(Base64.getDecoder().decode(json().at("/actions/0/message/payload").asString())).isEqualTo(binary);
    }

    @Test
    void shouldMaskHeadersByTheirName() {
        Message message = new DefaultMessage("hello")
                .setHeader("password", "top,secret")
                .setHeader("X-Url", "http://localhost/login?user=joe&password=inurl")
                .setHeader("user", "joe")
                .setHeader("count", 5)
                .setHeader("nothing", null)
                .addHeaderData("<header><secret>inheaderdata</secret></header>");

        run(new MessageAction(message));

        for (JsonNode report : reports()) {
            assertThat(header(report, "password")).isEqualTo("****");
            assertThat(header(report, "X-Url")).as("same as in the log output").isEqualTo("****");
            assertThat(header(report, "user")).isEqualTo("joe");
            assertThat(header(report, "count")).isEqualTo("5");
            assertThat(header(report, "nothing")).isEqualTo("null");
            assertThat(decode(report.at("/actions/0/message/headerData/0"))).isEqualTo("<header><secret>****</secret></header>");
        }
        assertThat(message.getHeader("password")).isEqualTo("top,secret");
    }

    @Test
    void shouldUseCustomModifierWhenBeforeTestRuns() {
        context.setLogModifier(statement -> statement.replace("topsecret", "<hidden>"));
        context.setBeforeTest(List.of(new SequenceBeforeTest()));

        run(new MessageAction(new DefaultMessage("topsecret")));

        assertPayload("/actions/0", "<hidden>");
    }

    @Test
    void shouldUseHeaderMaskingOfCustomModifier() {
        context.setLogModifier(new LogMessageModifier() {
            @Override
            public String mask(String statement) {
                return statement;
            }

            @Override
            public Map<String, Object> maskHeaders(Message message) {
                return Map.of("Authorization", "<token>");
            }
        });

        run(new MessageAction(new DefaultMessage("hello").setHeader("Authorization", "Bearer abc").setHeader("internal", "xyz")));

        for (JsonNode report : reports()) {
            assertThat(header(report, "Authorization")).isEqualTo("<token>");
        }
        assertNotInReport("Bearer abc", "xyz");
    }

    @Test
    void shouldMaskErrorAndValidationValuesOfFailedAction() {
        CitrusRuntimeException failure = new CitrusRuntimeException("Login failed:\npassword=topsecret");
        test.addTestAction(builder(new ReceiveAction("{\"password\": \"expectedsecret\"}", "{\"password\": \"actualsecret\"}", failure)));

        runFailing();

        for (JsonNode report : reports()) {
            assertThat(report.at("/actions/0/error").asString().strip()).isEqualTo("Login failed:\npassword=****");
            assertThat(report.at("/actions/0/expected").asString().strip()).isEqualTo("{\"password\": \"****\"}");
            assertThat(report.at("/actions/0/actual").asString().strip()).isEqualTo("{\"password\": \"****\"}");
            assertThat(report.at("/result/errorMessage").asString().strip()).isEqualTo("Login failed:\npassword=****");
            assertThat(report.at("/result/cause").asString().strip())
                    .isEqualTo(CitrusRuntimeException.class.getName() + ": Login failed:\npassword=****");
        }
        assertNotInReport("topsecret", "expectedsecret", "actualsecret");
        assertThat(failure.getMessage()).contains("topsecret");
        assertThat(test.getTestResult().getErrorMessage()).contains("topsecret");
    }

    @Test
    void shouldMaskStructuredMessageWithinCause() {
        test.addTestAction(builder(failing(new CitrusRuntimeException("{\"password\": \"topsecret\"}"))));

        runFailing();

        for (JsonNode report : reports()) {
            assertThat(report.at("/result/cause").asString().strip()).endsWith(": {\"password\": \"****\"}");
        }
        assertNotInReport("topsecret");
    }

    @Test
    void shouldMaskJsonThatValidationMessageQuotesInPart() {
        String received = "{ \"id\": 1, \"password\": \"topsecret\" }";
        test.addTestAction(builder(context -> new DefaultTextEqualsMessageValidator().validateMessage(
                new DefaultMessage(received), new DefaultMessage("{ \"id\": 2 }"), context, new DefaultMessageValidationContext())));

        runFailing();

        String expected = "Validation failed - message payload not equal at position 9 expected '2 }', but was '1, \"password\": \"****\"";
        for (JsonNode report : reports()) {
            assertThat(report.at("/actions/0/error").asString().strip()).isEqualTo(expected);
            assertThat(report.at("/result/errorMessage").asString().strip()).isEqualTo(expected);
            assertThat(report.at("/result/cause").asString().strip()).endsWith(": " + expected);
            assertThat(report.at("/result/failureStack").asString()).contains(expected + "\n\tat ");
        }
        assertNotInReport("topsecret");
        assertThat(test.getTestResult().getErrorMessage()).contains("topsecret");
    }

    @Test
    void shouldMaskNestedActions() {
        Sequence sequence = new Sequence.Builder()
                .actions(new MessageAction(new DefaultMessage("{\"password\": \"insequence\"}")),
                        failing(new CitrusRuntimeException("password=innested")))
                .build();
        test.addTestAction(builder(sequence));

        runFailing();

        assertPayload("/actions/0/actions/0", "{\"password\": \"****\"}");
        assertNotInReport("insequence", "innested");
    }

    @Test
    void shouldMaskParametersByTheirName() {
        context.getReferenceResolver().bind("parameters", new ParametersProvider(
                Map.of("password", "top,secret", "row", "user=joe,secret=inrow", "display", "[1] password=inbrackets")));

        run(new MessageAction(new DefaultMessage("hello")));

        for (JsonNode report : reports()) {
            assertThat(report.at("/result/parameters").valueStream()
                    .map(parameter -> parameter.at("/name").asString() + ":" + parameter.at("/value").asString()))
                    .containsExactlyInAnyOrder("password:****", "row:user=joe,secret=****", "display:[1] password=****");
        }
        assertThat(test.getTestResult().getParameters()).containsEntry("password", "top,secret");
    }

    @Test
    void shouldMaskResourcesAndTheirOutputFile() throws IOException {
        systemProperties.set("citrus.test.flow.report.history", "false");
        reporter.setReportDirectory(reportDirectory.toString());

        run(new ResourceAction());
        TestResults results = new TestResults();
        results.addResult(test.getTestResult());
        reporter.generate(results);

        for (JsonNode report : reports()) {
            assertThat(report.at("/integrations/0/error").asString().strip()).isEqualTo("password=****");
            assertThat(report.at("/integrations/0/outputTail").asString().strip())
                    .isEqualTo("[INFO] starting\npassword=****\ndone");
        }
        assertThat(reportDirectory.resolve("maskingTest-integration-service.log"))
                .hasContent("[INFO] starting\npassword=****\ndone");
        assertThat(Files.readString(reportDirectory.resolve("maskingTest-flow.json"))).doesNotContain("inoutput");
    }

    @Test
    void shouldMaskTestName() {
        test.setName("login (password=inname, 2)");

        run(new MessageAction(new DefaultMessage("hello")));

        for (JsonNode report : reports()) {
            assertThat(report.at("/name").asString()).isEqualTo("login (password=****, 2)");
            assertThat(report.at("/result/name").asString()).isEqualTo("login (password=****, 2)");
        }
    }

    @Test
    void shouldKeepReportsValidWhateverTheModifierReturns() {
        context.setLogModifier(statement -> statement.replace("topsecret", "\"quoted\" \\ '{' \n- x: |"));

        test.addTestAction(builder(failing(new CitrusRuntimeException("topsecret"))));
        runFailing();

        for (JsonNode report : reports()) {
            assertThat(report.at("/actions/0/error").asString().strip()).isEqualTo("\"quoted\" \\ '{' \n- x: |");
        }
    }

    @Test
    void shouldNotWriteValuesThatCannotBeMasked() {
        context.setLogModifier(statement -> {
            throw new IllegalStateException("broken modifier");
        });
        test.addTestAction(builder(new MessageAction(new DefaultMessage("topsecret").setHeader("header", "inheader"))));
        test.addTestAction(builder(failing(new CitrusRuntimeException("inerror"))));

        runFailing();

        assertPayload("/actions/0", "****");
        for (JsonNode report : reports()) {
            assertThat(header(report, "header")).isEqualTo("****");
            assertThat(report.at("/actions/1/error").asString().strip()).isEqualTo("****");
            assertThat(report.at("/result/cause").asString().strip()).isEqualTo("****");
        }
        assertNotInReport("topsecret", "inheader", "inerror");
    }

    @Test
    void shouldNotWriteValuesThatTheModifierDrops() {
        context.setLogModifier(statement -> null);

        run(new MessageAction(new DefaultMessage("topsecret")));

        assertPayload("/actions/0", "****");
    }

    @Test
    void shouldMaskWithDefaultModifierWhenContextHasNone() {
        context.setLogModifier(null);

        run(new MessageAction(new DefaultMessage("password=topsecret")));

        assertPayload("/actions/0", "password=****");
    }

    @Test
    void shouldNotMaskWhenDisabled() {
        systemProperties.set(MASK_PROPERTY, "false");

        run(new MessageAction(new DefaultMessage("password=topsecret").setHeader("password", "inheader")));

        assertPayload("/actions/0", "password=topsecret");
        for (JsonNode report : reports()) {
            assertThat(header(report, "password")).isEqualTo("inheader");
        }
    }

    @Test
    void shouldNotMaskWhenLogModifierIsDisabled() {
        systemProperties.set("citrus.logger.modifier", "false");

        run(new MessageAction(new DefaultMessage("password=topsecret")));

        assertPayload("/actions/0", "password=topsecret");
    }

    @Test
    void shouldReadStreamPayload() {
        run(new MessageAction(new DefaultMessage(new ByteArrayInputStream("password=topsecret".getBytes(StandardCharsets.UTF_8)))));

        assertThat(decode(json().at("/actions/0/message/payload"))).isEqualTo("password=****");
    }

    @Test
    void shouldUseCustomModifierWhenTestCannotBeLoaded() {
        context.setLogModifier(statement -> statement.replace("topsecret", "<hidden>"));

        context.handleError("loading topsecret", "org.example", "Failed to load test case", new CitrusRuntimeException("cause"));

        JsonNode json = JsonMapper.shared().readTree(reporter.getJsonReport()).at("/0");
        JsonNode yaml = JsonMapper.shared().valueToTree(((List<?>) new Yaml().load(reporter.getYamlReport())).get(0));
        for (JsonNode report : List.of(json, yaml)) {
            assertThat(report.at("/name").asString()).isEqualTo("loading <hidden>");
        }
    }

    private void run(TestAction action) {
        test.addTestAction(builder(action));
        test.execute(context);
        test.finish(context);
        assertThat(test.getTestResult().isSuccess()).isTrue();
    }

    private void runFailing() {
        assertThatThrownBy(() -> test.execute(context)).isInstanceOf(TestCaseFailedException.class);
        test.finish(context);
    }

    private static TestActionBuilder<?> builder(TestAction action) {
        return () -> action;
    }

    private static TestAction failing(RuntimeException failure) {
        return context -> {
            throw failure;
        };
    }

    private void assertPayload(String action, String expected) {
        assertThat(decode(json().at(action + "/message/payload"))).isEqualTo(expected);
        assertThat(yaml().at(action + "/message/payload").asString().strip()).isEqualTo(expected);
    }

    /** Searches both reports, including the Base64 encoded values of the JSON report. */
    private void assertNotInReport(String... secrets) {
        List<String> values = new ArrayList<>();
        for (JsonNode report : reports()) {
            report.findParents("payload").forEach(message -> values.add(decode(message.at("/payload"))));
            values.add(report.toString());
        }
        assertThat(String.join("\n", values)).doesNotContain(secrets);
    }

    private static String header(JsonNode report, String name) {
        return report.at("/actions/0/message/headers").valueStream()
                .filter(header -> name.equals(header.at("/name").asString()))
                .map(header -> header.at("/value").asString())
                .findFirst()
                .orElseThrow();
    }

    private static String decode(JsonNode value) {
        try {
            return new String(Base64.getDecoder().decode(value.asString()), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return value.asString();
        }
    }

    private List<JsonNode> reports() {
        return List.of(json(), yaml());
    }

    private JsonNode json() {
        return JsonMapper.shared().readTree(reporter.getJsonReport()).at("/0");
    }

    private JsonNode yaml() {
        Object entry = new Yaml().load(reporter.getFlowReport().get(test.getName()).orElseThrow().toYaml());
        return JsonMapper.shared().valueToTree(entry);
    }

    private record MessageAction(Message message) implements TestAction, MessageAwareTestAction {
        @Override
        public void execute(TestContext context) {
        }

        @Override
        public String getName() {
            return "message";
        }

        @Override
        public Optional<Message> getMessage() {
            return Optional.of(message);
        }
    }

    private record ReceiveAction(String expected, String actual, RuntimeException failure) implements TestAction, ReceivedMessageAware {
        @Override
        public void execute(TestContext context) {
            throw failure;
        }

        @Override
        public String getName() {
            return "receive";
        }

        @Override
        public Optional<Message> getControlMessage() {
            return Optional.of(new DefaultMessage(expected));
        }

        @Override
        public Optional<Message> getReceivedMessage() {
            return Optional.of(new DefaultMessage(actual));
        }

        @Override
        public Optional<String> getFailedValidator() {
            return Optional.of("validator");
        }
    }

    private static final class ResourceAction implements TestAction, TestResourceAware, TestResource {
        private static final String OUTPUT = "[INFO] starting\npassword=inoutput\ndone";

        @Override
        public void execute(TestContext context) {
        }

        @Override
        public String getName() {
            return "service";
        }

        @Override
        public List<TestResource> getTestResources() {
            return List.of(this);
        }

        @Override
        public Kind getKind() {
            return Kind.INTEGRATION;
        }

        @Override
        public String getId() {
            return "1";
        }

        @Override
        public String getStatus() {
            return "running";
        }

        @Override
        public String getError() {
            return "password=inoutput";
        }

        @Override
        public String getOutputTail(int lines) {
            return OUTPUT;
        }

        @Override
        public String getOutput() {
            return OUTPUT;
        }
    }

    private record ParametersProvider(Map<String, Object> parameters) implements TestResultInstanceProvider {
        @Override
        public TestResult createSuccess(TestCase testCase) {
            return TestResult.success(testCase.getName(), "Test", parameters);
        }

        @Override
        public TestResult createFailed(TestCase testCase, Throwable throwable) {
            return TestResult.failed(testCase.getName(), "Test", throwable, parameters);
        }

        @Override
        public TestResult createSkipped(TestCase testCase) {
            return TestResult.skipped(testCase.getName(), "Test", parameters);
        }
    }
}
