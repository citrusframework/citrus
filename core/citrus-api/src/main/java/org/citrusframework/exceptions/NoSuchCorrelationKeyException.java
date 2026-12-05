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

/**
 * Throw this exception in case the test context holds no correlation key for a synchronous message exchange.
 * This is the case when a synchronous endpoint should receive a reply message, but no request has been sent before
 * on this endpoint in the current test.
 */
public class NoSuchCorrelationKeyException extends CitrusRuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * Constructor using fields.
     * @param message the exception message.
     */
    public NoSuchCorrelationKeyException(String message) {
        super(message);
    }
}
