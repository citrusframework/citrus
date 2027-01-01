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

package org.citrusframework;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.message.Message;
import org.citrusframework.report.ReportMasker;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class TestActionResultTest {

    @Test
    public void toJsonMinimalResult() {
        var fixture = new TestActionResult("echo", "actions.0.echo");

        assertThat(fixture.toJson()).isEqualTo("{ \"name\": \"echo\", \"path\": \"actions.0.echo\" }");
    }

    @Test
    public void shouldWriteStatusAndTimes() {
        var fixture = new TestActionResult("echo", "actions.0.echo");
        fixture.setStatus(TestResult.RESULT.SUCCESS);
        fixture.setStartTime(Instant.parse("2026-01-15T10:15:30.000987Z"));
        fixture.setDuration(Duration.ofNanos(250_900_000));

        assertThat(fixture.toJson()).isEqualTo("{ \"name\": \"echo\", \"path\": \"actions.0.echo\", \"status\": \"SUCCESS\", " +
                "\"startTime\": \"2026-01-15T10:15:30.000Z\", \"duration\": 250 }");
        Map<String, Object> yaml = new Yaml().load(fixture.toYaml());
        assertThat(yaml).containsEntry("status", "SUCCESS")
                .containsEntry("startTime", "2026-01-15T10:15:30.000Z")
                .containsEntry("duration", 250);
    }

    @Test
    public void shouldWriteDetailsInOrder() {
        var fixture = new TestActionResult("echo", "actions.0.echo");
        fixture.setDetails(List.of(new TestActionDetail("b", "say \"hi\"\n"), new TestActionDetail("a", "2"),
                new TestActionDetail("password", "topsecret")));

        assertThat(fixture.toJson()).isEqualTo("{ \"name\": \"echo\", \"path\": \"actions.0.echo\", " +
                "\"details\": [ { \"name\": \"b\", \"value\": \"say \\\"hi\\\"\\n\" }," +
                "{ \"name\": \"a\", \"value\": \"2\" },{ \"name\": \"password\", \"value\": \"topsecret\" } ] }");
        ReportMasker masker = new ReportMasker(null);
        Map<String, Object> json = new Yaml().load(fixture.toJson(masker));
        Map<String, Object> yaml = new Yaml().load(fixture.toYaml(masker));
        assertThat(json.get("details")).isEqualTo(List.of(
                Map.of("name", "b", "value", "say \"hi\"\n"),
                Map.of("name", "a", "value", "2"),
                Map.of("name", "password", "value", "****")));
        assertThat(yaml.get("details")).isEqualTo(json.get("details"));
    }

    @Test
    public void shouldTellStatus() {
        var fixture = new TestActionResult("echo", "actions.0.echo");
        assertThat(fixture.isSuccess()).isTrue();

        fixture.setStatus(TestResult.RESULT.SKIP);
        assertThat(fixture.isSkipped()).isTrue();
        assertThat(fixture.isSuccess()).isFalse();
        assertThat(fixture.isFailed()).isFalse();

        fixture.setStatus(TestResult.RESULT.FAILURE);
        assertThat(fixture.isFailed()).isTrue();
        assertThat(fixture.isSuccess()).isFalse();
    }

    @Test
    public void toJsonWithError() {
        var fixture = new TestActionResult("send", "actions.1.send");
        fixture.setError("Connection refused");

        assertThat(fixture.toJson()).isEqualTo("{ \"name\": \"send\", \"path\": \"actions.1.send\", \"error\": \"Connection refused\" }");
    }

    @Test
    public void toJsonShouldEscapeQuotesInError() {
        var fixture = new TestActionResult("send", "actions.0.send");
        fixture.setError("Expected \"hello\" but was \"world\"");

        assertThat(fixture.toJson()).isEqualTo("{ \"name\": \"send\", \"path\": \"actions.0.send\", \"error\": \"Expected \\\"hello\\\" but was \\\"world\\\"\" }");
    }

    @Test
    public void toJsonWithMessage() {
        var message = mock(Message.class);
        Map<String, Object> headers = new LinkedHashMap<>();
        headers.put("Content-Type", "application/json");
        when(message.getHeaders()).thenReturn(headers);
        when(message.getHeaderData()).thenReturn(List.of("<SOAP-ENV:Header/>"));
        when(message.getPayload(byte[].class)).thenReturn("Hello".getBytes(StandardCharsets.UTF_8));

        var fixture = new TestActionResult("send", "actions.1.send");
        fixture.setMessage(message);

        String headerDataBase64 = Base64.getEncoder().encodeToString("<SOAP-ENV:Header/>".getBytes());
        String payloadBase64 = Base64.getEncoder().encodeToString("Hello".getBytes(StandardCharsets.UTF_8));

        assertThat(fixture.toJson()).isEqualTo("{ \"name\": \"send\", \"path\": \"actions.1.send\", " +
                "\"message\": { " +
                "\"headers\": [ { \"name\": \"Content-Type\", \"value\": \"application/json\" } ], " +
                "\"headerData\": [ \"%s\" ], ".formatted(headerDataBase64) +
                "\"payload\": \"%s\"".formatted(payloadBase64) +
                " } }");
    }

    @Test
    public void toJsonWithEmptyPayload() {
        var message = mock(Message.class);
        when(message.getHeaders()).thenReturn(Collections.emptyMap());
        when(message.getHeaderData()).thenReturn(Collections.emptyList());
        when(message.getPayload(byte[].class)).thenReturn(null);

        var fixture = new TestActionResult("receive", "actions.2.receive");
        fixture.setMessage(message);

        assertThat(fixture.toJson()).isEqualTo("{ \"name\": \"receive\", \"path\": \"actions.2.receive\", " +
                "\"message\": { \"headers\": [  ], \"headerData\": [], \"payload\": \"\" } }");
    }

    @Test
    public void toJsonWithNullPayload() {
        var message = mock(Message.class);
        Map<String, Object> headers = new LinkedHashMap<>();
        headers.put("operation", "greet");
        when(message.getHeaders()).thenReturn(headers);
        when(message.getHeaderData()).thenReturn(List.of("<Header/>"));
        when(message.getPayload(byte[].class)).thenReturn(null);

        var fixture = new TestActionResult("send", "actions.0.send");
        fixture.setMessage(message);

        String headerDataBase64 = Base64.getEncoder().encodeToString("<Header/>".getBytes());

        assertThat(fixture.toJson()).isEqualTo("{ \"name\": \"send\", \"path\": \"actions.0.send\", " +
                "\"message\": { " +
                "\"headers\": [ { \"name\": \"operation\", \"value\": \"greet\" } ], " +
                "\"headerData\": [ \"%s\" ], ".formatted(headerDataBase64) +
                "\"payload\": \"\"" +
                " } }");
    }

    @Test
    public void toJsonWithChildActions() {
        var fixture = new TestActionResult("sequence", "actions.0.sequence");
        fixture.addAction(new TestActionResult("echo", "actions.0.sequence.actions.0.echo"));
        fixture.addAction(new TestActionResult("send", "actions.0.sequence.actions.1.send"));

        assertThat(fixture.toJson()).isEqualTo("{ \"name\": \"sequence\", \"path\": \"actions.0.sequence\", " +
                "\"actions\": [ " +
                "{ \"name\": \"echo\", \"path\": \"actions.0.sequence.actions.0.echo\" }," +
                "{ \"name\": \"send\", \"path\": \"actions.0.sequence.actions.1.send\" }" +
                " ] }");
    }

    @Test
    public void toJsonWithIterations() {
        var fixture = new TestActionResult("iterate", "actions.0.iterate");
        fixture.addIteration(new TestActionResult("0", "actions.0.iterate"));
        fixture.addIteration(new TestActionResult("1", "actions.0.iterate"));

        assertThat(fixture.toJson()).isEqualTo("{ \"name\": \"iterate\", \"path\": \"actions.0.iterate\", " +
                "\"iterations\": [ " +
                "{ \"name\": \"0\", \"path\": \"actions.0.iterate\" }," +
                "{ \"name\": \"1\", \"path\": \"actions.0.iterate\" }" +
                " ] }");
    }

    @Test
    public void toJsonWithAllFields() {
        var message = mock(Message.class);
        Map<String, Object> headers = new LinkedHashMap<>();
        headers.put("operation", "test");
        when(message.getHeaders()).thenReturn(headers);
        when(message.getHeaderData()).thenReturn(Collections.emptyList());
        when(message.getPayload(byte[].class)).thenReturn("payload".getBytes(StandardCharsets.UTF_8));

        var fixture = new TestActionResult("sequence", "actions.0.sequence");
        fixture.setError("validation failed");
        fixture.setMessage(message);
        fixture.addAction(new TestActionResult("send", "actions.0.sequence.actions.0.send"));
        fixture.addIteration(new TestActionResult("0", "actions.0.sequence"));

        String json = fixture.toJson();

        String payloadBase64 = Base64.getEncoder().encodeToString("payload".getBytes(StandardCharsets.UTF_8));

        assertThat(json).contains("\"name\": \"sequence\"");
        assertThat(json).contains("\"path\": \"actions.0.sequence\"");
        assertThat(json).contains("\"error\": \"validation failed\"");
        assertThat(json).contains("\"message\": {");
        assertThat(json).contains("\"payload\": \"%s\"".formatted(payloadBase64));
        assertThat(json).contains("\"actions\": [");
        assertThat(json).contains("\"iterations\": [");
    }

    @Test
    public void toJsonWithMultipleHeaders() {
        var message = mock(Message.class);
        Map<String, Object> headers = new LinkedHashMap<>();
        headers.put("key1", "value1");
        headers.put("key2", "value2");
        when(message.getHeaders()).thenReturn(headers);
        when(message.getHeaderData()).thenReturn(Collections.emptyList());
        when(message.getPayload(byte[].class)).thenReturn(null);

        var fixture = new TestActionResult("send", "actions.1.send");
        fixture.setMessage(message);

        String json = fixture.toJson();

        assertThat(json).contains("{ \"name\": \"key1\", \"value\": \"value1\" }");
        assertThat(json).contains("{ \"name\": \"key2\", \"value\": \"value2\" }");
    }

    @Test
    public void toJsonShouldFallbackWhenPayloadNotConvertibleToBytes() {
        var message = mock(Message.class);
        Map<String, Object> headers = new LinkedHashMap<>();
        headers.put("Content-Type", "application/x-www-form-urlencoded");
        when(message.getHeaders()).thenReturn(headers);
        when(message.getHeaderData()).thenReturn(Collections.emptyList());
        when(message.getPayload(byte[].class)).thenThrow(
                new CitrusRuntimeException("Unable to convert object 'org.springframework.util.LinkedMultiValueMap' to target type 'class [B'"));
        when(message.getPayload(String.class)).thenReturn("{foo=[bar]}");

        var fixture = new TestActionResult("send", "actions.0.send");
        fixture.setMessage(message);

        String json = fixture.toJson();
        String payloadBase64 = Base64.getEncoder().encodeToString("{foo=[bar]}".getBytes(StandardCharsets.UTF_8));

        assertThat(json).contains("\"payload\": \"%s\"".formatted(payloadBase64));
    }

    @Test
    public void toYamlMinimalResult() {
        var fixture = new TestActionResult("echo", "actions.0.echo");

        assertThat(fixture.toYaml()).isEqualTo("name: \"echo\"\n" +
                "path: \"actions.0.echo\"\n");
    }

    @Test
    public void toYamlWithError() {
        var fixture = new TestActionResult("send", "actions.1.send");
        fixture.setError("Connection refused");

        assertThat(fixture.toYaml()).isEqualTo("name: \"send\"\n" +
                "path: \"actions.1.send\"\n" +
                "error: |\n" +
                "  Connection refused\n");
    }

    @Test
    public void toYamlWithMessage() {
        var message = mock(Message.class);
        Map<String, Object> headers = new LinkedHashMap<>();
        headers.put("Content-Type", "application/json");
        when(message.getHeaders()).thenReturn(headers);
        when(message.getHeaderData()).thenReturn(List.of("<SOAP-ENV:Header/>"));
        when(message.getPayload(String.class)).thenReturn("Hello");

        var fixture = new TestActionResult("send", "actions.1.send");
        fixture.setMessage(message);

        String headerDataBase64 = Base64.getEncoder().encodeToString("<SOAP-ENV:Header/>".getBytes());

        String yaml = fixture.toYaml();

        assertThat(yaml).contains("name: \"send\"");
        assertThat(yaml).contains("path: \"actions.1.send\"");
        assertThat(yaml).contains("message:\n");
        assertThat(yaml).contains("headers:\n");
        assertThat(yaml).contains("- name: \"Content-Type\"");
        assertThat(yaml).contains("value: \"application/json\"");
        assertThat(yaml).contains("headerData: [ '%s' ]".formatted(headerDataBase64));
        assertThat(yaml).contains("payload: |\n");
        assertThat(yaml).contains("Hello");
    }

    @Test
    public void toYamlWithEmptyPayload() {
        var message = mock(Message.class);
        when(message.getHeaders()).thenReturn(Collections.emptyMap());
        when(message.getHeaderData()).thenReturn(Collections.emptyList());
        when(message.getPayload(String.class)).thenReturn(null);

        var fixture = new TestActionResult("receive", "actions.2.receive");
        fixture.setMessage(message);

        String yaml = fixture.toYaml();

        assertThat(yaml).contains("name: \"receive\"");
        assertThat(yaml).contains("message:\n");
        assertThat(yaml).contains("headerData: []");
        assertThat(yaml).contains("payload: |\n");
    }

    @Test
    public void toYamlWithNullPayload() {
        var message = mock(Message.class);
        Map<String, Object> headers = new LinkedHashMap<>();
        headers.put("operation", "greet");
        when(message.getHeaders()).thenReturn(headers);
        when(message.getHeaderData()).thenReturn(List.of("<Header/>"));
        when(message.getPayload(String.class)).thenReturn(null);

        var fixture = new TestActionResult("send", "actions.0.send");
        fixture.setMessage(message);

        String headerDataBase64 = Base64.getEncoder().encodeToString("<Header/>".getBytes());

        String yaml = fixture.toYaml();

        assertThat(yaml).contains("- name: \"operation\"");
        assertThat(yaml).contains("value: \"greet\"");
        assertThat(yaml).contains("headerData: [ '%s' ]".formatted(headerDataBase64));
        assertThat(yaml).contains("payload: |\n");
    }

    @Test
    public void toYamlWithChildActions() {
        var fixture = new TestActionResult("sequence", "actions.0.sequence");
        fixture.addAction(new TestActionResult("echo", "actions.0.sequence.actions.0.echo"));
        fixture.addAction(new TestActionResult("send", "actions.0.sequence.actions.1.send"));

        String yaml = fixture.toYaml();

        assertThat(yaml).contains("name: \"sequence\"");
        assertThat(yaml).contains("actions:\n");
        assertThat(yaml).contains("name: \"echo\"");
        assertThat(yaml).contains("path: \"actions.0.sequence.actions.0.echo\"");
        assertThat(yaml).contains("name: \"send\"");
        assertThat(yaml).contains("path: \"actions.0.sequence.actions.1.send\"");
    }

    @Test
    public void toYamlWithIterations() {
        var fixture = new TestActionResult("iterate", "actions.0.iterate");
        fixture.addIteration(new TestActionResult("0", "actions.0.iterate"));
        fixture.addIteration(new TestActionResult("1", "actions.0.iterate"));

        String yaml = fixture.toYaml();

        assertThat(yaml).contains("name: \"iterate\"");
        assertThat(yaml).contains("iterations:\n");
        assertThat(yaml).contains("name: \"0\"");
        assertThat(yaml).contains("name: \"1\"");
        assertThat(yaml).contains("path: \"actions.0.iterate\"");
    }

    @Test
    public void toYamlWithMultipleHeaders() {
        var message = mock(Message.class);
        Map<String, Object> headers = new LinkedHashMap<>();
        headers.put("key1", "value1");
        headers.put("key2", "value2");
        when(message.getHeaders()).thenReturn(headers);
        when(message.getHeaderData()).thenReturn(Collections.emptyList());
        when(message.getPayload(String.class)).thenReturn(null);

        var fixture = new TestActionResult("send", "actions.1.send");
        fixture.setMessage(message);

        String yaml = fixture.toYaml();

        assertThat(yaml).contains("- name: \"key1\"");
        assertThat(yaml).contains("value: \"value1\"");
        assertThat(yaml).contains("- name: \"key2\"");
        assertThat(yaml).contains("value: \"value2\"");
    }

    @Test
    public void toYamlWithAllFields() {
        var message = mock(Message.class);
        Map<String, Object> headers = new LinkedHashMap<>();
        headers.put("operation", "test");
        when(message.getHeaders()).thenReturn(headers);
        when(message.getHeaderData()).thenReturn(Collections.emptyList());
        when(message.getPayload(String.class)).thenReturn("payload");

        var fixture = new TestActionResult("sequence", "actions.0.sequence");
        fixture.setError("validation failed");
        fixture.setMessage(message);
        fixture.addAction(new TestActionResult("send", "actions.0.sequence.actions.0.send"));
        fixture.addIteration(new TestActionResult("0", "actions.0.sequence"));

        String yaml = fixture.toYaml();

        assertThat(yaml).contains("name: \"sequence\"");
        assertThat(yaml).contains("path: \"actions.0.sequence\"");
        assertThat(yaml).contains("error: |");
        assertThat(yaml).contains("validation failed");
        assertThat(yaml).contains("message:\n");
        assertThat(yaml).contains("payload: |");
        assertThat(yaml).contains("actions:\n");
        assertThat(yaml).contains("iterations:\n");
    }

    @Test
    public void toJsonWithValidationFields() {
        TestActionResult result = new TestActionResult("receive", "when.1.receive");
        result.setError("Values not equal");
        result.setExpected("{\"a\":1}");
        result.setActual("{\"a\":2}");
        result.setValidator("org.citrusframework.validation.json.JsonMessageValidator");

        assertThat(result.toJson())
                .contains("\"expected\": \"{\\\"a\\\":1}\"")
                .contains("\"actual\": \"{\\\"a\\\":2}\"")
                .contains("\"validator\": \"org.citrusframework.validation.json.JsonMessageValidator\"");
    }

    @Test
    public void validationFieldGettersReturnAssignedValues() {
        TestActionResult result = new TestActionResult("receive", "when.1.receive");
        result.setExpected("expected");
        result.setActual("actual");
        result.setValidator("validator");

        assertThat(result.getExpected()).isEqualTo("expected");
        assertThat(result.getActual()).isEqualTo("actual");
        assertThat(result.getValidator()).isEqualTo("validator");
    }

    @Test
    public void multilineErrorCanBeParsedAsJsonAndYaml() {
        TestActionResult result = new TestActionResult("receive", "when.1.receive");
        result.setError("first\r\nsecond\rthird\nfourth\t\\\"");

        Map<String, Object> json = new Yaml().load(result.toJson());
        Map<String, Object> yaml = new Yaml().load(result.toYaml());

        assertThat(json).containsEntry("error", "first\r\nsecond\rthird\nfourth\t\\\"");
        assertThat(yaml).containsEntry("error", "first\nsecond\nthird\nfourth\t\\\"\n");
    }

    @Test
    public void toJsonWithoutValidationFields() {
        assertThat(new TestActionResult("echo", "given.1.echo").toJson())
                .doesNotContain("expected").doesNotContain("actual").doesNotContain("validator");
    }

    @Test
    public void toYamlWithValidationFields() {
        TestActionResult result = new TestActionResult("receive", "when.1.receive");
        result.setError("Values not equal");
        result.setExpected("{\"a\":1}");
        result.setActual("{\"a\":2}");
        result.setValidator("org.citrusframework.validation.json.JsonMessageValidator");

        assertThat(result.toYaml())
                .contains("expected: |\n  {\"a\":1}\n")
                .contains("actual: |\n  {\"a\":2}\n")
                .contains("validator: |\n  org.citrusframework.validation.json.JsonMessageValidator\n");
    }

    @Test
    public void toJsonEscapesNewLinesOfValidationFields() {
        TestActionResult result = new TestActionResult("receive", "when.1.receive");
        result.setExpected("{\n  \"a\": 1\n}");
        result.setActual("{\n  \"a\": 2\n}");
        result.setValidator("org.citrusframework.validation.json.JsonMessageValidator");

        assertThat(result.toJson())
                .contains("\"expected\": \"{\\n  \\\"a\\\": 1\\n}\"")
                .contains("\"actual\": \"{\\n  \\\"a\\\": 2\\n}\"")
                .contains("\"validator\": \"org.citrusframework.validation.json.JsonMessageValidator\"");
    }

    @Test
    public void toYamlIndentsContinuationLinesOfValidationFields() {
        TestActionResult result = new TestActionResult("receive", "when.1.receive");
        result.setExpected("{\n  \"a\": 1\n}");
        result.setActual("{\n  \"a\": 2\n}");
        result.setValidator("org.citrusframework.validation.json.JsonMessageValidator");

        assertThat(result.toYaml())
                .contains("expected: |\n  {\n    \"a\": 1\n  }\n")
                .contains("actual: |\n  {\n    \"a\": 2\n  }\n")
                .contains("validator: |\n  org.citrusframework.validation.json.JsonMessageValidator\n");
    }

    @Test
    public void toYamlWithoutValidationFields() {
        assertThat(new TestActionResult("echo", "given.1.echo").toYaml())
                .doesNotContain("expected").doesNotContain("actual").doesNotContain("validator");
    }

    @Test
    public void specialCharactersInNamesCanBeParsed() {
        String name = "echo \"a, b\" C:\\dir\n\u0001";
        String header = "X-\"Quoted\"\\";
        TestActionResult result = new TestActionResult(name, "actions.0." + name);
        var message = mock(Message.class);
        when(message.getHeaders()).thenReturn(Map.of(header, "foo"));
        when(message.getPayload(String.class)).thenReturn("Hello");
        result.setMessage(message);

        JsonNode json = JsonMapper.shared().readTree(result.toJson());
        assertThat(json.at("/name").asString()).isEqualTo(name);
        assertThat(json.at("/path").asString()).isEqualTo("actions.0." + name);
        assertThat(json.at("/message/headers").valueStream().map(node -> node.get("name").asString())).contains(header);

        Map<String, Object> yaml = new Yaml().load(result.toYaml());
        assertThat(yaml).containsEntry("name", name).containsEntry("path", "actions.0." + name);
        assertThat(result.toYaml()).contains("- name: \"X-\\\"Quoted\\\"\\\\\"\n");
    }

    @Test
    public void headerValuesCanBeParsedAsYaml() {
        Map<String, Object> headers = new LinkedHashMap<>();
        headers.put("path", "C:\\temp");
        headers.put("regex", "\\d+");
        headers.put("quoted", "say \"hi\"");
        headers.put("multiline", "first \"line\"\nsecond line\r\n");
        headers.put("object", List.of("a \"b\"", "c\nd"));
        headers.put("number", 5);
        headers.put("missing", null);
        var message = mock(Message.class);
        when(message.getHeaders()).thenReturn(headers);
        when(message.getPayload(String.class)).thenReturn("Hello");

        TestActionResult result = new TestActionResult("send", "actions.0.send");
        result.setMessage(message);

        JsonNode yaml = JsonMapper.shared().valueToTree(new Yaml().load(result.toYaml()));
        JsonNode json = JsonMapper.shared().readTree(result.toJson());
        assertThat(yaml.at("/message/headers").size()).isEqualTo(headers.size());
        assertThat(yaml.at("/message/headers")).isEqualTo(json.at("/message/headers"));
    }
}
