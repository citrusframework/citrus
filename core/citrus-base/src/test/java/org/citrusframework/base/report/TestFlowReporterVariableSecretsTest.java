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
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.dom.DOMSource;

import org.citrusframework.CitrusSettings;
import org.citrusframework.TestAction;
import org.citrusframework.actions.AbstractTestAction;
import org.citrusframework.actions.CreateVariablesAction;
import org.citrusframework.actions.EchoAction;
import org.citrusframework.actions.SendMessageAction;
import org.citrusframework.api.xml.StringSource;
import org.citrusframework.base.DefaultTestCase;
import org.citrusframework.condition.ActionCondition;
import org.citrusframework.container.Parallel;
import org.citrusframework.container.Sequence;
import org.citrusframework.container.Template;
import org.citrusframework.container.Wait;
import org.citrusframework.context.TestContext;
import org.citrusframework.context.TestContextFactory;
import org.citrusframework.endpoint.Endpoint;
import org.citrusframework.endpoint.EndpointComponent;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.message.DefaultMessage;
import org.citrusframework.message.Message;
import org.citrusframework.message.MessageAwareTestAction;
import org.citrusframework.message.MessageHeaders;
import org.citrusframework.util.TestUtils;
import org.citrusframework.variable.VariableExtractor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.parallel.Isolated;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.w3c.dom.Node;
import org.xml.sax.InputSource;
import uk.org.webcompere.systemstubs.jupiter.SystemStub;
import uk.org.webcompere.systemstubs.jupiter.SystemStubsExtension;
import uk.org.webcompere.systemstubs.properties.SystemProperties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.citrusframework.base.report.FlowReportFixture.step;
import static org.citrusframework.base.report.TestFlowReporterVariablesTest.details;
import static org.citrusframework.base.report.TestFlowReporterVariablesTest.set;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Secrets in test variables must not reach the flow report, also not when they travel to other steps.
 */
@Timeout(30)
@Isolated("Sets the JVM-wide flow report system properties")
@ExtendWith(SystemStubsExtension.class)
class TestFlowReporterVariableSecretsTest {

    @SystemStub
    private SystemProperties systemProperties;

    @Test
    void masksVariableByItsName() {
        FlowReportFixture fixture = new FlowReportFixture("name",
                set("password", "topsecret", "DB_SECRET_KEY", 123456, "user", "joe",
                        "link", "http://joe:topsecret@localhost/orders?password=topsecret&id=5")).execute();

        assertThat(details(fixture.action(0))).containsExactly("variables.password=****", "variables.DB_SECRET_KEY=****",
                "variables.user=joe", "variables.link=http://****@localhost/orders?password=****&id=5");
        assertThat(fixture.context.getVariable("password")).isEqualTo("topsecret");
        assertNotInReport(fixture, "topsecret", "123456");
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void masksVariableThatActionMarks(boolean before) {
        FlowReportFixture fixture = new FlowReportFixture("marked",
                new RecordingAction((recording, context) -> {
                    if (before) {
                        recording.maskVariable("${session}");
                    }
                    context.setVariable("session", "abc");
                    context.setVariable("other", "abc");
                    if (!before) {
                        recording.maskVariable("session");
                    }
                    recording.maskVariable("unknown");
                }),
                set("session", "not marked")).execute();

        assertThat(details(fixture.action(0))).containsExactly("variables.session=****", "variables.other=abc");
        assertThat(details(fixture.action(1))).containsExactly("variables.session=not marked");
    }

    @Test
    void remembersVariableThatActionMarks() {
        FlowReportFixture fixture = new FlowReportFixture("marked-later",
                new RecordingAction((recording, context) -> {
                    recording.maskVariable("session");
                    context.setVariable("session", "cookie-1");
                    context.setVariable("token", "cookie-2");
                    recording.maskVariable("token");
                }),
                echo("Session ${session}, token ${token}")).execute();

        assertThat(details(fixture.action(1))).containsExactly("message=Session ****, token ****");
    }

    @Test
    void acceptsMarkOutsideOfTest() {
        RecordingAction action = new RecordingAction((recording, context) -> recording.maskVariable("session"));

        action.execute(TestContextFactory.newInstance().getObject());

        assertThat(action.getTestActionDetails()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{\"user\": \"joe\", \"password\": \"top-1\"}",
        "<login><user>joe</user><password>top-1</password></login>",
        "user=joe&password=top-1"
    })
    void masksValueThatIsMaskedInMessage(String payload) {
        FlowReportFixture fixture = new FlowReportFixture("message",
                new MessageAction(new DefaultMessage(payload), "login", "joe", "credential", "top-1", "elsewhere", "xyz")).execute();

        assertThat(details(fixture.action(0)))
                .containsExactly("variables.login=joe", "variables.credential=****", "variables.elsewhere=xyz");
    }

    @Test
    void masksValueThatIsMaskedInHeadersOfNestedStep() {
        Message message = new DefaultMessage("hello").setHeader("X-Secret-Key", "abcdef").setHeader("operation", "create");
        message.addHeaderData("<password>uvwxyz</password>");
        FlowReportFixture fixture = new FlowReportFixture("headers",
                new Sequence.Builder().actions(
                        new MessageAction(message, "a", "abcdef", "b", "create", "c", "uvwxyz"), echo("abcdef create uvwxyz")).build()).execute();

        assertThat(details(fixture.action(0).getActions().get(0)))
                .containsExactly("variables.a=****", "variables.b=create", "variables.c=****");
        assertThat(details(fixture.action(0).getActions().get(1))).containsExactly("message=**** create ****");
    }

    @Test
    void keepsRestOfPayloadThatHasSecret() {
        String payload = "{\"user\": \"joe\", \"password\": \"topsecret\"}";
        FlowReportFixture fixture = new FlowReportFixture("payload",
                new MessageAction(new DefaultMessage(payload), "body", payload),
                echo("Received " + payload)).execute();

        assertThat(details(fixture.action(0))).containsExactly("variables.body={\"user\": \"joe\", \"password\": \"****\"}");
        assertThat(details(fixture.action(1))).singleElement().asString().contains("\"user\": \"joe\"");
    }

    @Test
    void masksValueOfPayloadThatIsAStream() {
        InputStream stream = new ByteArrayInputStream("{\"password\": \"topsecret\"}".getBytes(StandardCharsets.UTF_8));
        FlowReportFixture fixture = new FlowReportFixture("stream",
                new MessageAction(new DefaultMessage(stream), "a", "1", "b", "topsecret")).execute();

        assertThat(details(fixture.action(0))).containsExactly("variables.a=1", "variables.b=****");
        assertNotInReport(fixture, "topsecret");
    }

    @Test
    void doesNotReadPayloadThatCanBeReadOnlyOnce() {
        ByteArrayInputStream stream = new ByteArrayInputStream(new byte[10]);
        Message readOnce = new DefaultMessage("") {
            @Override
            public Object getPayload() {
                return stream;
            }
        }.setHeader("password", "topsecret");
        FlowReportFixture fixture = new FlowReportFixture("read-once",
                new MessageAction(readOnce, "a", "1", "b", "topsecret"),
                step("read", context -> assertThat(stream.available()).isEqualTo(10))).execute();

        assertThat(fixture.action(1).isSuccess()).isTrue();
        assertThat(details(fixture.action(0))).containsExactly("variables.a=****", "variables.b=****");
    }

    @Test
    void masksAllVariablesWhenPayloadIsNotReadable() {
        InputStream broken = new InputStream() {
            @Override
            public int read() throws IOException {
                throw new IOException("Connection closed");
            }
        };
        FlowReportFixture fixture = new FlowReportFixture("broken",
                new MessageAction(new DefaultMessage(broken).setHeader("password", "topsecret"), "a", "1", "b", "topsecret")).execute();

        assertThat(details(fixture.action(0))).containsExactly("variables.a=****", "variables.b=****");
    }

    @Test
    void masksAllVariablesWhenHeaderIsNotReadable() {
        Message message = new DefaultMessage("password=topsecret").setHeader("broken", new Unreadable());
        FlowReportFixture fixture = new FlowReportFixture("broken-header",
                new MessageAction(message, "a", "1", "credential", "topsecret"), echo("${credential}")).execute();

        assertThat(details(fixture.action(0))).containsExactly("variables.a=****", "variables.credential=****");
        assertThat(details(fixture.action(1))).containsExactly("message=****");
    }

    @Test
    void masksValueOfXmlSource() throws Exception {
        String xml = "<login><user>joe</user><password>topsecret</password></login>";
        Node document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
        FlowReportFixture fixture = new FlowReportFixture("xml-source",
                new MessageAction(new DefaultMessage(new StringSource(xml)), "a", "joe", "b", "topsecret"),
                new MessageAction(new DefaultMessage(new DOMSource(document)), "a", "joe", "b", "topsecret")).execute();

        assertThat(details(fixture.action(0))).containsExactly("variables.a=joe", "variables.b=****");
        assertThat(details(fixture.action(1))).containsExactly("variables.a=joe", "variables.b=****");
    }

    @Test
    void ignoresGeneratedHeadersOfMessage() {
        Message message = new DefaultMessage("password=123",
                Map.of(MessageHeaders.ID, "00001230", MessageHeaders.TIMESTAMP, 1231231230L));
        FlowReportFixture fixture = new FlowReportFixture("generated", new MessageAction(message, "code", "123")).execute();

        assertThat(details(fixture.action(0))).containsExactly("variables.code=****");
    }

    @Test
    void masksValueInParallelStepThatEndsFirst() {
        CountDownLatch extracted = new CountDownLatch(1);
        CountDownLatch shown = new CountDownLatch(1);
        MessageAction receive = new MessageAction(new DefaultMessage("password=topsecret"), "credential", "topsecret") {
            @Override
            public void execute(TestContext context) {
                super.execute(context);
                extracted.countDown();
                await(shown);
            }
        };
        Sequence other = new Sequence.Builder().actions(
                step("wait", context -> await(extracted)), echo("${credential}"), step("done", context -> shown.countDown())).build();
        FlowReportFixture fixture = new FlowReportFixture("parallel", new Parallel.Builder().actions(receive, other).build()).execute();

        assertThat(fixture.action(0).isSuccess()).isTrue();
        assertThat(fixture.json().toString()).contains("name=message, value=****");
        assertNotInReport(fixture, "value=topsecret");
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void remembersVariableThatActionMarksWithoutStep(boolean before) {
        RecordingAction query = new RecordingAction((recording, context) -> {
            if (before) {
                recording.maskVariable("session");
            }
            context.setVariable("session", "cookie-1");
            if (!before) {
                recording.maskVariable("session");
            }
        });
        FlowReportFixture fixture = new FlowReportFixture("wait",
                new Wait.Builder<>().condition(new ActionCondition(query)).build(), echo("Session ${session}")).execute();

        assertThat(fixture.action(0).isSuccess()).isTrue();
        assertThat(details(fixture.action(0))).noneMatch(detail -> detail.startsWith("variables."));
        assertThat(details(fixture.action(1))).containsExactly("message=Session ****");
    }

    @Test
    void doesNotRememberEarlierValueOfVariableThatActionMarksWithoutStep() {
        RecordingAction query = new RecordingAction((recording, context) -> {
            recording.maskVariable("session");
            context.setVariable("session", "cookie-1");
        });
        FlowReportFixture fixture = new FlowReportFixture("wait-earlier",
                new Wait.Builder<>().condition(new ActionCondition(query)).build(), echo("nothing but ${session}"));
        fixture.test.setVariableDefinitions(Map.of("session", "nothing"));
        fixture.execute();

        assertThat(details(fixture.action(1))).containsExactly("message=nothing but ****");
    }

    @Test
    void masksValueThatSendActionExtracts() {
        FlowReportFixture fixture = new FlowReportFixture("send",
                new SendMessageAction.Builder().endpoint(mock(Endpoint.class)).message(new DefaultMessage("hello").setHeader("password", "topsecret"))
                        .process((VariableExtractor) (message, context) -> {
                            context.setVariable("credential", message.getHeader("password"));
                            throw new CitrusRuntimeException("Extraction failed");
                        }).build());
        fixture.test.addFinalAction(echo("${credential}"));
        fixture.execute();

        assertThat(fixture.action(0).isFailed()).isTrue();
        assertThat(details(fixture.action(0))).contains("variables.credential=****");
        assertThat(details(fixture.entry().getFinalActions().get(0))).containsExactly("message=****");
    }

    @Test
    void remembersTextOfObjectWithNameOfSecret() {
        FlowReportFixture fixture = new FlowReportFixture("object",
                set("password", List.of("hunter22"), "secretStream", new ByteArrayInputStream(new byte[10]), "secretKey", new Unreadable()),
                echo("${password} ${globalPassword}"),
                step("read", context -> assertThat(context.getVariable("secretStream", ByteArrayInputStream.class).available()).isEqualTo(10)));
        fixture.context.setVariable("globalPassword", Map.of("key", "global-1"));
        fixture.execute();

        assertThat(details(fixture.action(0))).isEmpty();
        assertThat(details(fixture.action(1))).containsExactly("message=**** ****");
        assertThat(fixture.action(2).isSuccess()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void startsTestWithVariableThatHasNoText(boolean enabled) {
        systemProperties.set("citrus.test.flow.report.enabled", String.valueOf(enabled));
        boolean[] executed = new boolean[1];
        FlowReportFixture fixture = new FlowReportFixture("unreadable", step("check", context -> executed[0] = true));
        fixture.context.setVariable("password", new Unreadable());
        fixture.context.setVariable("secret", new StringBuilder("topsecret"));
        fixture.context.setVariable("number", new UnreadableText());
        fixture.execute();

        assertThat(executed[0]).isTrue();
        assertThat(fixture.test.getTestResult().isSuccess()).isTrue();
    }

    @Test
    void collectsNoSecretsWhenReportIsDisabled() {
        systemProperties.set("citrus.test.flow.report.enabled", "false");
        List<String> collected = new ArrayList<>();
        FlowReportFixture fixture = new FlowReportFixture("disabled", set("password", "topsecret"),
                step("check", context -> collected.addAll(reporterOf(context).secretsOf(TestUtils.getTestId(context)))));
        fixture.context.setVariable("globalPassword", "global-1");
        fixture.execute();

        assertThat(fixture.test.getTestResult().isSuccess()).isTrue();
        assertThat(collected).isEmpty();
    }

    @Test
    void masksNothingWhenLogModifierIsDisabled() {
        systemProperties.set("citrus.logger.modifier", "false");
        FlowReportFixture fixture = new FlowReportFixture("no-modifier",
                new RecordingAction((recording, context) -> {
                    recording.maskVariable("session");
                    context.setVariable("session", "cookie-1");
                }),
                new MessageAction(new DefaultMessage("password=topsecret").setHeader("broken", new Unreadable()), "copy", "topsecret"),
                echo("${session} ${copy}")).execute();

        assertThat(details(fixture.action(0))).containsExactly("variables.session=cookie-1");
        assertThat(details(fixture.action(1))).containsExactly("variables.copy=topsecret");
        assertThat(details(fixture.action(2))).containsExactly("message=cookie-1 topsecret");
    }

    @Test
    void replacesKnownSecretInLaterSteps() {
        Template template = new Template.Builder().templateName("login").parameter("key", "${password}").actions(echo("${key}")).build();
        FlowReportFixture fixture = new FlowReportFixture("later",
                new CreateVariablesAction.Builder().variable("user", "joe").variable("password", "topsecret").build(),
                new CreateVariablesAction.Builder().variable("basic", "${user}:${password}").build(),
                echo("Login with ${password}"),
                template,
                new SendMessageAction.Builder().endpoint("test://localhost/${password}").message(new DefaultMessage("hello")).build());
        EndpointComponent component = mock(EndpointComponent.class);
        when(component.createEndpoint(anyString(), any())).thenReturn(mock(Endpoint.class));
        fixture.context.getReferenceResolver().bind("test", component);
        fixture.execute();

        assertThat(details(fixture.action(1))).containsExactly("variables.basic=joe:****");
        assertThat(details(fixture.action(2))).containsExactly("message=Login with ****");
        assertThat(details(fixture.action(3))).containsExactly("variables.key=****");
        assertThat(details(fixture.action(3).getActions().get(0))).containsExactly("message=****");
        assertThat(details(fixture.action(4))).contains("endpoint.uri=test://localhost/****");
    }

    @Test
    void replacesSecretsThatNoStepHasSet() {
        FlowReportFixture fixture = new FlowReportFixture("no-step",
                echo("${globalPassword} ${testPassword} ${parameterPassword}"));
        fixture.context.setVariable("globalPassword", "global-1");
        fixture.test.setVariableDefinitions(Map.of("testPassword", "test-1"));
        fixture.test.setParameters(new String[] {"parameterPassword"}, new Object[] {"parameter-1"});
        fixture.execute();

        assertThat(details(fixture.action(0))).containsExactly("message=**** **** ****");
    }

    @Test
    void doesNotRememberShortValues() {
        FlowReportFixture fixture = new FlowReportFixture("short",
                set("password", "true", "secret", "      "), echo("It is true,       isn't it?")).execute();

        assertThat(details(fixture.action(0))).containsExactly("variables.password=****", "variables.secret=****");
        assertThat(details(fixture.action(1))).containsExactly("message=It is true,       isn't it?");
    }

    @Test
    void forgetsSecretsAfterTest() {
        List<Set<String>> live = new ArrayList<>();
        FlowReportFixture fixture = new FlowReportFixture("forget", set("password", "topsecret"), step("check", context -> {
            live.add(reporterOf(context).secretsOf(TestUtils.getTestId(context)));
            assertThat(live.get(0)).containsExactly("topsecret");
        })).execute();

        assertThat(fixture.action(1).isSuccess()).isTrue();
        assertThat(live.get(0)).isEmpty();
    }

    @Test
    void doesNotReplaceSecretOfOtherTestThatRunsAtTheSameTime() {
        FlowReportFixture outer = new FlowReportFixture("same-name", set("password", "topsecret"));
        DefaultTestCase inner = new DefaultTestCase();
        inner.setName("same-name");
        inner.addTestAction(echo("topsecret"));
        TestContext innerContext = TestContextFactory.newInstance().getObject();
        innerContext.setVariable(CitrusSettings.getTestIdVariable(), TestUtils.getTestId(inner));
        innerContext.getTestListeners().addTestListener(outer.reporter);
        innerContext.getTestActionListeners().addTestActionListener(outer.reporter);
        String[] seen = new String[1];
        outer.test.addTestAction(step("other test", context -> {
            inner.execute(innerContext);
            seen[0] = details(outer.reporter.getFlowReport().get("same-name").orElseThrow().getActions().get(0)).get(0);
            inner.finish(innerContext);
        }));
        outer.test.addTestAction(echo("topsecret"));
        outer.execute();

        assertThat(seen[0]).isEqualTo("message=topsecret");
        assertThat(details(outer.action(2))).containsExactly("message=****");
    }

    @Test
    void replacesSecretsWhenVariablesAreNotShown() {
        systemProperties.set("citrus.test.flow.report.variables", "false");
        FlowReportFixture fixture = new FlowReportFixture("not-shown",
                set("password", "topsecret"),
                new MessageAction(new DefaultMessage("password=fromMessage"), "copy", "fromMessage"),
                echo("${password} ${copy}")).execute();

        assertThat(details(fixture.action(0))).isEmpty();
        assertThat(details(fixture.action(2))).containsExactly("message=**** ****");
    }

    @Test
    void masksNothingWhenMaskingIsDisabled() {
        systemProperties.set("citrus.test.flow.report.mask", "false");
        FlowReportFixture fixture = new FlowReportFixture("no-mask",
                new RecordingAction((recording, context) -> {
                    recording.maskVariable("session");
                    context.setVariable("session", "cookie-1");
                    context.setVariable("password", "topsecret");
                }),
                echo("${session} ${password}")).execute();

        assertThat(details(fixture.action(0))).containsExactly("variables.session=cookie-1", "variables.password=topsecret");
        assertThat(details(fixture.action(1))).containsExactly("message=cookie-1 topsecret");
    }

    @Test
    @Timeout(15)
    void masksLongValuesFast() {
        String text = "//a:b ".repeat(170_000);
        FlowReportFixture fixture = new FlowReportFixture("fast", set("password", "topsecret"),
                new MessageAction(new DefaultMessage(text + "password=topsecret"), "text", text, "uri", "http://a?" + "//a:b".repeat(200_000))).execute();

        assertThat(fixture.action(1).isSuccess()).isTrue();
        assertThat(fixture.action(1).getDetails()).hasSize(2)
                .allSatisfy(detail -> assertThat(detail.getValue()).endsWith("... (truncated)"));
    }

    private static void await(CountDownLatch latch) {
        try {
            assertThat(latch.await(10, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException e) {
            throw new CitrusRuntimeException("Interrupted", e);
        }
    }

    private static TestFlowReporter reporterOf(TestContext context) {
        return (TestFlowReporter) context.getTestActionListeners().getTestActionListeners().get(0);
    }

    private static void assertNotInReport(FlowReportFixture fixture, String... secrets) {
        assertThat(List.of(fixture.json().toString(), fixture.yaml().toString())).allSatisfy(report ->
                assertThat(report).doesNotContain(secrets));
    }

    private static EchoAction echo(String message) {
        return new EchoAction.Builder().message(message).build();
    }

    /** An object without a text. */
    private static class Unreadable {
        @Override
        public String toString() {
            throw new UnsupportedOperationException("No text");
        }
    }

    private static final class UnreadableText extends Number {
        @Override
        public int intValue() {
            return 0;
        }

        @Override
        public long longValue() {
            return 0;
        }

        @Override
        public float floatValue() {
            return 0;
        }

        @Override
        public double doubleValue() {
            return 0;
        }

        @Override
        public String toString() {
            throw new UnsupportedOperationException("No text");
        }
    }

    private static class RecordingAction extends AbstractTestAction {
        private final BiConsumer<TestActionDetails.Recording, TestContext> logic;

        private RecordingAction(BiConsumer<TestActionDetails.Recording, TestContext> logic) {
            this.logic = logic;
        }

        @Override
        public void doExecute(TestContext context) {
            logic.accept(reportDetails(), context);
        }
    }

    /** Exchanges a message and sets variables, like a receive action that extracts values. */
    private static class MessageAction implements TestAction, MessageAwareTestAction {
        private final Message message;
        private final Object[] variables;

        private MessageAction(Message message, Object... variables) {
            this.message = message;
            this.variables = variables;
        }

        @Override
        public void execute(TestContext context) {
            set(variables).execute(context);
        }

        @Override
        public Optional<Message> getMessage() {
            return Optional.of(message);
        }
    }
}
