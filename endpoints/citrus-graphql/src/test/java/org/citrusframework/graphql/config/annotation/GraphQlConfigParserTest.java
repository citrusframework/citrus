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
package org.citrusframework.graphql.config.annotation;

import org.citrusframework.base.annotations.CitrusAnnotations;
import org.citrusframework.annotations.CitrusEndpoint;
import org.citrusframework.graphql.client.GraphQlClient;
import org.citrusframework.graphql.client.GraphQlEndpointConfiguration;
import org.citrusframework.graphql.server.GraphQlServer;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.junit.jupiter.AbstractUnitTest;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.client.RestClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class GraphQlConfigParserTest extends AbstractUnitTest {

    private final ClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
    private final RestClient restClient = RestClient.builder().build();
    private final RestClient.ResponseSpec.ErrorHandler errorHandler = (request, response) -> {
    };

    @CitrusEndpoint
    @GraphQlClientConfig(requestUrl = "http://localhost:8080")
    private GraphQlClient defaultClient;

    @CitrusEndpoint
    @GraphQlClientConfig(requestUrl = "http://localhost:8080",
            path = "/api/graphql",
            schema = "classpath:org/citrusframework/graphql/schema/library.graphqls",
            requestMethod = RequestMethod.GET,
            strict = false,
            requestFactory = "myRequestFactory",
            timeout = 1500L)
    private GraphQlClient customClient;

    @CitrusEndpoint
    @GraphQlClientConfig(requestUrl = "http://localhost:8080",
            restClient = "myRestClient",
            errorHandler = "myErrorHandler")
    private GraphQlClient customTransportClient;

    @CitrusEndpoint
    @GraphQlServerConfig(port = 18480,
            path = "/gql",
            schema = "classpath:org/citrusframework/graphql/schema/library.graphqls",
            strict = false,
            timeout = 2500L)
    private GraphQlServer server;

    @BeforeEach
    public void bindReferences() {
        context.getReferenceResolver().bind("myRequestFactory", requestFactory);
        context.getReferenceResolver().bind("myRestClient", restClient);
        context.getReferenceResolver().bind("myErrorHandler", errorHandler);
    }

    @Test
    public void shouldParseClientDefaults() {
        CitrusAnnotations.injectEndpoints(this, context);

        GraphQlEndpointConfiguration configuration = defaultClient.getEndpointConfiguration();
        assertThat(configuration.getRequestUrl()).isEqualTo("http://localhost:8080");
        assertThat(configuration.getPath()).isEqualTo("/graphql");
        assertThat(configuration.getSchemaResources()).isEmpty();
        assertThat(configuration.getRequestMethod()).isEqualTo(RequestMethod.POST);
        assertThat(configuration.isStrict()).isTrue();
    }

    @Test
    public void shouldParseClientSettings() {
        CitrusAnnotations.injectEndpoints(this, context);

        GraphQlEndpointConfiguration configuration = customClient.getEndpointConfiguration();
        assertThat(configuration.getPath()).isEqualTo("/api/graphql");
        assertThat(configuration.getSchemaResources()).containsExactly("classpath:org/citrusframework/graphql/schema/library.graphqls");
        assertThat(configuration.getRequestMethod()).isEqualTo(RequestMethod.GET);
        assertThat(configuration.isStrict()).isFalse();
        assertThat(configuration.getRequestFactory()).isSameAs(requestFactory);
        assertThat(configuration.getTimeout()).isEqualTo(1500L);
    }

    @Test
    public void shouldParseRestClientAndErrorHandler() {
        CitrusAnnotations.injectEndpoints(this, context);

        GraphQlEndpointConfiguration configuration = customTransportClient.getEndpointConfiguration();
        assertThat(configuration.getRestClient()).isNotNull();
        assertThat(configuration.getErrorHandler()).isSameAs(errorHandler);
    }

    @Test
    public void shouldRejectRestClientAndRequestFactoryTogether() {
        assertThatThrownBy(() -> CitrusAnnotations.injectEndpoints(new InvalidClientConfig(), context))
                .isInstanceOf(CitrusRuntimeException.class)
                .hasMessage("When providing a 'rest-client' property, no 'request-factory' should be set!");
    }

    @Test
    public void shouldParseServerSettings() {
        CitrusAnnotations.injectEndpoints(this, context);

        assertThat(server.getPort()).isEqualTo(18480);
        assertThat(server.getPath()).isEqualTo("/gql");
        assertThat(server.getSchemaResources()).hasSize(1);
        assertThat(server.isStrict()).isFalse();
        assertThat(server.getDefaultTimeout()).isEqualTo(2500L);
        assertThat(server.isAutoStart()).isFalse();
    }

    private static class InvalidClientConfig {

        @CitrusEndpoint
        @GraphQlClientConfig(requestUrl = "http://localhost:8080",
                restClient = "myRestClient",
                requestFactory = "myRequestFactory")
        private GraphQlClient client;
    }
}
