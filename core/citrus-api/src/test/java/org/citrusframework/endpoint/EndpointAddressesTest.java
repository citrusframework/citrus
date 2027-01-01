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

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class EndpointAddressesTest {

    @Test
    void buildsUrl() {
        assertThat(EndpointAddresses.url("ftp", "example.org", 21)).isEqualTo("ftp://example.org:21");
        assertThat(EndpointAddresses.localUrl("http", 8080)).isEqualTo("http://localhost:8080");
    }

    @Test
    void putsIpv6AddressInBrackets() {
        assertThat(EndpointAddresses.url("ftp", "::1", 21)).isEqualTo("ftp://[::1]:21");
        assertThat(EndpointAddresses.url("ftp", "[::1]", 21)).isEqualTo("ftp://[::1]:21");
    }

    @Test
    void hasNoUrlWithoutHostOrPort() {
        assertThat(EndpointAddresses.url("ftp", null, 21)).isNull();
        assertThat(EndpointAddresses.url("ftp", " ", 21)).isNull();
        assertThat(EndpointAddresses.localUrl("http", 0)).isNull();
        assertThat(EndpointAddresses.localUrl("http", -1)).isNull();
    }

    @Test
    void appendsPathWithOneSlash() {
        assertThat(EndpointAddresses.appendPath("http://localhost", "api")).isEqualTo("http://localhost/api");
        assertThat(EndpointAddresses.appendPath("http://localhost/", "/api/v1")).isEqualTo("http://localhost/api/v1");
    }

    @Test
    void keepsUrlWithoutPath() {
        assertThat(EndpointAddresses.appendPath("http://localhost", null)).isEqualTo("http://localhost");
        assertThat(EndpointAddresses.appendPath("http://localhost", "")).isEqualTo("http://localhost");
        assertThat(EndpointAddresses.appendPath("http://localhost", "/")).isEqualTo("http://localhost");
        assertThat(EndpointAddresses.appendPath(null, "api")).isNull();
    }
}
