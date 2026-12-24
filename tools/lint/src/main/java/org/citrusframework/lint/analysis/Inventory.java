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

import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.citrusframework.lint.model.Diagnostic;
import org.citrusframework.lint.model.DslFile;
import org.citrusframework.lint.model.Source;
import org.citrusframework.lint.model.Span;

/** Formats include failed selections. Only usable documents have a model. */
public record Inventory(Map<Path, Source.Format> formats, Map<Path, DslFile> files,
                        List<Diagnostic> issues, TemplateGraph graph, Map<Span, List<String>> propertyNames) {
    public Inventory {
        formats = Collections.unmodifiableMap(new TreeMap<>(formats));
        files = Collections.unmodifiableMap(new TreeMap<>(files));
        issues = List.copyOf(issues);
        propertyNames = Map.copyOf(propertyNames);
    }
}
