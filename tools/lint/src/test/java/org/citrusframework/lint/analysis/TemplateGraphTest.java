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
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import org.citrusframework.lint.model.TestCase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.citrusframework.lint.analysis.DiscoveryTest.caller;
import static org.citrusframework.lint.analysis.DiscoveryTest.ids;
import static org.citrusframework.lint.analysis.DiscoveryTest.scan;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TemplateGraphTest {
    @TempDir
    Path base;

    @Test
    void ordersTransitiveDependenciesAndFindsCycles() throws IOException {
        DiscoveryTest.load();
        var test = caller(base.resolve("test.yaml"), "file: a.yaml");
        var a = caller(base.resolve("a.yaml"), "file: b.yml");
        var b = caller(base.resolve("b.yml"), "file: a.yaml");
        var forward = scan(base, List.of(test, a, b));
        var reverse = scan(base, List.of(b, a, test));
        assertEquals(forward.issues(), reverse.issues());
        assertEquals(List.of("template-cycle"), ids(forward));
        assertEquals(a, forward.issues().getFirst().path());
        assertEquals(Set.of(a, b), forward.graph().cyclic());
        assertTrue(forward.graph().order().isEmpty());
        caller(b, "file: b.yml");
        var self = scan(base, List.of(test));
        assertEquals(List.of("template-cycle"), ids(self));
        assertEquals(Set.of(b), self.graph().cyclic());
        Files.writeString(b, "name: inner\nactions: []");
        var valid = scan(base, List.of(test));
        assertEquals(List.of(b, a), valid.graph().order());
        var root = (TestCase) valid.files().get(test).root();
        assertEquals(a, valid.graph().edges().get(root.actions().getFirst().span()));
    }

    @Test
    void resolvesNamesOnlyFromUniqueDeclarations() throws IOException {
        DiscoveryTest.load();
        var test = caller(base.resolve("test.yaml"), "name: ref");
        var a = Files.writeString(base.resolve("a.citrus.template.yml"), "name: ref\nactions: []");
        assertTrue(scan(base, List.of(base)).issues().isEmpty());
        Files.copy(a, base.resolve("b.citrus.template.yml"));
        assertEquals(List.of("template-ambiguous"), ids(scan(base, List.of(base))));
        caller(test, "name: unknown");
        assertEquals(List.of("template-unresolved"), ids(scan(base, List.of(base))));
    }
}
