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

package org.citrusframework.report;

import java.util.LinkedHashMap;
import java.util.Map;

import org.citrusframework.message.DefaultMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

public class ReportMaskerTest {

    private final ReportMasker masker = new ReportMasker(null);

    @Test
    public void shouldMaskTextThatLooksLikeAnotherFormat() {
        assertThat(masker.text("[1] password=topsecret")).isEqualTo("[1] password=****");
        assertThat(masker.text("Login failed:\npassword=topsecret")).isEqualTo("Login failed:\npassword=****");
        assertThat(masker.text("{\"password\": \"topsecret\"}")).isEqualTo("{\"password\": \"****\"}");
    }

    @Test
    public void shouldKeepTextWithoutSecrets() {
        String text = "> first\n\n  second, third\r\n";

        assertThat(masker.text(text)).isEqualTo(text);
        assertThat(masker.output(text)).isEqualTo(text);
        assertThat(masker.payload(text)).isEqualTo(text);
        assertThat(masker.text("")).isEmpty();
        assertThat(masker.text(null)).isNull();
    }

    @Test
    public void shouldKeepOutputAfterSecret() {
        assertThat(masker.output("[INFO] password=topsecret\n[INFO] started")).isEqualTo("[INFO] password=****\n[INFO] started");
    }

    @Test
    public void shouldMaskValuesByTheirName() {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("password", "top,secret");
        values.put("url", "http://localhost?secret=topsecret");
        values.put("count", 5);
        values.put("nothing", null);

        assertThat(masker.values(values))
                .containsEntry("password", "****")
                .containsEntry("url", "http://localhost?secret=****")
                .containsEntry("count", 5)
                .containsEntry("nothing", null);
        assertThat(values).containsEntry("password", "top,secret");
    }

    @Test
    public void shouldKeepTruncationMarkerAfterSecret() {
        assertThat(masker.value("row", "{ \"password\": \"tops... (truncated)")).isEqualTo("{ \"password\": \"****\"... (truncated)");
        assertThat(masker.value("row", "{ \"user\": \"jo... (truncated)")).isEqualTo("{ \"user\": \"jo... (truncated)");
        assertThat(masker.value("password", "tops... (truncated)")).isEqualTo("****");
    }

    @Test
    public void shouldKeepStackFramesAfterSecret() {
        Exception failure = new IllegalStateException("password=topsecret");
        String stack = failure + "\n\tat org.sample.Login.run(Login.java:5)";

        assertThat(masker.stack(stack, failure))
                .isEqualTo("java.lang.IllegalStateException: password=****\n\tat org.sample.Login.run(Login.java:5)");
        assertThat(masker.cause(failure)).isEqualTo("java.lang.IllegalStateException: password=****");
    }

    @Test
    public void shouldLeaveOutValueWhenMaskingFails() {
        ReportMasker failing = new ReportMasker(statement -> {
            throw new IllegalStateException(statement);
        });

        assertThat(failing.text("topsecret")).isEqualTo("****");
        assertThat(failing.payload(new DefaultMessage("topsecret"), "topsecret".getBytes())).isEqualTo("****".getBytes());
        assertThat(failing.headers(new DefaultMessage("").setHeader("user", "joe"))).containsEntry("user", "****");
        assertThat(failing.cause(new IllegalStateException("topsecret"))).isEqualTo("****");
        assertThat(new ReportMasker(statement -> null).text("topsecret")).isEqualTo("****");
    }

    @Test
    public void shouldNotMaskWithoutLogModifier() {
        assertThat(ReportMasker.NONE.text("password=topsecret")).isEqualTo("password=topsecret");
        assertThat(ReportMasker.NONE.values(Map.of("password", "topsecret"))).containsEntry("password", "topsecret");
        assertThat(ReportMasker.NONE.cause(new IllegalStateException("password=topsecret"))).endsWith("password=topsecret");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "http://localhost:8080/orders?user=joe | http://localhost:8080/orders?user=joe",
        "http://joe:top@localhost/orders | http://****@localhost/orders",
        "http://token@localhost/orders | http://****@localhost/orders",
        "http://joe:1234@localhost:80 | http://****@localhost:80",
        "http://joe:to/p@localhost/orders | http://****@localhost/orders",
        "http://joe:t@p:q@localhost/orders | http://****@localhost/orders",
        "http://localhost:8080/users/joe@example.com | http://localhost:8080/users/joe@example.com",
        "http://localhost?password=top&user=joe | http://localhost?password=****&user=joe",
        "http://localhost?user=joe&authPassword=t,o'p#here | http://localhost?user=joe&authPassword=****",
        "http://localhost?pass%77ord=top&x=1 | http://localhost?pass%77ord=****&x=1",
        "http://localhost?bad=%&password=top | http://localhost?bad=%&password=****",
        "camel:ftp:joe:top@localhost/dir | camel:****@localhost/dir",
        "camel:sftp://joe@localhost?password=RAW(to&p)&delay=5 | camel:sftp://****@localhost?password=****&delay=5",
        "camel:direct:a?url=http://joe:top@localhost&x=1 | camel:direct:a?url=http://****@localhost&x=1",
        "jms:queue:orders | jms:queue:orders",
        "orders | orders"
    })
    public void shouldMaskSecretsInUri(String uri, String expected) {
        assertThat(masker.uri(uri)).isEqualTo(expected);
        assertThat(ReportMasker.NONE.uri(uri)).isEqualTo(uri);
    }

    @Test
    public void shouldAcceptMissingUri() {
        assertThat(masker.uri(null)).isNull();
        assertThat(masker.uri("")).isEmpty();
    }
}
