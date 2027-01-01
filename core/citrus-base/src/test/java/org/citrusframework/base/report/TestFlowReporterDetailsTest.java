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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.stream.IntStream;

import org.citrusframework.TestAction;
import org.citrusframework.TestActionDetail;
import org.citrusframework.TestActionDetailsAware;
import org.citrusframework.TestActionResult;
import org.citrusframework.TestActor;
import org.citrusframework.actions.AbstractTestAction;
import org.citrusframework.actions.CreateVariablesAction;
import org.citrusframework.actions.EchoAction;
import org.citrusframework.actions.ReceiveMessageAction;
import org.citrusframework.actions.SendMessageAction;
import org.citrusframework.container.Iterate;
import org.citrusframework.container.Parallel;
import org.citrusframework.container.RepeatOnErrorUntilTrue;
import org.citrusframework.container.SequenceBeforeTest;
import org.citrusframework.context.TestContext;
import org.citrusframework.endpoint.Endpoint;
import org.citrusframework.endpoint.EndpointComponent;
import org.citrusframework.endpoint.direct.DirectEndpoint;
import org.citrusframework.endpoint.direct.DirectEndpointConfiguration;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.message.DefaultMessage;
import org.citrusframework.message.DefaultMessageQueue;
import org.citrusframework.message.MessageQueue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.parallel.Isolated;
import uk.org.webcompere.systemstubs.jupiter.SystemStub;
import uk.org.webcompere.systemstubs.jupiter.SystemStubsExtension;
import uk.org.webcompere.systemstubs.properties.SystemProperties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.citrusframework.base.report.FlowReportFixture.step;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Verifies what the steps in the flow report tell about themselves.
 */
@Timeout(30)
@Isolated("Sets the JVM-wide flow report system properties")
@ExtendWith(SystemStubsExtension.class)
class TestFlowReporterDetailsTest {

    @SystemStub
    private SystemProperties systemProperties;

    private final MessageQueue queue = new DefaultMessageQueue("orders");

    @Test
    void reportsTextOfEcho() {
        FlowReportFixture fixture = new FlowReportFixture("echo",
                new CreateVariablesAction.Builder().variable("id", "42").build(),
                echo("Order ${id} created"),
                new EchoAction.Builder().build()).execute();

        assertThat(details(fixture.action(1))).containsExactly("message=Order 42 created");
        assertThat(details(fixture.action(2))).singleElement().asString().startsWith("message=Citrus test ");
    }

    @Test
    void writesDetailsToJsonAndYaml() {
        String text = "He said: \"hi\" \\ {x}\n- a: |\n\ttab \u00e9\n";
        FlowReportFixture fixture = new FlowReportFixture("formats", echo(text), step("a")).execute();

        for (Map<String, Object> report : List.of(fixture.json(), fixture.yaml())) {
            List<?> actions = (List<?>) report.get("actions");
            assertThat(((Map<?, ?>) actions.get(0)).get("details"))
                    .isEqualTo(List.of(Map.of("name", "message", "value", text)));
            assertThat(((Map<?, ?>) actions.get(1)).get("details")).isNull();
        }
    }

    @Test
    void reportsEndpointOfSendAndReceive() {
        FlowReportFixture fixture = new FlowReportFixture("endpoints",
                new SendMessageAction.Builder().endpoint(endpoint("orderClient")).message(new DefaultMessage("hello")).build(),
                new ReceiveMessageAction.Builder().endpoint(endpoint("orderServer")).build()).execute();

        assertThat(details(fixture.action(0)))
                .containsExactly("endpoint.name=orderClient", "endpoint.direction=outbound", "endpoint.address=orders");
        assertThat(details(fixture.action(1)))
                .containsExactly("endpoint.name=orderServer", "endpoint.direction=inbound", "endpoint.address=orders");
    }

    @Test
    void reportsEndpointOfFailedReceive() {
        FlowReportFixture fixture = new FlowReportFixture("timeout",
                new ReceiveMessageAction.Builder().endpoint(endpoint("orderServer")).timeout(10).build()).execute();

        assertThat(fixture.action(0).isFailed()).isTrue();
        assertThat(details(fixture.action(0)))
                .containsExactly("endpoint.name=orderServer", "endpoint.direction=inbound", "endpoint.address=orders");
    }

    @Test
    void reportsEndpointOfSendThatCannotCreateMessage() {
        FlowReportFixture fixture = new FlowReportFixture("no-message",
                new SendMessageAction.Builder().endpoint(endpoint("orderClient"))
                        .message(new DefaultMessage("${unknown}")).build()).execute();

        assertThat(fixture.action(0).isFailed()).isTrue();
        assertThat(details(fixture.action(0))).containsExactly("endpoint.name=orderClient", "endpoint.direction=outbound");
    }

    @Test
    void reportsEndpointOfForkedSend() {
        FlowReportFixture fixture = new FlowReportFixture("fork",
                new SendMessageAction.Builder().endpoint(endpoint("orderClient")).fork(true)
                        .message(new DefaultMessage("hello")).build()).execute();

        assertThat(details(fixture.action(0)))
                .containsExactly("endpoint.name=orderClient", "endpoint.direction=outbound", "endpoint.address=orders");
    }

    @Test
    void reportsResolvedUriWithoutSecrets() {
        String uri = "test://joe:${pin}@localhost:8080/orders?user=joe&password=topsecret&url=http://a:b@c";
        FlowReportFixture fixture = new FlowReportFixture("uri",
                new SendMessageAction.Builder().endpoint(uri).message(new DefaultMessage("hello")).build(),
                new SendMessageAction.Builder().endpoint(uri).message(new DefaultMessage("${unknown}")).build());
        fixture.context.setVariable("pin", "1234");
        bindEndpoint(fixture.context, "test", endpoint("dynamic"));
        fixture.execute();

        String expected = "endpoint.uri=test://****@localhost:8080/orders?user=joe&password=****&url=http://****@c";
        assertThat(details(fixture.action(0)))
                .containsExactly("endpoint.name=dynamic", "endpoint.direction=outbound", expected, "endpoint.address=orders");
        assertThat(details(fixture.action(1))).containsExactly("endpoint.direction=outbound", expected);
    }

    @Test
    void doesNotReportUriThatIsNotKnown() {
        DirectEndpoint bean = endpoint("orderClient");
        FlowReportFixture fixture = new FlowReportFixture("bean-name",
                new SendMessageAction.Builder().endpoint("orderBean").message(new DefaultMessage("hello")).build(),
                new SendMessageAction.Builder().endpoint("test:citrus:randomNumber(8)").message(new DefaultMessage("hello")).build());
        fixture.context.getReferenceResolver().bind("orderBean", bean);
        bindEndpoint(fixture.context, "test", endpoint("dynamic"));
        fixture.execute();

        assertThat(details(fixture.action(0)))
                .containsExactly("endpoint.name=orderClient", "endpoint.direction=outbound", "endpoint.address=orders");
        assertThat(details(fixture.action(1)))
                .containsExactly("endpoint.name=dynamic", "endpoint.direction=outbound", "endpoint.address=orders");
    }

    @Test
    void reportsDetailsOfEachRunOfReusedAction() {
        Iterate loop = new Iterate.Builder().times(3).index("i").actions(echo("round ${i}")).build();
        FlowReportFixture fixture = new FlowReportFixture("loop", loop).execute();

        assertThat(fixture.action(0).getIterations())
                .extracting(iteration -> details(iteration.getActions().get(0)))
                .containsExactly(List.of("message=round 1"), List.of("message=round 2"), List.of("message=round 3"));
    }

    @Test
    void doesNotMixDetailsOfActionThatRunsInParallel() {
        int runs = 20;
        CyclicBarrier barrier = new CyclicBarrier(2);
        Set<String> logged = ConcurrentHashMap.newKeySet();
        EchoAction shared = echo("citrus:randomNumber(20)");
        FlowReportFixture fixture = new FlowReportFixture("parallel", IntStream.range(0, runs)
                .mapToObj(i -> new Parallel.Builder().actions(shared, shared).build()).toArray(TestAction[]::new));
        // the action logs its text after it has recorded it, so both branches have recorded before the report reads the first one
        fixture.context.setLogModifier(text -> {
            if (text.matches("\\d{20}") && logged.add(text)) {
                meet(barrier);
            }
            return text;
        });
        fixture.execute();

        assertThat(logged).hasSize(2 * runs);
        for (int run = 0; run < runs; run++) {
            List<TestActionResult> branches = fixture.action(run).getActions();
            assertThat(branches).hasSize(2);
            assertThat(branches).allSatisfy(branch ->
                    assertThat(details(branch)).singleElement().asString().matches("message=\\d{20}"));
            assertThat(details(branches.get(0))).isNotEqualTo(details(branches.get(1)));
        }
    }

    @Test
    void keepsDetailsOfFailedAttempts() {
        RepeatOnErrorUntilTrue retry = new RepeatOnErrorUntilTrue.Builder().until("i = 2").index("i").autoSleep(Duration.ZERO)
                .actions(echo("try ${i}"), new CreateVariablesAction.Builder().variable("bad", "${unknown}").build()).build();
        FlowReportFixture fixture = new FlowReportFixture("attempts", retry).execute();

        assertThat(fixture.action(0).getIterations())
                .extracting(iteration -> details(iteration.getActions().get(0)))
                .containsExactly(List.of("message=try 1"));
        assertThat(fixture.action(0).getIterations().get(0).getActions().get(1).getDetails()).isEmpty();
    }

    @Test
    void readsDetailsOfCustomAction() {
        List<TestActionDetail> details = new ArrayList<>(List.of(
                new TestActionDetail("topic", "orders"), new TestActionDetail("password", "topsecret")));
        FlowReportFixture fixture = new FlowReportFixture("custom",
                new CustomAction(() -> details, false),
                step("change", context -> details.clear()),
                new CustomAction(() -> List.of(new TestActionDetail("state", "broken")), true)).execute();

        assertThat(details(fixture.action(0))).containsExactly("topic=orders", "password=****");
        assertThat(fixture.action(2).isFailed()).isTrue();
        assertThat(details(fixture.action(2))).containsExactly("state=broken");
    }

    @Test
    void readsDetailsThatSubclassOfAbstractTestActionRecords() {
        PublishAction publish = new PublishAction();
        FlowReportFixture fixture = new FlowReportFixture("subclass",
                publish,
                step("next", context -> context.setVariable("topic", "broken")),
                publish).execute();

        assertThat(details(fixture.action(0))).containsExactly("topic=orders", "partition=1");
        assertThat(fixture.action(2).isFailed()).isTrue();
        // starts a new recording, so the partition of the first execution is gone
        assertThat(details(fixture.action(2))).containsExactly("topic=broken");
    }

    @Test
    void readsDetailsBeforeAndAfterTest() {
        FlowReportFixture fixture = new FlowReportFixture("lifecycle", step("a"));
        SequenceBeforeTest before = new SequenceBeforeTest();
        before.addTestAction(echo("prepare"));
        fixture.context.setBeforeTest(List.of(before));
        fixture.execute();

        assertThat(details(fixture.entry().getBeforeTestActions().get(0))).containsExactly("message=prepare");
    }

    @Test
    void neverFailsTestWhenDetailsCannotBeRead() {
        FlowReportFixture fixture = new FlowReportFixture("broken-details",
                new CustomAction(() -> {
                    throw new IllegalStateException("no details");
                }, false),
                new CustomAction(() -> null, false),
                echo("done")).execute();

        assertThat(fixture.entry().getResult().isSuccess()).isTrue();
        assertThat(fixture.entry().getActions()).allMatch(TestActionResult::isSuccess);
        assertThat(fixture.action(0).getDetails()).isEmpty();
        assertThat(fixture.action(1).getDetails()).isEmpty();
        assertThat(details(fixture.action(2))).containsExactly("message=done");
    }

    @Test
    void cutsOffLongValuesAfterMasking() {
        String secret = "0123456789".repeat(10);
        FlowReportFixture fixture = new FlowReportFixture("long",
                echo("a".repeat(2048)),
                echo("a".repeat(2047) + "\uD83D\uDE00" + "b"),
                echo("x, password=" + secret + ", " + "y".repeat(3000)),
                // the limit cuts these texts in the middle of the secret
                echo("x".repeat(2030) + ", password=" + secret),
                echo("{\"text\": \"" + "x".repeat(2010) + "\", \"password\": \"" + secret + "\"}")).execute();

        assertThat(fixture.action(0).getDetails().get(0).getValue()).hasSize(2048).endsWith("a");
        assertThat(fixture.action(1).getDetails().get(0).getValue()).isEqualTo("a".repeat(2047) + "... (truncated)");
        assertThat(fixture.action(2).getDetails().get(0).getValue())
                .startsWith("x, password=****, yyy").endsWith("yyy... (truncated)").hasSize(2048 + "... (truncated)".length());
        assertThat(fixture.json().toString()).doesNotContain("01234").contains("... (truncated)");
        assertThat(fixture.yaml().toString()).doesNotContain("01234").contains("... (truncated)");
    }

    @Test
    void doesNotCollectDetailsWhenReportIsDisabled() {
        systemProperties.set("citrus.test.flow.report.enabled", "false");
        List<String> reads = new ArrayList<>();
        FlowReportFixture fixture = new FlowReportFixture("disabled",
                echo("hello"),
                new CustomAction(() -> {
                    reads.add("read");
                    return List.of();
                }, false)).execute();

        assertThat(fixture.test.getTestResult().isSuccess()).isTrue();
        assertThat(reads).isEmpty();
        assertThat(fixture.reporter.getFlowReport().getEntries()).isEmpty();
    }

    @Test
    void hasNoDetailsForSkippedAction() {
        TestActor actor = new TestActor();
        EchoAction echo = new EchoAction.Builder().message("hello").actor(actor).build();
        FlowReportFixture fixture = new FlowReportFixture("skipped",
                echo, step("disable", context -> actor.setDisabled(true)), echo).execute();

        assertThat(details(fixture.action(0))).containsExactly("message=hello");
        assertThat(fixture.action(2).isSkipped()).isTrue();
        assertThat(fixture.action(2).getDetails()).isEmpty();
    }

    private DirectEndpoint endpoint(String name) {
        DirectEndpointConfiguration configuration = new DirectEndpointConfiguration();
        configuration.setQueue(queue);
        DirectEndpoint endpoint = new DirectEndpoint(configuration);
        endpoint.setName(name);
        return endpoint;
    }

    private static void bindEndpoint(TestContext context, String scheme, Endpoint endpoint) {
        EndpointComponent component = mock(EndpointComponent.class);
        when(component.getParameters(anyString())).thenReturn(Map.of());
        when(component.createEndpoint(anyString(), any())).thenReturn(endpoint);
        context.getReferenceResolver().bind(scheme, component);
    }

    private static EchoAction echo(String message) {
        return new EchoAction.Builder().message(message).build();
    }

    private static List<String> details(TestActionResult result) {
        return result.getDetails().stream().map(TestActionDetail::toString).toList();
    }

    private static void meet(CyclicBarrier barrier) {
        try {
            barrier.await(20, TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new CitrusRuntimeException(e);
        }
    }

    private static final class PublishAction extends AbstractTestAction {
        @Override
        public void doExecute(TestContext context) {
            String topic = context.getVariables().containsKey("topic") ? context.getVariable("topic") : "orders";
            reportDetails().add("topic", topic);
            if ("broken".equals(topic)) {
                throw new CitrusRuntimeException("publish failed");
            }
            reportDetails().add("partition", 1);
        }
    }

    private record CustomAction(Supplier<List<TestActionDetail>> details, boolean fails)
            implements TestAction, TestActionDetailsAware {
        @Override
        public void execute(TestContext context) {
            if (fails) {
                throw new CitrusRuntimeException("custom failed");
            }
        }

        @Override
        public List<TestActionDetail> getTestActionDetails() {
            return details.get();
        }
    }
}
