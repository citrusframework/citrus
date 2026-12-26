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

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.citrusframework.lint.model.ActionNode;
import org.citrusframework.lint.model.Diagnostic;
import org.citrusframework.lint.model.Span;
import org.citrusframework.lint.model.ValueNode;

/** Immutable flow input. Invalid writes retain their target for local cascade suppression. */
public sealed interface Operation {
    Span span();

    record Read(String name, Span span, boolean endpoint, boolean conditional) implements Operation {
        public Read(String name, Span span, boolean endpoint) {
            this(name, span, endpoint, false);
        }
    }

    record Write(String name, Span span, boolean endpoint, boolean invalid) implements Operation { }

    record Finding(Diagnostic diagnostic) implements Operation {
        public Span span() {
            return diagnostic.span();
        }
    }

    record Call(ActionNode node, Map<String, List<Operation>> bindings) implements Operation {
        public Call {
            var copy = new LinkedHashMap<String, List<Operation>>();
            bindings.forEach((name, operations) -> copy.put(name, List.copyOf(operations)));
            bindings = Collections.unmodifiableMap(copy);
        }

        public Call(ActionNode node) {
            this(node, Map.of());
        }

        public Span span() {
            return node.span();
        }

        public List<ValueNode> parameters() {
            return node.entries("parameters");
        }
    }

    record Branch(String name, List<Operation> actions) {
        public Branch {
            actions = List.copyOf(actions);
        }
    }

    /** Keep loop conditions separate so the transfer step can handle post-test loops. */
    record Group(ActionNode node, List<Branch> groups, String index, List<Operation> condition) implements Operation {
        public Group {
            groups = List.copyOf(groups);
            condition = List.copyOf(condition);
        }

        public Span span() {
            return node.span();
        }
    }
}
