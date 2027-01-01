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

package org.citrusframework.lint.analysis;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.citrusframework.lint.LintRequest;
import org.citrusframework.lint.catalog.CatalogBundle;
import org.citrusframework.lint.catalog.CatalogLoader;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DiscoveryTest {
    @TempDir
    Path base;
    static CatalogBundle assets;

    @BeforeAll
    static void load() throws IOException {
        var loader = DiscoveryTest.class.getClassLoader();
        try (var input = loader.getResourceAsStream("META-INF/citrus-lint/version.txt")) {
            assets = CatalogLoader.load(loader, new String(input.readAllBytes(), StandardCharsets.UTF_8).strip());
        }
    }

    static Inventory scan(Path base, List<Path> sources, Path... roots) {
        return Discovery.scan(new LintRequest(base, sources, List.of(roots), List.of(), List.of(), true, false), assets);
    }

    static List<String> ids(Inventory inventory) {
        return inventory.issues().stream().map(issue -> issue.rule().id()).toList();
    }

    static Path caller(Path path, String fields) throws IOException {
        return Files.writeString(path, "name: caller\nactions:\n  - apply-template: {" + fields + "}").toRealPath();
    }

    @Test
    void skipsNonDirectoryComponentsBeforeTryingOtherRoots() throws IOException {
        var root = Files.createDirectory(base.resolve("root"));
        Files.writeString(root.resolve("group"), "not a directory");
        var test = caller(root.resolve("test.yaml"), "file: group/item.yml");
        var missing = scan(base, List.of(test));
        assertEquals(List.of("template-unresolved"), ids(missing));
        assertEquals(1, missing.formats().size());
        var fallback = Files.createDirectories(base.resolve("fallback/group"));
        var target = Files.writeString(fallback.resolve("item.yml"), "name: item\nactions: []").toRealPath();
        var inventory = scan(base, List.of(test), fallback.getParent());
        assertEquals(List.of(), ids(inventory));
        assertEquals(List.of(target), inventory.graph().order());
    }

    @Test
    void ignoresInvalidCallsWhenResolvingEdges() throws IOException {
        var test = caller(base.resolve("test.citrus.template.yaml"), "file: absent.yml, unknown: true");
        assertEquals(List.of("dsl-schema-error"), ids(scan(base, List.of(test))));
        caller(test, "name: caller, unknown: true");
        var invalid = scan(base, List.of(test));
        assertEquals(List.of("dsl-schema-error"), ids(invalid));
        assertTrue(invalid.graph().edges().isEmpty());
    }

    @Test
    void followsOnlyAllowedTemplateTargets() throws IOException {
        var root = Files.createDirectory(base.resolve("root"));
        var extra = Files.createDirectory(base.resolve("root-extra"));
        var outside = Files.writeString(extra.resolve("item.yml"), "name: item\nactions: []");
        Files.createSymbolicLink(root.resolve("link"), extra);
        var test = caller(root.resolve("test.yaml"), "file: link/item.yml");
        var escape = scan(base, List.of(root));
        assertFalse(escape.formats().containsKey(outside.toRealPath()));
        assertEquals(List.of("template-unresolved"), ids(escape));
        assertEquals(List.of(), ids(scan(base, List.of(test), extra)));

        caller(test, "file: 'classpath:item.yml'");
        var item = Files.writeString(root.resolve("item.yml"), "name: item\nactions: []");
        assertEquals(List.of("template-ambiguous"), ids(scan(base, List.of(test), extra)));
        caller(test, "file: item.yml, name: missing");
        var local = scan(base, List.of(test), extra);
        assertTrue(local.issues().isEmpty(), local.issues()::toString);
        assertEquals(List.of(item.toRealPath()), local.graph().order());
        caller(test, "file: '" + outside.toUri() + "'");
        assertEquals(List.of(outside.toRealPath()), scan(base, List.of(test), extra).graph().order());
        for (var target : List.of("https://example.org/x.yml", "file://example.org/x.yml", "bad.txt", "item.xml")) {
            Files.writeString(root.resolve("item.xml"), "<template name='item'/>");
            caller(test, "file: '" + target + "'");
            assertEquals(List.of("template-unresolved"), ids(scan(base, List.of(test))), target);
        }
        caller(test, "file: '${path}', name: missing");
        assertTrue(scan(base, List.of(test)).issues().isEmpty());
        caller(test, "file: item.yml");
        Files.writeString(item, "[");
        assertEquals(List.of("dsl-parse-error"), ids(scan(base, List.of(test))));
        Files.write(item, new byte[] {(byte) 0xff});
        var unreadable = scan(base, List.of(test));
        assertEquals(2, unreadable.formats().size());
        assertEquals(List.of("lint-io"), ids(unreadable));
    }

    @Test
    void discoversOnlyDslFilesAndCountsSelectionsOnce() throws IOException {
        assertTrue(scan(base, List.of()).issues().isEmpty());
        assertEquals(List.of("lint-input"), ids(scan(base, List.of(Path.of("src/test/resources")))));
        var other = Files.writeString(base.resolve("notes.txt"), "");
        assertEquals(List.of("lint-input"), ids(scan(base, List.of(other))));
        Files.writeString(base.resolve("pom.xml"), "<project/>");
        Files.writeString(base.resolve("other.yml"), "name: ignored");
        var foreign = Files.writeString(base.resolve("foreign.xml"), "<test xmlns='urn:foreign'/>");
        assertEquals(List.of("dsl-root-error"), ids(scan(base, List.of(foreign))));
        var flat = Files.writeString(base.resolve("flat.yml"), "name: flat\nactions: []");
        var alias = Files.createSymbolicLink(base.resolve("copy.yaml"), flat);
        assertEquals(1, scan(base, List.of(flat, alias)).formats().size());
        Files.writeString(base.resolve("broken.yml"), "name: broken\nactions: [");
        Files.writeString(base.resolve("broken.xml"), "<test><");
        for (var suffix : List.of("Test.xml", "IT.xml", ".citrus.yaml", ".citrus.it.yml", ".citrus.test.xml",
                ".citrus-test.yaml", ".citrus-it.xml", ".citrus.template.yml")) {
            Files.writeString(base.resolve("case" + suffix), "<[");
        }
        var inventory = scan(base, List.of(base));
        assertEquals(11, inventory.formats().size(), inventory::toString);
        assertEquals(10, inventory.issues().size());
    }
}
