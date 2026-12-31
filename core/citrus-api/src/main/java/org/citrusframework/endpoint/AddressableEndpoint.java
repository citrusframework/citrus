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

package org.citrusframework.endpoint;

/**
 * Optional interface for an endpoint that can tell where it is, for example the request URL of an HTTP client, the name of
 * a queue or topic, or the URL that a server listens on. A test report shows this address.
 */
public interface AddressableEndpoint extends Endpoint {

    /**
     * Gets the address that is configured for this endpoint: the remote side of a client, or the place where a server listens.
     * A single message can still go to another address, for example because of its headers.
     * <p>
     * An implementation returns only what it already knows. It never opens a connection, creates a client or looks something
     * up. The address can contain test variables and secrets, so mask it before you write it somewhere.
     *
     * @return the address as text for a reader, or null when it is not known
     */
    String getEndpointAddress();
}
