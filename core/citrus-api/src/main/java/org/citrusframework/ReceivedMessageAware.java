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

import java.util.Optional;

import org.citrusframework.message.Message;

/**
 * Test action that exposes the messages of a receive operation to the test report.
 * <p>
 * The control message is the message the action expected, the received message is the message the action got.
 * The failed validator is the class name of the validator that rejected the received message.
 * Every method returns an empty optional when the action has no such value.
 */
public interface ReceivedMessageAware {

    Optional<Message> getControlMessage();

    Optional<Message> getReceivedMessage();

    Optional<String> getFailedValidator();
}
