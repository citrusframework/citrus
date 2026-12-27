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

import java.util.List;
import java.util.Optional;

import org.citrusframework.lint.model.Diagnostic;
import org.citrusframework.lint.model.Source;

public record Parsed(Source source, Optional<MarkedNode> root, List<Diagnostic> diagnostics) {
    public Parsed {
        diagnostics = List.copyOf(diagnostics);
    }

    public static Parsed success(Source source, MarkedNode root) {
        return new Parsed(source, Optional.of(root), List.of());
    }

    public static Parsed failure(Source source, Diagnostic diagnostic) {
        return new Parsed(source, Optional.empty(), List.of(diagnostic));
    }
}
