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

package org.citrusframework.playwright.endpoint;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.playwright.endpoint.builder.PlaywrightEndpoints;
import org.citrusframework.playwright.support.FixtureServer;
import org.junit.jupiter.api.Test;

class RemoteEndpointFailureTest {

    @Test
    void shouldMaskCdpEndpointWhenConnectionIsRefused() throws Exception {
        try (FixtureServer fixture = FixtureServer.start()) {
            String endpoint = fixture.url("/v1/SECRET-TOKEN");
            fixture.route("/v1/SECRET-TOKEN/json/version/",
                    (request, response) -> response.send(403, "text/plain", "forbidden"));
            PlaywrightBrowser browser = PlaywrightEndpoints.playwright()
                    .browser()
                    .browserType("chromium")
                    .connectOverCdpEndpoint(endpoint)
                    .build();

            CitrusRuntimeException exception = assertThrows(CitrusRuntimeException.class, browser::start);

            assertTrue(exception.getMessage().contains("http://127.0.0.1:"), exception.getMessage());
            assertFalse(exception.getMessage().contains("SECRET-TOKEN"), exception.getMessage());
            assertFalse(browser.isStarted());
            assertTrue(fixture.lastRequest("/v1/SECRET-TOKEN/json/version/").isPresent());
        }
    }
}
