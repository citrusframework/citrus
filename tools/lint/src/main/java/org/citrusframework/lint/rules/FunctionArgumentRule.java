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

/** Reports literal function arguments that do not match the parameter schema. */
public final class FunctionArgumentRule extends FunctionRule {

    public FunctionArgumentRule(FunctionChecks checks) {
        super(checks, Rule.FUNCTION_ARGUMENT, "Reports literal function arguments that do not match the parameter schema.");
    }
}
