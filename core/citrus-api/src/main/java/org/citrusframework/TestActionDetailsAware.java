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

package org.citrusframework;

import java.util.List;

/**
 * Test action that tells the test report what it did. Test actions of a project can implement this interface, too.
 * <p>
 * The report masks a detail by its name in the same way as the log output, so a detail with the name
 * {@code password} never shows its value. It also cuts off very long values.
 */
public interface TestActionDetailsAware {

    /**
     * Provides the details of the latest execution in the order to show them.
     * The report reads them once an execution has finished or failed, in the thread that has executed the action.
     * An action that can run in several threads at the same time should therefore keep the details per thread.
     */
    List<TestActionDetail> getTestActionDetails();
}
