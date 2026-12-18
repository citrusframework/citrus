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

package org.citrusframework.playwright.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.citrusframework.log.CitrusLogSettings;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;

@Isolated("Mutates global citrus.logger.mask.keywords system property")
class SecretPatternRedactorTest {

    @Test
    void shouldMaskConfiguredSecretNames() {
        SecretPatternRedactor redactor =
                new SecretPatternRedactor(List.of("token", "authorization", "tenant-secret", "clientid"));
        String mask = SecretPatternRedactor.MASK;

        assertEquals("https://api.example.test/orders?token=" + mask + "&tenant-secret=" + mask + "&safe=value",
                redactor.sanitizeUrl("https://api.example.test/orders?token=abc&tenant-secret=hidden&safe=value"));
        assertEquals(Map.of(
                        "Authorization", "Bearer " + mask,
                        "X-ClientId", mask,
                        "Accept", "application/json"),
                redactor.sanitizeHeaders(Map.of(
                        "Authorization", "Bearer secret-token",
                        "X-ClientId", "client-secret",
                        "Accept", "application/json")));

        String report = redactor.sanitizeUrl("https://api.example.test?clientid=123");
        assertFalse(report.contains("123"));
    }

    @Test
    void shouldMaskArbitraryTextContainingNamedSecrets() {
        SecretPatternRedactor redactor = new SecretPatternRedactor(List.of("session"));

        String sanitized = redactor.sanitizeText("cookie=session=abc123; token=secret; visible=value");

        // the assignment pass masks the value, the literal pass additionally
        // scrubs the pattern occurrence from the key - safe over-masking
        assertEquals("cookie=" + SecretPatternRedactor.MASK + "=" + SecretPatternRedactor.MASK
                + "; token=secret; visible=value", sanitized);
    }

    @Test
    void shouldDefaultToCitrusLogMaskKeywords() {
        assertEquals(SecretPatternRedactor.MASK, CitrusLogSettings.getLogMaskValue());

        // secretKey is a citrus.logger default keyword but nothing else is hard-coded
        SecretPatternRedactor redactor = new SecretPatternRedactor();
        assertTrue(redactor.isSecretName("secretKey"));
        assertFalse(redactor.isSecretName("Authorization"));
        assertEquals("secretkey=" + SecretPatternRedactor.MASK + "; visible=value",
                redactor.sanitizeText("secretkey=hunter2; visible=value"));
    }

    @Test
    void shouldFollowCitrusLogMaskKeywordProperty() {
        String original = System.getProperty("citrus.logger.mask.keywords");
        System.setProperty("citrus.logger.mask.keywords", "session-id");
        try {
            SecretPatternRedactor redactor = new SecretPatternRedactor();

            assertTrue(redactor.isSecretName("X-Session-Id"));
            assertFalse(redactor.isSecretName("password"));
            assertEquals("x-session-id=" + SecretPatternRedactor.MASK,
                    redactor.sanitizeText("x-session-id=abc123"));
        } finally {
            if (original == null) {
                System.clearProperty("citrus.logger.mask.keywords");
            } else {
                System.setProperty("citrus.logger.mask.keywords", original);
            }
        }
    }

    @Test
    void shouldMaskEndpointPathQueryAndFragmentInMessage() {
        SecretPatternRedactor redactor = new SecretPatternRedactor();
        String mask = SecretPatternRedactor.MASK;

        String sanitized = redactor.sanitizeEndpoint(
                "Call log:\n  - <ws preparing> retrieving websocket url from http://127.0.0.1:9333/v1/SECRET-TOKEN",
                "http://127.0.0.1:9333/v1/SECRET-TOKEN");

        assertEquals("Call log:\n  - <ws preparing> retrieving websocket url from http://127.0.0.1:9333/" + mask, sanitized);
        assertFalse(sanitized.contains("SECRET-TOKEN"));
    }

    @Test
    void shouldMatchHttpAndWsFormsOfTheSameEndpoint() {
        SecretPatternRedactor redactor = new SecretPatternRedactor();
        String mask = SecretPatternRedactor.MASK;
        String endpoint = "ws://cdp.example.test:9222/session/abc?token=xyz";

        String sanitized = redactor.sanitizeEndpoint(
                "connecting to http://cdp.example.test:9222/session/abc?token=xyz and wss://cdp.example.test:9222/session/abc#frag",
                endpoint);

        assertEquals("connecting to http://cdp.example.test:9222/" + mask + " and wss://cdp.example.test:9222/" + mask, sanitized);
    }

    @Test
    void shouldMaskUserInfoOfEndpoint() {
        SecretPatternRedactor redactor = new SecretPatternRedactor();
        String mask = SecretPatternRedactor.MASK;

        assertEquals("failed https://cdp.example.test/" + mask,
                redactor.sanitizeEndpoint("failed https://user:pass@cdp.example.test", "https://user:pass@cdp.example.test"));
    }

    @Test
    void shouldLeaveOtherEndpointsUntouched() {
        SecretPatternRedactor redactor = new SecretPatternRedactor();
        String endpoint = "http://127.0.0.1:9333/v1/SECRET-TOKEN";

        String sanitized = redactor.sanitizeEndpoint(
                "tried http://127.0.0.1:9444/v1/SECRET-TOKEN and http://127.0.0.2:9333/v1/SECRET-TOKEN", endpoint);

        assertEquals("tried http://127.0.0.1:9444/v1/SECRET-TOKEN and http://127.0.0.2:9333/v1/SECRET-TOKEN", sanitized);
    }

    @Test
    void shouldMaskEndpointWithUnderscoreHost() {
        SecretPatternRedactor redactor = new SecretPatternRedactor();
        String mask = SecretPatternRedactor.MASK;

        String sanitized = redactor.sanitizeEndpoint(
                "retrieving websocket url from http://my_cdp:9333/v1/SECRET-TOKEN", "http://my_cdp:9333/v1/SECRET-TOKEN");

        assertEquals("retrieving websocket url from http://my_cdp:9333/" + mask, sanitized);
        assertFalse(sanitized.contains("SECRET-TOKEN"));
    }

    @Test
    void shouldKeepTrailingPunctuationReadable() {
        SecretPatternRedactor redactor = new SecretPatternRedactor();

        String sanitized = redactor.sanitizeEndpoint(
                "failed at http://127.0.0.1:9333/v1/SECRET-TOKEN, status 403", "http://127.0.0.1:9333/v1/SECRET-TOKEN");

        assertEquals("failed at http://127.0.0.1:9333/" + SecretPatternRedactor.MASK + ", status 403", sanitized);
    }

    @Test
    void shouldMatchDefaultPortFormsOfTheSameEndpoint() {
        SecretPatternRedactor redactor = new SecretPatternRedactor();
        String mask = SecretPatternRedactor.MASK;

        assertEquals("at http://127.0.0.1/" + mask,
                redactor.sanitizeEndpoint("at http://127.0.0.1:80/v1/SECRET-TOKEN", "http://127.0.0.1/v1/SECRET-TOKEN"));
        assertEquals("at https://browser.example.test/" + mask,
                redactor.sanitizeEndpoint("at https://browser.example.test:443/x", "https://user:pass@browser.example.test"));
        assertEquals("at https://browser.example.test/" + mask,
                redactor.sanitizeEndpoint("at https://browser.example.test/x", "https://browser.example.test:443/x"));
        assertEquals("at http://127.0.0.1/y",
                redactor.sanitizeEndpoint("at http://127.0.0.1/y", "http://127.0.0.1:9333/v1/SECRET-TOKEN"));
    }

    @Test
    void shouldLeaveSecretFreeAndUnparseableEndpointsAlone() {
        SecretPatternRedactor redactor = new SecretPatternRedactor();

        assertEquals("no devtools at http://localhost:9222/x",
                redactor.sanitizeEndpoint("no devtools at http://localhost:9222/x", "http://localhost:9222"));
        assertEquals("connect ws://127.0.0.1:9333/devtools/browser/abc",
                redactor.sanitizeEndpoint("connect ws://127.0.0.1:9333/devtools/browser/abc", "http://127.0.0.1:9333"));
        assertEquals("not a url", redactor.sanitizeEndpoint("not a url", "not a url"));
        assertNull(redactor.sanitizeEndpoint(null, "http://127.0.0.1:9333/secret"));
    }

    @Test
    void shouldMaskRemoteDebuggingEndpointQuery() {
        SecretPatternRedactor redactor = new SecretPatternRedactor();
        String endpoint = "remote-debugging://msedge?userDataDir=/home/user/profile";
        String sanitized = redactor.sanitizeEndpoint(
                "failed connecting to remote-debugging://msedge?userDataDir=/home/user/profile", endpoint);
        assertEquals("failed connecting to remote-debugging://msedge/" + SecretPatternRedactor.MASK, sanitized);
        assertFalse(sanitized.contains("userDataDir"));
    }

    @Test
    void shouldMaskExtensionEndpointQuery() {
        SecretPatternRedactor redactor = new SecretPatternRedactor();
        String sanitized = redactor.sanitizeEndpoint(
                "failed extension://chrome?token=SECRET", "extension://chrome?token=SECRET");
        assertEquals("failed extension://chrome/" + SecretPatternRedactor.MASK, sanitized);
        assertFalse(sanitized.contains("SECRET"));
    }

    @Test
    void shouldLeaveSecretFreeExtensionEndpointAlone() {
        SecretPatternRedactor redactor = new SecretPatternRedactor();
        assertEquals("failed extension://chrome", redactor.sanitizeEndpoint("failed extension://chrome", "extension://chrome"));
    }

    @Test
    void shouldLeaveUnparseableExtensionEndpointAlone() {
        SecretPatternRedactor redactor = new SecretPatternRedactor();
        assertEquals("failed extension://chrome/Profile 1",
                redactor.sanitizeEndpoint("failed extension://chrome/Profile 1", "extension://chrome/Profile 1"));
    }

    @Test
    void shouldMaskExtensionEndpointWithExplicitPort() {
        SecretPatternRedactor redactor = new SecretPatternRedactor();
        String sanitized = redactor.sanitizeEndpoint(
                "failed extension://chrome:1234?token=SECRET", "extension://chrome:1234?token=SECRET");
        assertEquals("failed extension://chrome:1234/" + SecretPatternRedactor.MASK, sanitized);
        assertFalse(sanitized.contains("SECRET"));
    }

    @Test
    void shouldLeaveExtensionEndpointWithDifferentPortAlone() {
        SecretPatternRedactor redactor = new SecretPatternRedactor();
        assertEquals("failed extension://chrome:1234?token=SECRET",
                redactor.sanitizeEndpoint("failed extension://chrome:1234?token=SECRET", "extension://chrome?token=SECRET"));
    }
}

