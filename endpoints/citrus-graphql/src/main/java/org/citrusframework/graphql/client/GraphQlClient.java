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
package org.citrusframework.graphql.client;

import org.citrusframework.endpoint.EndpointAddresses;
import org.citrusframework.http.client.HttpClient;

/**
 * Client for calling GraphQL APIs. Sends and receives through the HTTP client, so every HTTP client
 * setting (request factory, timeout, interceptors, TLS) applies unchanged.
 */
public class GraphQlClient extends HttpClient {

    public GraphQlClient() {
        this(new GraphQlEndpointConfiguration());
    }

    public GraphQlClient(GraphQlEndpointConfiguration endpointConfiguration) {
        super(endpointConfiguration);
    }

    @Override
    public GraphQlEndpointConfiguration getEndpointConfiguration() {
        return (GraphQlEndpointConfiguration) super.getEndpointConfiguration();
    }

    @Override
    public String getEndpointAddress() {
        return EndpointAddresses.appendPath(super.getEndpointAddress(), getEndpointConfiguration().getPath());
    }
}
