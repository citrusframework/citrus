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

package org.citrusframework.message;

/**
 * Marker for messages that hold a non-String payload object and provide a dedicated text representation
 * when the payload is requested as {@link String}. Message type detection such as
 * {@link org.citrusframework.util.MessageUtils#hasJsonPayload(Message)} reads that text representation
 * instead of rejecting the payload because it is not a {@link String}.
 *
 * @since 5.3.0
 */
public interface StructuredPayloadMessage {
}