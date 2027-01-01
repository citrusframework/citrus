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

package org.citrusframework.report;

import org.citrusframework.context.TestContext;

/**
 * Optional listener that is told about each test variable that is set.
 * <p>
 * Implementations get registered like any other {@link TestActionListener}: a listener that implements both interfaces
 * receives the variables in addition to the regular test action events.
 */
public interface TestVariableListener {

    /**
     * Invoked after a variable was stored with {@link TestContext#setVariable(String, Object)}, in the thread that sets
     * the variable. Changes of the map in {@link TestContext#getVariables()} are not reported.
     * <p>
     * An implementation must not set variables itself. An exception is only logged: the variable is set, and the test goes on.
     *
     * @param name the name of the variable without prefix and suffix
     * @param value the value, never null. It can be a secret, so take care where it is written to.
     * @param context the test context that has the variable
     */
    void onVariableSet(String name, Object value, TestContext context);
}
