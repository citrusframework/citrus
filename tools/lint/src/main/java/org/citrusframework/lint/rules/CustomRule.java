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

package org.citrusframework.lint.rules;

import java.util.Objects;

/** Identifies a finding of a rule that is not part of the built-in {@link Rule} set. */
public record CustomRule(String id, Rule.Severity severity) implements RuleDescriptor {
    public CustomRule {
        Objects.requireNonNull(id);
        Objects.requireNonNull(severity);
    }
}
