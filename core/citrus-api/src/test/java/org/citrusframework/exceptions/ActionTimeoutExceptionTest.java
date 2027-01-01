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

package org.citrusframework.exceptions;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class ActionTimeoutExceptionTest {

    @Test
    public void shouldAddMessageOfCause() {
        CitrusRuntimeException cause = new CitrusRuntimeException("Failed to verify pod 'my-pod'");

        assertEquals("Action timeout after 5000 milliseconds. Failed to verify pod 'my-pod'",
                new ActionTimeoutException(5000L, cause).getMessage());
        assertEquals("Action timeout. Failed to verify pod 'my-pod'",
                new ActionTimeoutException(0L, cause).getMessage());
    }

    @Test
    public void shouldOmitDetailsWithoutCauseMessage() {
        assertEquals("Action timeout.", new ActionTimeoutException().getMessage());
        assertEquals("Action timeout after 5000 milliseconds.", new ActionTimeoutException(5000L).getMessage());
        assertEquals("Action timeout after 5000 milliseconds.",
                new ActionTimeoutException(5000L, new RuntimeException()).getMessage());
    }

    @Test
    public void shouldKeepDetailsOfMessageTimeout() {
        assertEquals("Action timeout after 5000 milliseconds. Failed to receive message on endpoint: 'foo'",
                new MessageTimeoutException(5000L, "foo", new CitrusRuntimeException("Connection lost")).getMessage());
    }
}
