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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.file.Path;
import java.util.Map;

import org.citrusframework.TestActionBuilder;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.endpoint.EndpointBuilder;
import org.citrusframework.endpoint.EndpointComponent;
import org.citrusframework.playwright.actions.PlaywrightActionBuilder;
import org.citrusframework.playwright.endpoint.builder.PlaywrightEndpoints;
import java.util.List;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.options.ConnectLaunchOptions;
import com.microsoft.playwright.options.HttpCredentials;
import com.microsoft.playwright.options.Proxy;
import org.junit.jupiter.api.Test;

class PlaywrightEndpointBuilderTest {

    @Test
    void shouldBuildEndpointConfiguration() {
        PlaywrightBrowser browser = PlaywrightEndpoints.playwright()
                .browser()
                .browserType("firefox")
                .headless(false)
                .baseUrl("http://localhost:8080")
                .startPageUrl("/login")
                .defaultTimeout(5000)
                .defaultNavigationTimeout(7000)
                .downloadsPath(Path.of("target/downloads"))
                .tracingEnabled(true)
                .captureFailureSummary(true)
                .build();

        PlaywrightBrowserConfiguration configuration = browser.getEndpointConfiguration();
        assertEquals("firefox", configuration.getBrowserType());
        assertFalse(configuration.getHeadless());
        assertEquals("http://localhost:8080", configuration.getBaseUrl());
        assertEquals("/login", configuration.getStartPageUrl());
        assertEquals(5000L, configuration.getDefaultTimeout());
        assertEquals(7000L, configuration.getDefaultNavigationTimeout());
        assertEquals(Path.of("target/downloads"), configuration.getDownloadsPath());
        assertTrue(configuration.isTracingEnabled());
        assertTrue(configuration.isCaptureFailureSummary());
    }

    @Test
    void shouldAcceptBrowserTypeEnum() {
        PlaywrightBrowser browser = PlaywrightEndpoints.playwright()
                .browser()
                .browserType(PlaywrightBrowserType.CHROMIUM)
                .build();

        assertEquals("chromium", browser.getEndpointConfiguration().getBrowserType());
    }

    @Test
    void shouldDiscoverActionAndEndpointSpi() {
        Map<String, TestActionBuilder<?>> actionBuilders = TestActionBuilder.lookup();
        Map<String, EndpointBuilder<?>> endpointBuilders = EndpointBuilder.lookup();
        Map<String, EndpointComponent> endpointComponents = EndpointComponent.lookup();

        assertEquals(PlaywrightActionBuilder.class, actionBuilders.get("playwright").getClass());
        assertEquals(PlaywrightEndpointBuilder.class, endpointBuilders.get("playwright").getClass());
        assertEquals(PlaywrightEndpointComponent.class, endpointComponents.get("playwright").getClass());
    }

    @Test
    void shouldConfigureOriginScopedHttpCredentials() {
        HttpCredentials api = new HttpCredentials("api-user", "api-pass").setOrigin("https://api.example.com");
        HttpCredentials fallback = new HttpCredentials("any-user", "any-pass");

        PlaywrightBrowser browser = new PlaywrightEndpointBuilder()
                .httpCredentials(List.of(api, fallback))
                .build();

        List<HttpCredentials> configured = browser.getEndpointConfiguration().getHttpCredentials();
        assertEquals(2, configured.size());
        assertEquals("https://api.example.com", configured.get(0).origin);
        assertNull(configured.get(1).origin);
    }

    @Test
    void shouldDefaultToNoHttpCredentials() {
        PlaywrightBrowser browser = new PlaywrightEndpointBuilder().build();

        assertTrue(browser.getEndpointConfiguration().getHttpCredentials().isEmpty());
    }

    @Test
    void shouldConfigureConnectLaunchOptionsAndProxy() {
        ConnectLaunchOptions launchOptions = new ConnectLaunchOptions().setHeadless(false);
        Proxy proxy = new Proxy("http://proxy.example.test:8080").setUsername("user").setPassword("pass");

        PlaywrightBrowser browser = PlaywrightEndpoints.playwright()
                .browser()
                .connectWsEndpoint("ws://localhost:1234/ws")
                .connectLaunchOptions(launchOptions)
                .proxy(proxy)
                .build();

        assertSame(launchOptions, browser.getEndpointConfiguration().getConnectLaunchOptions());
        assertSame(proxy, browser.getEndpointConfiguration().getProxy());
    }

    @Test
    void shouldBuildProxyFromServerString() {
        PlaywrightBrowser browser = PlaywrightEndpoints.playwright()
                .browser()
                .proxy("http://proxy.example.test:8080")
                .build();

        assertEquals("http://proxy.example.test:8080", browser.getEndpointConfiguration().getProxy().server);
    }

    @Test
    void shouldRejectCredentialsInProxyServerString() {
        CitrusRuntimeException error = assertThrows(CitrusRuntimeException.class,
                () -> new PlaywrightEndpointBuilder().proxy("http://alice:s3cret@proxy.example.test:8080"));

        assertTrue(error.getMessage().contains("setUsername"));
    }

    @Test
    void shouldApplyConfiguredProxyToWebSocketContextOptionsWithoutMutatingExplicitOptions() {
        Proxy proxy = new Proxy("http://proxy.example.test:8080");
        PlaywrightBrowser browser = new PlaywrightEndpointBuilder()
                .connectWsEndpoint("ws://localhost:1234/ws")
                .proxy(proxy)
                .build();
        Browser.NewContextOptions explicit = new Browser.NewContextOptions().setLocale("fr-FR");

        Browser.NewContextOptions resolved = browser.resolveContextOptions(
                browser.getEndpointConfiguration(), explicit);

        assertSame(proxy, resolved.proxy);
        assertEquals("fr-FR", resolved.locale);
        assertNull(explicit.proxy);
    }

    @Test
    void shouldApplyConfiguredProxyToCdpContextOptionsWithoutMutatingExplicitOptions() {
        Proxy proxy = new Proxy("http://proxy.example.test:8080");
        PlaywrightBrowser browser = new PlaywrightEndpointBuilder()
                .connectOverCdpEndpoint("http://localhost:9222")
                .proxy(proxy)
                .build();
        Browser.NewContextOptions explicit = new Browser.NewContextOptions().setLocale("de-DE");

        Browser.NewContextOptions resolved = browser.resolveContextOptions(
                browser.getEndpointConfiguration(), explicit);

        assertSame(proxy, resolved.proxy);
        assertEquals("de-DE", resolved.locale);
        assertNull(explicit.proxy);
    }

    @Test
    void shouldLetExplicitContextProxyOverrideConfiguredProxy() {
        Proxy configured = new Proxy("http://configured:8080");
        Proxy explicit = new Proxy("http://explicit:8080");
        PlaywrightBrowser browser = new PlaywrightEndpointBuilder()
                .connectOverCdpEndpoint("http://localhost:9222")
                .proxy(configured)
                .build();
        Browser.NewContextOptions contextOptions = new Browser.NewContextOptions().setProxy(explicit);

        Browser.NewContextOptions resolved = browser.resolveContextOptions(
                browser.getEndpointConfiguration(), contextOptions);

        assertSame(explicit, resolved.proxy);
        assertSame(explicit, contextOptions.proxy);
    }

    @Test
    void shouldLetExplicitContextOptionsOverrideConfiguredCredentials() {
        HttpCredentials configured = new HttpCredentials("config-user", "config-pass");
        HttpCredentials explicit = new HttpCredentials("explicit-user", "explicit-pass");

        PlaywrightBrowser browser = new PlaywrightEndpointBuilder()
                .httpCredentials(List.of(configured))
                .build();
        browser.getEndpointConfiguration().setContextOptions(
                new Browser.NewContextOptions().setHttpCredentials(explicit));

        Browser.NewContextOptions resolved =
                browser.resolveContextOptions(browser.getEndpointConfiguration());

        assertEquals(explicit, resolved.httpCredentials);
    }
}
