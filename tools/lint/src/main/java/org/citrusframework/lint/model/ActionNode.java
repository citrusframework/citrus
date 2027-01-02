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
import java.util.stream.Stream;

public record ActionNode(String kind, List<ValueNode> values, List<Group> groups, Span span, boolean invalid) {
    public record Group(String name, List<ActionNode> actions) {
        public Group {
            actions = List.copyOf(actions);
        }
    }

    public ActionNode {
        values = List.copyOf(values);
        groups = List.copyOf(groups);
    }

    /** This action followed by all actions nested in it. */
    public Stream<ActionNode> stream() {
        return Stream.concat(Stream.of(this),
                groups.stream().flatMap(group -> group.actions().stream()).flatMap(ActionNode::stream));
    }

    public Optional<ValueNode> field(String name) {
        return values.stream().filter(value -> value.key().equals(name)).findFirst();
    }

    public String text(String name) {
        return field(name).map(ValueNode::text).orElse("");
    }

    public List<ValueNode> entries(String name) {
        return field(name).map(ValueNode::children).orElseGet(List::of);
    }
}
