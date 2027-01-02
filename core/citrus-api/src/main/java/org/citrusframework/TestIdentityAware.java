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

import jakarta.annotation.Nullable;

/**
 * A test case that knows its identity in the test engine that runs it. The test report shows the identity.
 *
 * @since 5.4
 */
public interface TestIdentityAware {

    /**
     * Sets the identity of this test. Has to be set before the test starts.
     */
    void setTestIdentity(@Nullable TestIdentity testIdentity);

    /**
     * Gets the identity of this test.
     * @return the identity, or null when no test engine has provided one
     */
    @Nullable
    TestIdentity getTestIdentity();
}
