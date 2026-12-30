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

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import org.citrusframework.message.DefaultMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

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

    @ParameterizedTest
    @ValueSource(strings = {"password", "dbPassword", "password2", "PASSWORD_OLD", "DB_SECRET_KEY", "my-secret-key", "client.secret.id"})
    public void shouldMaskValueWhoseNameContainsKeyword(String name) {
        assertThat(masker.value(name, "topsecret")).isEqualTo("****");
        assertThat(masker.value(name, 123456)).isEqualTo("****");
        assertThat(masker.detail("variables." + name, "topsecret")).isEqualTo("****");
        assertThat(ReportMasker.NONE.value(name, "topsecret")).isEqualTo("topsecret");
    }

    @ParameterizedTest
    @ValueSource(strings = {"user", "passport", "secre", "pass_wort", "", "variables.user"})
    public void shouldKeepValueWhoseNameHasNoKeyword(String name) {
        assertThat(masker.value(name, "joe")).isEqualTo("joe");
        assertThat(masker.value(name, 5)).isEqualTo(5);
        assertThat(masker.detail(name, "joe")).isEqualTo("joe");
    }

    @Test
    public void shouldMaskDetailByTheEndOfItsName() {
        assertThat(masker.detail("password", "topsecret")).isEqualTo("****");
        assertThat(masker.detail("db.password", "topsecret")).isEqualTo("****");
        // Citrus chooses most names of details, so a keyword inside a name says nothing
        assertThat(masker.detail("secretary", "joe")).isEqualTo("joe");
        assertThat(masker.detail("variables.secretary", "joe")).isEqualTo("****");
        assertThat(masker.detail(null, "joe")).isEqualTo("joe");
        assertThat(masker.detail("user", null)).isNull();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "http://joe:top@localhost/orders | http://****@localhost/orders",
        "http://localhost?password=top&user=joe | http://localhost?password=****&user=joe",
        "jdbc:postgresql://joe:top@localhost/db | jdbc:postgresql://****@localhost/db",
        "http://localhost/users/joe@example.com | http://localhost/users/joe@example.com",
        "Order: 5 for joe@example.org | Order: 5 for joe@example.org",
        "joe@example.org | joe@example.org",
        "10:15 | 10:15"
    })
    public void shouldMaskValueThatIsOneUri(String value, String expected) {
        assertThat(masker.value("link", value)).isEqualTo(expected);
        assertThat(masker.detail("variables.link", value)).isEqualTo(expected);
    }

    @Test
    public void shouldReplaceKnownSecrets() {
        Set<String> secrets = new HashSet<>(Set.of("topsecret"));
        ReportMasker knowing = new ReportMasker(null, secrets);

        assertThat(knowing.value("text", "a topsecret, topsecret!")).isEqualTo("a ****, ****!");
        assertThat(knowing.detail("message", "Bearer topsecret")).isEqualTo("Bearer ****");
        assertThat(knowing.value("id", 123456)).isEqualTo(123456);

        // longer secrets first, else the end of the longer one stays readable
        secrets.addAll(Set.of("123456", "topsecret-2"));
        assertThat(knowing.detail("message", "topsecret-2")).isEqualTo("****");
        assertThat(knowing.value("id", 123456)).isEqualTo("****");
        assertThat(knowing.value("id", 1234567)).isEqualTo("****7");
        assertThat(knowing.value("id", 5)).isEqualTo(5);
    }

    @Test
    public void shouldReplaceKnownSecretBeforeModifierCutsIt() {
        ReportMasker knowing = new ReportMasker(null, Set.of("top,secret"));

        assertThat(knowing.detail("message", "password=top,secret, user=joe")).isEqualTo("password=****, user=joe");
    }

    @Test
    public void shouldReplaceKnownSecretsInNamedValuesOnly() {
        ReportMasker knowing = new ReportMasker(null, Set.of("topsecret"));

        assertThat(knowing.payload("{\"id\": \"topsecret\"}")).isEqualTo("{\"id\": \"topsecret\"}");
        assertThat(knowing.text("topsecret")).isEqualTo("topsecret");
    }

    @Test
    @Timeout(10)
    public void shouldMaskLongValuesFast() {
        String text = "//a:b ".repeat(170_000);
        String uri = "http://joe:top@localhost/" + "//a:b".repeat(200_000);

        assertThat(masker.value("text", text)).isEqualTo(text);
        assertThat(masker.value("uri", uri)).asString().startsWith("http://****@localhost/").hasSize(uri.length() - 3);
    }
}
