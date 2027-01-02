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

import java.util.List;
import java.util.Optional;
import java.util.function.IntUnaryOperator;
import java.util.stream.Stream;

public record ValueNode(String key, String text, Span keySpan, Span span, List<ValueNode> children,
                        IntUnaryOperator offsetMap) {
    public ValueNode {
        children = List.copyOf(children);
    }

    public int offset(int decodedOffset) {
        return offsetMap.applyAsInt(decodedOffset);
    }

    /** This value followed by all values nested in it. */
    public Stream<ValueNode> stream() {
        return Stream.concat(Stream.of(this), children.stream().flatMap(ValueNode::stream));
    }

    public Optional<ValueNode> field(String name) {
        return children.stream().filter(value -> value.key().equals(name)).findFirst();
    }

    public String text(String name) {
        return field(name).map(ValueNode::text).orElse("");
    }

    public List<ValueNode> entries(String name) {
        return field(name).map(ValueNode::children).orElseGet(List::of);
    }
}
