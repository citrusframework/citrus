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
import java.util.function.Supplier;

import org.citrusframework.TestActionResult;
import org.citrusframework.actions.ReceiveMessageAction;
import org.citrusframework.actions.SendMessageAction;
import org.citrusframework.endpoint.AddressableEndpoint;
import org.citrusframework.endpoint.Endpoint;
import org.citrusframework.endpoint.direct.DirectEndpoint;
import org.citrusframework.endpoint.direct.DirectEndpointConfiguration;
import org.citrusframework.endpoint.resolver.EndpointUriResolver;
import org.citrusframework.message.DefaultMessage;
import org.citrusframework.message.DefaultMessageQueue;
import org.citrusframework.message.Message;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.parallel.Isolated;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import uk.org.webcompere.systemstubs.jupiter.SystemStub;
import uk.org.webcompere.systemstubs.jupiter.SystemStubsExtension;
import uk.org.webcompere.systemstubs.properties.SystemProperties;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies which address of an endpoint the flow report shows.
 */
@Timeout(30)
@Isolated("Sets the JVM-wide flow report system properties")
@ExtendWith(SystemStubsExtension.class)
class TestFlowReporterAddressTest {

    @SystemStub
    private SystemProperties systemProperties;

    @ParameterizedTest
    @CsvSource({
            "orders, orders",
            "http://localhost:8080/orders, http://localhost:8080/orders",
            "http://localhost:${port}/orders, http://localhost:8080/orders",
            "http://localhost/orders?token=abcdef&id=5, http://localhost/orders",
            "kafka:orders?brokers=localhost, kafka:orders",
            "http://joe:topsecret@localhost/orders, http://****@localhost/orders",
            "http://joe:top/secret@localhost/orders, http://****@localhost/orders",
            "ftp:joe:topsecret@localhost, ftp:****@localhost",
            // the at sign is no user info, and the question mark is no query, because this is no URI
            "orders@europe, orders@europe",
            "topic?with?question, topic?with?question"
    })
    void reportsAddress(String address, String expected) {
        assertThat(addressOf(send(new AddressEndpoint(() -> address), new DefaultMessage("hello")))).containsExactly(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            " ",
            // a function can give another result each time
            "http://localhost/citrus:randomNumber(8)",
            // the user info is not recognized
            "http://joe:top?secret@localhost/orders",
            "http://joe:top#secret@localhost/orders",
            "http://joe:123/secret@localhost/orders",
            "http://localhost/${unknown}"
    })
    void leavesOutAddressThatIsNotKnown(String address) {
        TestActionResult result = send(new AddressEndpoint(() -> address), new DefaultMessage("hello"));

        assertThat(result.isSuccess()).isTrue();
        assertThat(addressOf(result)).isEmpty();
    }

    @Test
    void leavesOutAddressOfEndpointThatHasNone() {
        assertThat(addressOf(send(new AddressEndpoint(() -> null), new DefaultMessage("hello")))).isEmpty();
        assertThat(addressOf(send(new AddressEndpoint(() -> {
            throw new IllegalStateException("not started");
        }), new DefaultMessage("hello")))).isEmpty();
    }

    @Test
    void leavesOutAddressWhenMessageGoesElsewhere() {
        Message message = new DefaultMessage("hello")
                .setHeader(EndpointUriResolver.ENDPOINT_URI_HEADER_NAME, "http://localhost/other");

        assertThat(addressOf(send(new AddressEndpoint(() -> "http://localhost/orders"), message))).isEmpty();
    }

    @Test
    void reportsAddressWhenMessageUsesSameEndpointWithQuery() {
        Message message = new DefaultMessage("hello")
                .setHeader(EndpointUriResolver.ENDPOINT_URI_HEADER_NAME, "http://localhost/orders?query=1");

        assertThat(addressOf(send(new AddressEndpoint(() -> "http://localhost/orders"), message)))
                .containsExactly("http://localhost/orders");
    }

    @Test
    void reportsAddressOfReceive() {
        AddressEndpoint endpoint = new AddressEndpoint(() -> "orders");
        FlowReportFixture fixture = new FlowReportFixture("receive",
                new SendMessageAction.Builder().endpoint(endpoint).message(new DefaultMessage("hello").setHeader("id", "1")).build(),
                new ReceiveMessageAction.Builder().endpoint(endpoint).selector("id = '1'").build()).execute();

        assertThat(fixture.action(1).isSuccess()).isTrue();
        assertThat(addressOf(fixture.action(1))).containsExactly("orders");
    }

    @Test
    void replacesKnownSecretBeforeQueryIsLeftOut() {
        AddressEndpoint endpoint = new AddressEndpoint(() -> "http://localhost/top?secret/orders");
        FlowReportFixture fixture = new FlowReportFixture("secret",
                FlowReportFixture.step("set", context -> context.setVariable("password", "top?secret")),
                new SendMessageAction.Builder().endpoint(endpoint).message(new DefaultMessage("hello")).build()).execute();

        assertThat(addressOf(fixture.action(1))).containsExactly("http://localhost/****/orders");
    }

    @Test
    void masksUserInfoWhenKnownSecretHasQuestionMark() {
        AddressEndpoint endpoint = new AddressEndpoint(() -> "http://joe:top?secret@localhost/orders");
        FlowReportFixture fixture = new FlowReportFixture("secretUserInfo",
                FlowReportFixture.step("set", context -> context.setVariable("password", "top?secret")),
                new SendMessageAction.Builder().endpoint(endpoint).message(new DefaultMessage("hello")).build()).execute();

        assertThat(addressOf(fixture.action(1))).containsExactly("http://****@localhost/orders");
    }

    @Test
    void reportsUserInfoWhenMaskingIsDisabled() {
        systemProperties.set("citrus.test.flow.report.mask", "false");

        assertThat(addressOf(send(new AddressEndpoint(() -> "http://joe:topsecret@localhost/orders?id=5"), new DefaultMessage("hello"))))
                .containsExactly("http://joe:topsecret@localhost/orders");
    }

    @Test
    void knowsQueueOfDirectEndpoint() {
        DirectEndpointConfiguration configuration = new DirectEndpointConfiguration();
        DirectEndpoint endpoint = new DirectEndpoint(configuration);
        assertThat(endpoint.getEndpointAddress()).isNull();

        configuration.setQueueName("orders");
        assertThat(endpoint.getEndpointAddress()).isEqualTo("orders");

        configuration.setQueue(new DefaultMessageQueue("invoices"));
        assertThat(endpoint.getEndpointAddress()).isEqualTo("invoices");
    }

    private static TestActionResult send(Endpoint endpoint, Message message) {
        FlowReportFixture fixture = new FlowReportFixture("send",
                new SendMessageAction.Builder().endpoint(endpoint).message(message).build());
        fixture.context.setVariable("port", "8080");
        return fixture.execute().action(0);
    }

    private static List<String> addressOf(TestActionResult result) {
        return result.getDetails().stream()
                .filter(detail -> "endpoint.address".equals(detail.getName()))
                .map(detail -> String.valueOf(detail.getValue()))
                .toList();
    }

    private static final class AddressEndpoint extends DirectEndpoint implements AddressableEndpoint {

        private final Supplier<String> address;

        private AddressEndpoint(Supplier<String> address) {
            this.address = address;
            setName("orderEndpoint");
            getEndpointConfiguration().setQueue(new DefaultMessageQueue("queue"));
        }

        @Override
        public String getEndpointAddress() {
            return address.get();
        }
    }
}
