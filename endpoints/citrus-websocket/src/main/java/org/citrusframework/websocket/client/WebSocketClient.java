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

package org.citrusframework.websocket.client;

import org.citrusframework.endpoint.AddressableEndpoint;
import org.citrusframework.websocket.endpoint.WebSocketEndpoint;

/**
 * @since 2.5
 */
public class WebSocketClient extends WebSocketEndpoint implements AddressableEndpoint {

    /**
     * Default constructor.
     */
    public WebSocketClient() {
        this(new WebSocketClientEndpointConfiguration());
    }

    @Override
    public WebSocketClientEndpointConfiguration getEndpointConfiguration() {
        return (WebSocketClientEndpointConfiguration) super.getEndpointConfiguration();
    }

    @Override
    public String getEndpointAddress() {
        return getEndpointConfiguration().getEndpointUri();
    }

    /**
     * Default constructor using endpoint configuration.
     */
    public WebSocketClient(WebSocketClientEndpointConfiguration endpointConfiguration) {
        super(endpointConfiguration);
    }
}
