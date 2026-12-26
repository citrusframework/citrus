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

import java.util.Map;

import org.citrusframework.TestActionResult;
import org.citrusframework.TestResource;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class TestResourceResultTest {

    @Test
    public void readsValuesFromResourceWhenSerialized() {
        TestResource resource = mock(TestResource.class);
        when(resource.getName()).thenReturn("broken");
        when(resource.getId()).thenReturn("4242");
        when(resource.getStatus()).thenReturn("exited with code 1");
        when(resource.getError()).thenReturn("Unknown component: bogus");
        when(resource.getOutputTail(20)).thenReturn("line 1\nline 2");

        TestResourceResult result = new TestResourceResult(resource, "given.1.run");
        result.setOutputFile("/tmp/broken.log");

        assertThat(result.toJson())
                .contains("\"name\": \"broken\"")
                .contains("\"id\": \"4242\"")
                .contains("\"status\": \"exited with code 1\"")
                .contains("\"error\": \"Unknown component: bogus\"")
                .contains("\"outputTail\": \"line 1\\nline 2\"")
                .contains("\"outputFile\": \"/tmp/broken.log\"")
                .contains("\"path\": \"given.1.run\"");
    }

    @Test
    public void omitsNullValues() {
        TestResource resource = mock(TestResource.class);
        when(resource.getName()).thenReturn("kafka");
        when(resource.getStatus()).thenReturn("running");
        when(resource.getOutputTail(20)).thenReturn("");

        assertThat(new TestResourceResult(resource, "given.1.start").toJson())
                .doesNotContain("\"id\"").doesNotContain("\"error\"").doesNotContain("\"outputFile\"");
    }

    @Test
    public void readsResourceValuesAtSerializationTime() {
        TestResource resource = mock(TestResource.class);

        TestResourceResult result = new TestResourceResult(resource, "given.1.run");

        when(resource.getName()).thenReturn("kafka");
        when(resource.getId()).thenReturn("4242");
        when(resource.getStatus()).thenReturn("running");
        when(resource.getOutputTail(20)).thenReturn("started");

        assertThat(result.toJson())
                .contains("\"name\": \"kafka\"")
                .contains("\"id\": \"4242\"")
                .contains("\"status\": \"running\"")
                .contains("\"outputTail\": \"started\"");
    }

    @Test
    public void writesResourceValuesAsYaml() {
        TestResource resource = mock(TestResource.class);
        when(resource.getName()).thenReturn("broken");
        when(resource.getStatus()).thenReturn("exited with code 1");
        when(resource.getError()).thenReturn("Unknown component: bogus");
        when(resource.getOutputTail(20)).thenReturn("line 1\nline 2");

        TestResourceResult result = new TestResourceResult(resource, "given.1.run");
        result.setOutputFile("/tmp/broken.log");

        assertThat(result.toYaml())
                .contains("name: \"broken\"")
                .contains("status: \"exited with code 1\"")
                .contains("error: |\n  Unknown component: bogus\n")
                .contains("outputTail: |\n  line 1\n  line 2\n")
                .contains("outputFile: \"/tmp/broken.log\"")
                .contains("path: \"given.1.run\"");
    }

    @Test
    public void escapesControlCharactersInJson() {
        TestResource resource = mock(TestResource.class);
        when(resource.getName()).thenReturn("broken");
        when(resource.getStatus()).thenReturn("exited with code 1");
        when(resource.getError()).thenReturn("\u001B[31mUnknown component: bogus\u001B[0m");
        when(resource.getOutputTail(20)).thenReturn("line 1\n\u001B[31mline 2\u001B[0m");

        assertThat(new TestResourceResult(resource, "given.1.run").toJson())
                .contains("\"error\": \"\\u001b[31mUnknown component: bogus\\u001b[0m\"")
                .contains("\"outputTail\": \"line 1\\n\\u001b[31mline 2\\u001b[0m\"");
    }

    @Test
    public void escapesBackslashInJson() {
        TestResource resource = mock(TestResource.class);
        when(resource.getName()).thenReturn("broken");
        when(resource.getStatus()).thenReturn("exited with code 1");
        when(resource.getOutputTail(20)).thenReturn("C:\\logs\\broken.log");

        TestResourceResult result = new TestResourceResult(resource, "given.1.run");
        result.setOutputFile("C:\\logs\\broken.log");

        assertThat(result.toJson())
                .contains("\"outputTail\": \"C:\\\\logs\\\\broken.log\"")
                .contains("\"outputFile\": \"C:\\\\logs\\\\broken.log\"");
    }

    @Test
    public void indentsContinuationLinesOfYamlValues() {
        TestResource resource = mock(TestResource.class);
        when(resource.getName()).thenReturn("say \"hi\"");
        when(resource.getStatus()).thenReturn("line 1\nline 2");
        when(resource.getOutputTail(20)).thenReturn("first\nsecond");

        TestResourceResult result = new TestResourceResult(resource, "given.1.run");
        result.setOutputFile("/tmp/broken.log");

        assertThat(result.toYaml())
                .contains("name: |\n  say \"hi\"\n")
                .contains("status: |\n  line 1\n  line 2\n")
                .contains("outputTail: |\n  first\n  second\n")
                .contains("outputFile: \"/tmp/broken.log\"")
                .contains("path: \"given.1.run\"");
    }

    @Test
    public void writesPropertiesInStableOrder() {
        TestResource resource = mock(TestResource.class);
        when(resource.getName()).thenReturn("kafka");
        when(resource.getId()).thenReturn("4242");
        when(resource.getStatus()).thenReturn("running");
        when(resource.getError()).thenReturn("boom");
        when(resource.getOutputTail(20)).thenReturn("last line");
        TestResourceResult result = new TestResourceResult(resource, "given.1.start");
        result.setOutputFile("/tmp/kafka.log");

        assertThat(result.toJson()).isEqualTo("{ \"name\": \"kafka\", \"id\": \"4242\", " +
                "\"status\": \"running\", \"error\": \"boom\", \"outputTail\": \"last line\", " +
                "\"outputFile\": \"/tmp/kafka.log\", \"path\": \"given.1.start\" }");
        assertThat(result.toYaml()).isEqualTo("name: \"kafka\"\n" +
                "id: \"4242\"\n" +
                "status: \"running\"\n" +
                "error: |\n" +
                "  boom\n" +
                "outputTail: |\n" +
                "  last line\n" +
                "outputFile: \"/tmp/kafka.log\"\n" +
                "path: \"given.1.start\"\n");
    }

    @Test
    public void writesWindowsOutputPathAsValidYaml() {
        TestResourceResult result = new TestResourceResult("broken", "4242", "exited with code 1",
                null, "C:\\Users\\alice\\report.log", "given.1.run");

        Map<String, Object> yaml = new Yaml().load(result.toYaml());

        assertThat(yaml).containsEntry("outputFile", "C:\\Users\\alice\\report.log");
    }

    @Test
    public void writesIsolatedCarriageReturnAsValidYaml() {
        TestResource resource = mock(TestResource.class);
        when(resource.getName()).thenReturn("broken");
        when(resource.getOutputTail(20)).thenReturn("first\rsecond");

        Map<String, Object> yaml = new Yaml().load(new TestResourceResult(resource, "given.1.run").toYaml());

        assertThat(yaml).containsEntry("outputTail", "first\nsecond\n");
    }

    @Test
    public void writesPlainValues() {
        TestResourceResult result = new TestResourceResult("kafka", "4242", "exited with code 1",
                "Unknown component: bogus", "/tmp/kafka.log", "given.1.start");

        assertThat(result.getName()).isEqualTo("kafka");
        assertThat(result.getId()).isEqualTo("4242");
        assertThat(result.getStatus()).isEqualTo("exited with code 1");
        assertThat(result.getError()).isEqualTo("Unknown component: bogus");
        assertThat(result.getOutputFile()).isEqualTo("/tmp/kafka.log");
        assertThat(result.getPath()).isEqualTo("given.1.start");

        assertThat(result.toJson())
                .contains("\"name\": \"kafka\"")
                .contains("\"id\": \"4242\"")
                .contains("\"status\": \"exited with code 1\"")
                .contains("\"error\": \"Unknown component: bogus\"")
                .contains("\"outputFile\": \"/tmp/kafka.log\"")
                .contains("\"path\": \"given.1.start\"");

        assertThat(result.toYaml())
                .contains("name: \"kafka\"")
                .contains("id: \"4242\"")
                .contains("status: \"exited with code 1\"")
                .contains("error: |\n  Unknown component: bogus\n")
                .contains("outputFile: \"/tmp/kafka.log\"")
                .contains("path: \"given.1.start\"");
    }

    @Test
    public void yamlPathMatchesPathOfAction() {
        String path = "actions.0.run \"it\"";
        TestResourceResult resource = new TestResourceResult("kafka", "4242", "running", null, null, path);
        TestActionResult action = new TestActionResult("run \"it\"", path);

        Map<String, Object> resourceYaml = new Yaml().load(resource.toYaml());
        Map<String, Object> actionYaml = new Yaml().load(action.toYaml());

        assertThat(resourceYaml.get("path")).isEqualTo(path).isEqualTo(actionYaml.get("path"));
    }
}
