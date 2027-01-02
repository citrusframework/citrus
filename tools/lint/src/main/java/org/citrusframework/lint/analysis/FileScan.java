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

import java.util.ArrayList;
import java.util.List;

import org.citrusframework.lint.model.ActionNode;
import org.citrusframework.lint.model.Expression;
import org.citrusframework.lint.model.ValueNode;

/** The actions, values and expressions the built-in analysis visited while reading one file. */
public final class FileScan {
    private final List<ActionNode> actions = new ArrayList<>();
    private final List<ActionNode> containers = new ArrayList<>();
    private final List<ValueNode> matcherFields = new ArrayList<>();
    private final List<Expression> expressions = new ArrayList<>();

    void action(ActionNode node) {
        actions.add(node);
    }

    void container(ActionNode node) {
        containers.add(node);
    }

    void matcher(ValueNode field) {
        matcherFields.add(field);
    }

    void expressions(List<Expression> parsed) {
        expressions.addAll(parsed);
    }

    /** The actions the analysis visited, in walk order. */
    public List<ActionNode> actions() {
        return List.copyOf(actions);
    }

    /** The nodes the analysis visited in a container slot, in walk order. */
    public List<ActionNode> containers() {
        return List.copyOf(containers);
    }

    /** The message and validate values of the visited receive actions. */
    public List<ValueNode> matcherFields() {
        return List.copyOf(matcherFields);
    }

    /** The expressions the analysis parsed in the scanned values of the file. */
    public List<Expression> expressions() {
        return List.copyOf(expressions);
    }
}
