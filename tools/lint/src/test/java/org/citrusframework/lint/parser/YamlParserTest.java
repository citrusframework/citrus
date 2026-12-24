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

package org.citrusframework.lint.parser;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.citrusframework.lint.model.Source;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class YamlParserTest {
    @Test
    void rejectsUnsafeYamlAndPreservesScalarLocations() {
        for (String yaml : new String[]{"a: 1\na: 2", "&a [*a]", "!!java.lang.String hi",
                "!custom {}", "---\na\n---\nb", "x: [", "",
                "x: \"\\UFFFFFFFF\"", "x: \"\\U00110000\""}) {
            rejected(yaml, Limits.defaults());
        }

        String yaml = "n: '001'\r\nmsg: >-\r\n  hi\r\n  ${name}\r\nref: \"😀${id}\"";
        var source = new Source(Path.of("test.yaml"), Source.Format.YAML, yaml);
        var fields = YamlParser.parse(source, Limits.defaults()).root().orElseThrow().fields();
        assertEquals("001", fields.getFirst().text());
        assertEquals("tag:yaml.org,2002:str", fields.getFirst().tag());
        var folded = fields.get(1);
        assertEquals("hi ${name}", folded.text());
        assertEquals(2, source.position(folded.offset(3)).line());
        assertEquals(yaml.indexOf("msg"), folded.keySpan().start());
        assertEquals(yaml.indexOf("${id}"), fields.getLast().offset(2));
    }

    @Test
    void retainsLocationsAfterSupplementaryCharactersAndAnchors() {
        String yaml = "a: 😀\r\nb: &label \"see ${id}\"\r\nc: *label";
        var root = parse(yaml, Limits.defaults()).root().orElseThrow();
        var value = root.field("b").orElseThrow();
        assertEquals(yaml.indexOf("b:"), value.keySpan().start());
        assertEquals(yaml.indexOf("${id}"), value.offset(4));
        assertEquals(value.span(), root.field("c").orElseThrow().span());
    }

    @Test
    void boundsInputBeforeDecoding(@TempDir Path dir) throws IOException {
        Limits limits = new Limits(4, 3, 1, 10);
        Path path = dir.resolve("test.yaml");
        Files.writeString(path, "😀");
        assertEquals("😀", limits.read(path, Source.Format.YAML).text());
        Files.writeString(path, "😀a");
        assertThrows(IOException.class, () -> limits.read(path, Source.Format.YAML));
        boundary(limits, "😀", "😀a");
    }

    @Test
    void enforcesDepthAliasesAndExpandedNodeBoundaries() {
        boundary(new Limits(100, 2, 5, 50), "[[a]]", "[[[a]]]");
        boundary(new Limits(100, 5, 1, 50), "[&a x, *a]", "[&a x, *a, *a]");
        boundary(new Limits(100, 5, 1, 50), "[&a [], *a]", "[&a [], *a, *a]");
        boundary(new Limits(100, 5, 5, 5), "[&a [x], *a]", "[&a [x], *a, y]");
    }

    private void boundary(Limits limits, String at, String over) {
        var parsed = parse(at, limits);
        assertTrue(parsed.root().isPresent(), parsed.diagnostics().toString());
        rejected(over, limits);
    }

    private void rejected(String yaml, Limits limits) {
        Parsed unsafe = parse(yaml, limits);
        assertTrue(unsafe.root().isEmpty(), yaml);
        assertEquals("dsl-parse-error", unsafe.diagnostics().getFirst().rule().id());
    }

    private Parsed parse(String yaml, Limits limits) {
        return YamlParser.parse(new Source(Path.of("test.yaml"), Source.Format.YAML, yaml), limits);
    }
}
