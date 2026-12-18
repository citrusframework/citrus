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

package org.citrusframework.api.container;

import java.util.List;

import org.citrusframework.TestAction;

/**
 * Container interface describing all test action containers that hold several embedded test actions
 * to execute.
 *
 */
public interface TestActionContainer extends TestAction {

    /**
     * Sets the embedded test actions to execute within this container.
     */
    TestActionContainer setActions(List<TestAction> actions);

    /**
     * Get the embedded test actions within this container.
     */
    List<TestAction> getActions();

    /**
     * Get the number of embedded actions in this container.
     */
    long getActionCount();

    /**
     * Adds one to many test actions to the nested action list.
     */
    TestActionContainer addTestActions(TestAction ... action);

    /**
     * Adds a test action to the nested action list.
     */
    TestActionContainer addTestAction(TestAction action);

    /**
     * Returns the index in the action chain for provided action instance.
     * @return the action index in the action list
     */
    int getActionIndex(TestAction action);

    /**
     * Sets the current active action executed.
     */
    void setActiveAction(TestAction action);

    /**
     * Sets the last action that has been executed.
     */
    void setExecutedAction(TestAction action);

    /**
     * Get the action that was executed most recently.
     */
    TestAction getActiveAction();

    /**
     * Gets all nested actions that have been executed in the container.
     */
    List<TestAction> getExecutedActions();

    /**
     * Gets the number of nested actions that have been executed in the container.
     */
    int getNumberOfExecutedActions();

    /**
     * Get the test action with given index in list.
     */
    TestAction getTestAction(int index);

    /**
     * Gets the nested action that failed during the last execution of this container, if any.
     * Containers that handle the nested failure themselves (e.g. assert/catch) clear this state.
     * @return the failed nested action or null
     */
    default TestAction getFailedAction() {
        return null;
    }

    /**
     * Clears the failed nested action state.
     */
    default void clearFailedAction() {
    }
}
