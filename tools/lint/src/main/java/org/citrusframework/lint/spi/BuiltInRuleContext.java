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

package org.citrusframework.lint.spi;

import java.util.List;

import org.citrusframework.lint.model.ActionNode;
import org.citrusframework.lint.model.ValueNode;

/**
 * Read-only view on the data the built-in analysis collected for a file. The built-in rules run through this
 * context, so they see the same walk the state analysis used. Not part of the extension API for custom rules.
 */
public interface BuiltInRuleContext extends LintRuleContext {

    /** The actions the built-in analysis visited while reading this file, in walk order. */
    List<ActionNode> visitedActions();

    /** The nodes the built-in analysis visited in a container slot, in walk order. */
    List<ActionNode> visitedContainers();

    /** The message and validate values of the visited receive actions whose validation matchers are scanned. */
    List<ValueNode> matcherFields();
}
