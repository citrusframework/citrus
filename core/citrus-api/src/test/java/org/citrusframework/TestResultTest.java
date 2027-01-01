package org.citrusframework;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.citrusframework.exceptions.CitrusRuntimeException;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.citrusframework.TestResult.RESULT.FAILURE;
import static org.citrusframework.TestResult.RESULT.SKIP;
import static org.citrusframework.TestResult.RESULT.SUCCESS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class TestResultTest {

    @Test
    public void isSuccess() {
        var fixture = new TestResult(SUCCESS, "isSuccess", getClass().getSimpleName());

        assertTrue(fixture.isSuccess());
        assertFalse(fixture.isFailed());
        assertFalse(fixture.isSkipped());
    }

    @Test
    public void isFailed() {
        var fixture = new TestResult(FAILURE, "isFailed", getClass().getSimpleName());

        assertFalse(fixture.isSuccess());
        assertTrue(fixture.isFailed());
        assertFalse(fixture.isSkipped());
    }

    @Test
    public void isSkipped() {
        var fixture = new TestResult(SKIP, "isSkipped", getClass().getSimpleName());

        assertFalse(fixture.isSuccess());
        assertFalse(fixture.isFailed());
        assertTrue(fixture.isSkipped());
    }

    @Test
    public void nullTestResult() {
        var fixture = new TestResult(null, "nullTestResult", getClass().getSimpleName());

        assertFalse(fixture.isSuccess());
        assertFalse(fixture.isFailed());
        assertFalse(fixture.isSkipped());
    }

    @Test
    void minimalToString() {
        var fixture = new TestResult(SUCCESS, "minimalToString", getClass().getSimpleName());

        assertEquals("TestResult[testName=minimalToString, className=TestResultTest, result=SUCCESS]", fixture.toString());
    }

    @Test
    void toStringWithParameters() {
        var fixture = new TestResult(FAILURE, "toStringWithParameters", getClass().getSimpleName());
        fixture.getParameters().put("parameter 1", "value 1");
        fixture.getParameters().put("parameter 2", "value 2");

        assertEquals("TestResult[testName=toStringWithParameters, className=TestResultTest, parameters=[parameter 1=value 1, parameter 2=value 2], result=FAILURE]", fixture.toString());
    }

    @Test
    void toStringWithDuration() {
        var fixture = new TestResult(SKIP, "toStringWithDuration", getClass().getSimpleName());
        fixture.withDuration(Duration.ofMillis(1234L));

        assertEquals("TestResult[testName=toStringWithDuration, className=TestResultTest, result=SKIP, duration=1234ms]", fixture.toString());
    }

    @Test
    public void failedActionIsWrittenAsObject() {
        TestResult result = TestResult.failed("broken", "BrokenTest", new CitrusRuntimeException("boom"))
                .withFailedAction("run", "when.1.run");

        assertThat(result.getFailedActionName()).isEqualTo("run");
        assertThat(result.getFailedActionPath()).isEqualTo("when.1.run");

        assertThat(result.toJson()).contains("\"failedAction\": { \"name\": \"run\", \"path\": \"when.1.run\" }");
        assertThat(result.toYaml()).contains("failedAction:\n  name: \"run\"\n  path: \"when.1.run\"\n");
    }

    @Test
    public void failedActionIsOmittedWhenNameOrPathIsMissing() {
        assertThat(TestResult.failed("broken", "BrokenTest", "boom").withFailedAction(null, "when.1.run").toJson())
                .doesNotContain("failedAction");
        assertThat(TestResult.failed("broken", "BrokenTest", "boom").withFailedAction("run", null).toYaml())
                .doesNotContain("failedAction");
    }

    @Test
    public void multilineFailureFieldsCanBeParsed() {
        TestResult result = TestResult.failed("broken", "BrokenTest",
                new CitrusRuntimeException("first\r\nsecond\rthird\nfourth"));

        Map<String, Object> json = new Yaml().load(result.toJson());
        Map<String, Object> yaml = new Yaml().load(result.toYaml());

        String error = "first\r\nsecond\rthird\nfourth";
        assertThat(json.get("errorMessage")).isEqualTo(error);
        assertThat((String) json.get("cause")).endsWith(error);
        assertThat(yaml.get("errorMessage")).isEqualTo("first\nsecond\nthird\nfourth\n");
        assertThat((String) yaml.get("cause")).endsWith("first\nsecond\nthird\nfourth\n");
    }

    @Test
    public void copyHasIndependentFailedActionAndParameters() {
        TestResult original = TestResult.failed("broken", "BrokenTest", "boom");
        original.getParameters().put("key", "value");
        original.withDuration(Duration.ofMillis(10));

        TestResult copy = original.copy().withFailedAction("run", "when.1.run");
        copy.getParameters().put("other", "value");

        assertThat(copy.getFailedActionName()).isEqualTo("run");
        assertThat(copy.getFailedActionPath()).isEqualTo("when.1.run");
        assertThat(copy.getDuration()).isEqualTo(Duration.ofMillis(10));
        assertThat(copy.getParameters()).containsEntry("key", "value").containsEntry("other", "value");
        assertThat(original.getFailedActionName()).isNull();
        assertThat(original.getFailedActionPath()).isNull();
        assertThat(original.getParameters()).containsOnly(Map.entry("key", "value"));
    }

    @Test
    public void failedActionIsOmittedWhenNotSet() {
        TestResult result = TestResult.failed("broken", "BrokenTest", "boom");

        assertThat(result.getFailedActionName()).isNull();
        assertThat(result.getFailedActionPath()).isNull();
        assertThat(result.toJson()).doesNotContain("failedAction");
        assertThat(result.toYaml()).doesNotContain("failedAction");
    }

    @Test
    public void copyDoesNotAliasMutableParameterValues() {
        var list = new ArrayList<>(List.of("a"));
        var map = new HashMap<>(Map.of("key", "value"));
        var array = new String[] { "a" };

        TestResult original = TestResult.failed("broken", "BrokenTest", "boom");
        original.getParameters().put("list", list);
        original.getParameters().put("map", map);
        original.getParameters().put("array", array);

        TestResult copy = original.copy();

        list.add("b");
        map.put("other", "value");
        array[0] = "b";

        assertThat(copy.getParameters().get("list")).isEqualTo(List.of("a"));
        assertThat(copy.getParameters().get("map")).isEqualTo(Map.of("key", "value"));
        assertThat((String[]) copy.getParameters().get("array")).containsExactly("a");
    }

    @Test
    public void sourceLocationIsWrittenToJsonAndYaml() {
        TestResult result = TestResult.failed("broken", "BrokenTest", "boom")
                .withSourceLocation(new TestSourceLocation("orders.citrus.it.yaml", 23, 5));

        assertThat(result.getSourceLocation()).isEqualTo(new TestSourceLocation("orders.citrus.it.yaml", 23, 5));
        assertThat(result.toJson()).contains("\"sourceLocation\": \"orders.citrus.it.yaml:23:5\"");
        assertThat(result.toYaml()).contains("sourceLocation: \"orders.citrus.it.yaml:23:5\"");
        assertThat(result.toString()).contains("sourceLocation=orders.citrus.it.yaml:23:5");
    }

    @Test
    public void sourceLocationIsOmittedWhenNotSetAndCopied() {
        TestResult result = TestResult.failed("broken", "BrokenTest", "boom");
        assertThat(result.getSourceLocation()).isNull();
        assertThat(result.toJson()).doesNotContain("sourceLocation");
        assertThat(result.toYaml()).doesNotContain("sourceLocation");

        var location = new TestSourceLocation("orders.citrus.it.yaml", 23);
        result.withSourceLocation(location);
        assertThat(result.copy().getSourceLocation()).isEqualTo(location);
    }

    @Test
    public void specialCharactersInTextFieldsCanBeParsed() {
        String name = "row ([1] \"first\") C:\\dir\t\u0001";
        TestResult result = TestResult.failed(name, "Broken\"Test", "boom")
                .withFailureType("type \"a\"")
                .withFailedAction("run \"it\"", "when.1.run \"it\"");
        result.getParameters().put("param \"p\"", "value \"v\"");

        JsonNode json = JsonMapper.shared().readTree(result.toJson());
        assertThat(json.at("/name").asString()).isEqualTo(name);
        assertThat(json.at("/className").asString()).isEqualTo("Broken\"Test");
        assertThat(json.at("/failureType").asString()).isEqualTo("type \"a\"");
        assertThat(json.at("/failedAction/name").asString()).isEqualTo("run \"it\"");
        assertThat(json.at("/failedAction/path").asString()).isEqualTo("when.1.run \"it\"");
        assertThat(json.at("/parameters/0/name").asString()).isEqualTo("param \"p\"");
        assertThat(json.at("/parameters/0/value").asString()).isEqualTo("value \"v\"");
    }

    @Test
    public void specialCharactersInNamesCanBeParsedAsYaml() {
        String name = "row ([1] \"first\") C:\\dir\t\u0001";
        TestResult result = TestResult.failed(name, "BrokenTest", "boom")
                .withFailedAction("run \"it\"", "when.1.run \"it\"");

        Map<String, Object> yaml = new Yaml().load(result.toYaml());
        assertThat(yaml).containsEntry("name", name)
                .containsEntry("failedAction", Map.of("name", "run \"it\"", "path", "when.1.run \"it\""));
    }

    @Test
    public void missingTestNameIsWrittenAsText() {
        assertThat(TestResult.success(null, "FooTest").toJson()).startsWith("{ \"name\": \"null\"");
    }

    @Test
    public void allParametersCanBeParsedAsYaml() {
        TestResult result = TestResult.success("row", "FooTest");
        result.getParameters().put("first", "C:\\temp");
        result.getParameters().put("second", "say \"hi\"\nagain");

        JsonNode yaml = JsonMapper.shared().valueToTree(new Yaml().load(result.toYaml()));
        JsonNode json = JsonMapper.shared().readTree(result.toJson());
        assertThat(yaml.at("/parameters").size()).isEqualTo(2);
        assertThat(yaml.at("/parameters")).isEqualTo(json.at("/parameters"));
    }

    @Test
    public void parametersKeepTheirOrder() {
        Map<String, Object> parameters = new LinkedHashMap<>();
        List<String> names = List.of("zulu", "alpha", "mike", "bravo", "yankee", "charlie");
        names.forEach(name -> parameters.put(name, name + "-value"));

        TestResult result = TestResult.success("row", "FooTest", parameters);

        assertThat(result.getParameters().keySet()).containsExactlyElementsOf(names);
        assertThat(result.copy().getParameters().keySet()).containsExactlyElementsOf(names);
    }

    @Test
    public void failureStackCanBeParsed() {
        String stack = "org.example.FooException: say \"hi\"\n\tat org.example.Foo.bar(Foo.java:1)\nCaused by: C:\\temp";
        TestResult result = TestResult.failed("broken", "BrokenTest", "boom").withFailureStack(stack);

        JsonNode json = JsonMapper.shared().readTree(result.copy().toJson());
        Map<String, Object> yaml = new Yaml().load(result.copy().toYaml());

        assertThat(json.at("/failureStack").asString()).isEqualTo(stack);
        assertThat((String) yaml.get("failureStack")).isEqualToIgnoringNewLines(stack);
    }

    @Test
    public void startTimeIsWrittenInUtcWithMilliseconds() {
        TestResult result = TestResult.success("fooTest", "FooTest")
                .withStartTime(Instant.parse("2026-01-15T10:15:30.120456Z"))
                .withDuration(Duration.ofMillis(250));

        JsonNode json = JsonMapper.shared().readTree(result.copy().toJson());
        Map<String, Object> yaml = new Yaml().load(result.copy().toYaml());

        assertThat(json.at("/startTime").asString()).isEqualTo("2026-01-15T10:15:30.120Z");
        assertThat(yaml).containsEntry("startTime", "2026-01-15T10:15:30.120Z").containsEntry("duration", 250);
        assertThat(result.toString()).contains("startTime=2026-01-15T10:15:30.120Z, duration=250ms");
    }

    @Test
    public void startTimeKeepsZeroMilliseconds() {
        TestResult result = TestResult.success("fooTest", "FooTest").withStartTime(Instant.parse("2026-01-15T10:15:30Z"));

        assertThat(result.toJson()).contains("\"startTime\": \"2026-01-15T10:15:30.000Z\"");
    }

    @Test
    public void unknownStartTimeIsLeftOut() {
        TestResult result = TestResult.skipped("fooTest", "FooTest").withStartTime(null);

        assertThat(result.getStartTime()).isNull();
        assertThat(result.toJson()).doesNotContain("startTime");
        assertThat(result.toYaml()).doesNotContain("startTime");
    }
}
