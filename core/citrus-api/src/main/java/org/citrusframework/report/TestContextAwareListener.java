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

import org.citrusframework.TestCase;
import org.citrusframework.context.TestContext;

/**
 * Optional test listener callback that also receives the test context when a test starts.
 * <p>
 * {@link TestListeners#onTestStart(TestCase, TestContext)} invokes the regular
 * {@link TestListener#onTestStart(TestCase)} callback first, then this callback when the listener implements
 * this interface.
 *
 * @since 5.3
 */
public interface TestContextAwareListener {

    /**
     * Invoked when a test starts execution, with the test context of the test run.
     */
    void onTestStart(TestCase test, TestContext context);
}
