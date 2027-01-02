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

package org.citrusframework.lint.model;

import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

public record DslFile(Source source, Kind kind, Root root) {
    public enum Kind { TEST, SUITE, TEMPLATE }

    public sealed interface Root permits TestCase, Suite, Template {
        String name();
    }

    /** All actions of the document, including nested actions, cleanup actions and suite hooks. */
    public List<ActionNode> actions() {
        var actions = switch (root) {
            case TestCase test -> actions(test);
            case Template template -> template.actions().stream();
            case Suite suite -> Stream.of(suite.beforeAll().stream(), suite.beforeEach().stream(),
                    suite.tests().stream().flatMap(DslFile::actions),
                    suite.afterEach().stream(), suite.afterAll().stream()).flatMap(phase -> phase);
        };
        return actions.flatMap(ActionNode::stream).toList();
    }

    private static Stream<ActionNode> actions(TestCase test) {
        return Stream.concat(test.actions().stream(), test.cleanup().stream());
    }

    public Path path() {
        return source.path();
    }

    public Source.Format format() {
        return source.format();
    }
}
