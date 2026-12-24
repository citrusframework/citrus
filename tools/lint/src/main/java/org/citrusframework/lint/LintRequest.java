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

package org.citrusframework.lint;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Immutable configuration for one lint run. Relative paths resolve against the base. */
public record LintRequest(Path base, List<Path> sources, List<Path> resourceRoots,
                          List<String> externalVariables, List<String> externalEndpoints,
                          boolean failOnError, boolean failOnWarning, Map<Path, Bindings> bindings) {
    /** Runtime inputs supplied by the harness for a single canonical source path. */
    public record Bindings(Set<String> variables, Set<String> templates) {
        public Bindings {
            variables = Set.copyOf(variables);
            templates = Set.copyOf(templates);
        }
    }

    public LintRequest(Path base, List<Path> sources, List<Path> resourceRoots,
                       List<String> externalVariables, List<String> externalEndpoints,
                       boolean failOnError, boolean failOnWarning) {
        this(base, sources, resourceRoots, externalVariables, externalEndpoints, failOnError, failOnWarning, Map.of());
    }

    public LintRequest {
        Objects.requireNonNull(base);
        bindings = Map.copyOf(bindings);
        sources = List.copyOf(sources);
        resourceRoots = List.copyOf(resourceRoots);
        externalVariables = List.copyOf(externalVariables);
        externalEndpoints = List.copyOf(externalEndpoints);
    }

    public static LintRequest defaults(Path base) {
        return new LintRequest(base, List.of(), List.of(), List.of(), List.of(), true, false);
    }
}
