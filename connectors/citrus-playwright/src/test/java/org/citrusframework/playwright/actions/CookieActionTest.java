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

package org.citrusframework.playwright.actions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.citrusframework.base.DefaultTestCase;
import org.citrusframework.base.report.TestFlowReporter;
import org.citrusframework.context.TestContext;
import org.citrusframework.context.TestContextFactory;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.exceptions.ValidationException;
import org.citrusframework.playwright.support.MockPlaywrightBrowser;
import org.citrusframework.playwright.support.PlaywrightBrowserScope;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.options.Cookie;
import org.mockito.ArgumentCaptor;

class CookieActionTest {

    private MockPlaywrightBrowser browser;
    private TestContext context;

    @BeforeEach
    void setUp() {
        browser = new MockPlaywrightBrowser();
        context = new TestContext();
        browser.start();
        PlaywrightBrowserScope.bind(browser, context);
    }

    @AfterEach
    void clearScope() {
        PlaywrightBrowserScope.clear();
    }

    @Test
    void shouldAddCookie() {
        browser.createContext("admin");

        new CookieAction.Builder().add("session", "abc123").build().execute(context);

        verify(browser.context()).addCookies(anyList());
    }

    @Test
    void shouldClearCookies() {
        browser.createContext("admin");

        new CookieAction.Builder().clear().build().execute(context);

        verify(browser.context()).clearCookies();
    }

    @Test
    void shouldClearCookiesWithFiltersAndVariableResolution() {
        browser.createContext("admin");
        context.setVariable("cookieHost", "app.example.com");

        CookieAction filtered = new CookieAction.Builder()
                .clear()
                .name("sid")
                .domain("${cookieHost}")
                .path("/orders")
                .build();
        assertEquals("sid", filtered.getCookieName());
        assertEquals("${cookieHost}", filtered.getDomain());
        assertEquals("/orders", filtered.getPath());

        filtered.execute(context);

        ArgumentCaptor<BrowserContext.ClearCookiesOptions> captor =
                ArgumentCaptor.forClass(BrowserContext.ClearCookiesOptions.class);
        verify(browser.context()).clearCookies(captor.capture());
        assertEquals("sid", captor.getValue().name);
        assertEquals("app.example.com", captor.getValue().domain);
        assertEquals("/orders", captor.getValue().path);
    }

    @Test
    void shouldClearNamelessCookieByEmptyNameFilter() {
        browser.createContext("admin");

        new CookieAction.Builder().clear().name("").build().execute(context);

        ArgumentCaptor<BrowserContext.ClearCookiesOptions> captor =
                ArgumentCaptor.forClass(BrowserContext.ClearCookiesOptions.class);
        verify(browser.context()).clearCookies(captor.capture());
        assertEquals("", captor.getValue().name);
    }

    @Test
    void shouldRejectMisplacedClearCookieFilters() {
        assertThrows(CitrusRuntimeException.class,
                () -> new CookieAction.Builder().read("sid").domain("example.com").variable("v").build());
        assertThrows(CitrusRuntimeException.class,
                () -> new CookieAction.Builder().verify("sid", "ok").path("/api").build());
        assertThrows(CitrusRuntimeException.class,
                () -> new CookieAction.Builder().clear().url("https://example.com").build());
    }

    @Test
    void shouldReadCookieValueIntoVariable() {
        browser.createContext("admin");
        Cookie cookie = new Cookie("session", "abc123");
        when(browser.context().cookies()).thenReturn(List.of(cookie));

        new CookieAction.Builder().read("session").variable("sessionValue").build().execute(context);

        assertEquals("abc123", context.getVariable("sessionValue"));
    }

    @Test
    void shouldVerifyCookieValue() {
        browser.createContext("admin");
        Cookie cookie = new Cookie("session", "abc123");
        when(browser.context().cookies()).thenReturn(List.of(cookie));

        new CookieAction.Builder().verify("session", "abc123").build().execute(context);
    }

    @Test
    void shouldFailValidationWhenCookieValueMismatches() {
        browser.createContext("admin");
        Cookie cookie = new Cookie("session", "abc123");
        when(browser.context().cookies()).thenReturn(List.of(cookie));

        CookieAction action = new CookieAction.Builder().verify("session", "wrong").build();

        ValidationException exception = assertThrows(ValidationException.class, () -> action.execute(context));
        assertTrue(exception.getMessage().contains("wrong"));
    }

    @Test
    void shouldFailWhenReadingMissingCookie() {
        browser.createContext("admin");
        when(browser.context().cookies()).thenReturn(List.of());

        CookieAction action = new CookieAction.Builder().read("missing").variable("v").build();

        assertThrows(CitrusRuntimeException.class, () -> action.execute(context));
    }

    @Test
    void shouldFailFastWhenCommandMissing() {
        assertThrows(CitrusRuntimeException.class, () -> new CookieAction.Builder().build());
    }

    @Test
    void shouldFailFastWhenReadVariableMissing() {
        assertThrows(CitrusRuntimeException.class, () -> new CookieAction.Builder().read("session").build());
    }

    @Test
    void shouldReadAndVerifyCookieFilteredByUrl() {
        browser.createContext("admin");
        context.setVariable("apiUrl", "https://app.example.com/api/orders");
        Cookie cookie = new Cookie("session", "scoped");
        when(browser.context().cookies("https://app.example.com/api/orders")).thenReturn(List.of(cookie));

        new CookieAction.Builder()
                .read("session")
                .url("${apiUrl}")
                .variable("scopedSession")
                .build()
                .execute(context);
        new CookieAction.Builder()
                .verify("session", "scoped")
                .url("${apiUrl}")
                .build()
                .execute(context);

        assertEquals("scoped", context.getVariable("scopedSession"));
        verify(browser.context(), org.mockito.Mockito.times(2)).cookies("https://app.example.com/api/orders");
    }

    @Test
    void shouldFailWithUrlInMessageWhenUrlFilteredCookieMissing() {
        browser.createContext("admin");
        when(browser.context().cookies("https://sub.example.com/")).thenReturn(List.of());

        CookieAction action = new CookieAction.Builder()
                .read("host_only")
                .url("https://sub.example.com/")
                .variable("v")
                .build();

        CitrusRuntimeException error = assertThrows(CitrusRuntimeException.class, () -> action.execute(context));
        assertTrue(error.getMessage().contains("https://sub.example.com/"), error.getMessage());
    }

    @Test
    void shouldReadAndVerifyNamelessCookie() {
        browser.createContext("admin");
        Cookie nameless = new Cookie("", "raw-token");
        when(browser.context().cookies()).thenReturn(List.of(nameless));

        new CookieAction.Builder().read("").variable("nameless").build().execute(context);
        new CookieAction.Builder().verify("", "raw-token").build().execute(context);

        assertEquals("raw-token", context.getVariable("nameless"));
    }

    @Test
    void shouldMaskValueInFlowReport() {
        browser.createContext("admin");
        Cookie cookie = new Cookie("session", "abc123");
        when(browser.context().cookies()).thenReturn(List.of(cookie));
        TestFlowReporter reporter = new TestFlowReporter();
        context = TestContextFactory.newInstance().getObject();
        context.getTestListeners().addTestListener(reporter);
        context.getTestActionListeners().addTestActionListener(reporter);
        PlaywrightBrowserScope.bind(browser, context);
        DefaultTestCase test = new DefaultTestCase();
        test.setName("CookieActionTest");
        test.addTestAction(new CookieAction.Builder().read("session").variable("sessionValue").build());

        test.execute(context);
        test.finish(context);

        String report = reporter.getJsonReport().replaceAll("\\s", "");
        assertTrue(report.contains("{\"name\":\"variables.sessionValue\",\"value\":\"****\"}"), report);
        assertEquals("abc123", context.getVariable("sessionValue"));
    }
}
