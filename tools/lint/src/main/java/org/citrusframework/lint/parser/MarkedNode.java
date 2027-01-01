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
import java.util.function.IntUnaryOperator;

import org.citrusframework.lint.model.Span;

/**
 * Ordered YAML fields or XML attributes, and sequence items or XML children.
 * Names are local for XML. Anonymous nodes use their value span as the key span.
 */
public record MarkedNode(Kind kind, String name, String namespace, String tag, String text,
                         Span keySpan, Span span, List<MarkedNode> fields, List<MarkedNode> items,
                         IntUnaryOperator offsetMap) {
    public enum Kind { MAPPING, SEQUENCE, SCALAR, ELEMENT, ATTRIBUTE }

    public MarkedNode {
        fields = List.copyOf(fields);
        items = List.copyOf(items);
    }

    public Optional<MarkedNode> field(String key) {
        return fields.stream().filter(field -> field.name().equals(key)).findFirst();
    }

    /** Map a decoded UTF-16 offset to an absolute source offset. */
    public int offset(int decodedOffset) {
        return offsetMap.applyAsInt(decodedOffset);
    }
}
