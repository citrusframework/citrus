/*
 * Copyright 2016 Atlassian Pty Ltd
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
 *
 * Derived from com.atlassian.oai:openapi-request-validator-core 3.0.0
 * (https://github.com/atlassian/openapi-request-validator).
 * Modified by the Citrus project:
 * - moved from package com.atlassian.oai.validator to org.citrusframework.openapi.validator
 */
package org.citrusframework.openapi.validator.interaction;

import io.swagger.v3.oas.models.servers.Server;
import io.swagger.v3.oas.models.servers.ServerVariable;
import io.swagger.v3.oas.models.servers.ServerVariables;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.citrusframework.openapi.validator.interaction.ApiOperationResolver.getBasePathFrom;
import static java.util.Collections.emptyList;
import static org.junit.jupiter.api.Assertions.assertEquals;

public class BasePathExtractionTest {

    @Test
    public void returnsDefault_whenNullServers() {
        assertEquals("/", getBasePathFrom(null));
    }

    @Test
    public void returnsDefault_whenEmptyServers() {
        assertEquals("/", getBasePathFrom(emptyList()));
    }

    @Test
    public void returnsBasePathOfServer_whenSingleServer() {
        final List<Server> servers = List.of(
                new Server().url("https://localhost:8080/base/path/1")
        );

        assertEquals("/base/path/1", getBasePathFrom(servers));
    }

    @Test
    public void returnsBasePathOfFirstServer_whenMultipleServers() {
        final List<Server> servers = List.of(
                new Server().url("http://example.com/base/path/1"),
                new Server().url("https://localhost:8080/base/path/2"),
                new Server().url("http://example.com/base/path/3")
        );

        assertEquals("/base/path/1", getBasePathFrom(servers));
    }

    @Test
    public void substitutesPathVariables_whenPresent() {
        final List<Server> servers = List.of(
                new Server()
                        .url("https://localhost:8080/api/{scope}/{version}")
                        .variables(
                                new ServerVariables()
                                        .addServerVariable("scope", new ServerVariable()._default("external"))
                                        .addServerVariable("version", new ServerVariable()._default("1.1")))
        );

        assertEquals("/api/external/1.1", getBasePathFrom(servers));
    }

    @Test
    public void substitutesHostVariables_whenPresent() {
        final List<Server> servers = List.of(
                new Server()
                        .url("https://localhost{region}:{port}/api/{scope}/{version}")
                        .variables(
                                new ServerVariables()
                                        .addServerVariable("region", new ServerVariable()._default("prod"))
                                        .addServerVariable("port", new ServerVariable()._default("8080"))
                                        .addServerVariable("scope", new ServerVariable()._default("external"))
                                        .addServerVariable("version", new ServerVariable()._default("1.1")))
        );

        assertEquals("/api/external/1.1", getBasePathFrom(servers));
    }

    @Test
    public void substitutesVariables_whenEmptyString() {
        final List<Server> servers = List.of(
                new Server()
                        .url("https://{username}.server{region}:{port}/api/{scope}/{version}")
                        .variables(
                                new ServerVariables()
                                        .addServerVariable("username", new ServerVariable()._default("demo"))
                                        .addServerVariable("region", new ServerVariable()._default(""))
                                        .addServerVariable("port", new ServerVariable()._default("8080"))
                                        .addServerVariable("scope", new ServerVariable()._default("external"))
                                        .addServerVariable("version", new ServerVariable()._default("")))
        );

        assertEquals("/api/external/", getBasePathFrom(servers));
    }

    @Test
    public void substitutesVariables_whenNullDefault() {
        // This scenario can occur when the OAI parser fails to set an empty string
        // for a default value and instead returns a null
        final List<Server> servers = List.of(
                new Server()
                        .url("https://server{region}:200/api")
                        .variables(
                                new ServerVariables()
                                        .addServerVariable("region", new ServerVariable()))
        );

        assertEquals("/api", getBasePathFrom(servers));
    }

    @Test
    public void returnsUrlOfServer_whenOnlyUrlPathIsDefined() {
        final List<Server> servers = List.of(
                new Server().url("/base/path/1")
        );

        assertEquals("/base/path/1", getBasePathFrom(servers));
    }

    @Test
    public void returnsUrlOfServer_whenNotAValidUrl() {
        final List<Server> servers = List.of(
                new Server().url("{notaurl}")
        );

        assertEquals("{notaurl}", getBasePathFrom(servers));
    }

    @Test
    public void returnsDefault_whenServerUrlNull() {
        final List<Server> servers = List.of(
                new Server().url(null)
        );

        assertEquals("/", getBasePathFrom(servers));
    }

}
