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

package org.citrusframework.selenium.actions;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.junit.jupiter.AbstractUnitTest;
import org.citrusframework.selenium.endpoint.SeleniumBrowser;
import org.citrusframework.selenium.endpoint.SeleniumHeaders;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WindowType;
import org.openqa.selenium.chrome.ChromeDriver;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;


/**
 * @since 2.7
 */
public class OpenWindowActionTest extends AbstractUnitTest {

    private final SeleniumBrowser seleniumBrowser = new SeleniumBrowser();
    private final ChromeDriver webDriver = Mockito.mock(ChromeDriver.class);
    private final WebDriver.TargetLocator locator = Mockito.mock(WebDriver.TargetLocator.class);

    @BeforeEach
    public void setup() {
        reset(webDriver, locator);

        seleniumBrowser.setWebDriver(webDriver);

        when(webDriver.switchTo()).thenReturn(locator);
    }

    @Test
    public void testOpenWindow() {
        Set<String> windows = new HashSet<>();
        windows.add("active_window");
        windows.add("new_window");

        when(webDriver.getWindowHandles()).thenReturn(Collections.singleton("active_window")).thenReturn(windows);
        when(webDriver.getWindowHandle()).thenReturn("active_window");

        when(locator.newWindow(WindowType.TAB)).thenReturn(webDriver);

        OpenWindowAction action = new OpenWindowAction.Builder()
                .browser(seleniumBrowser)
                .window("myNewWindow")
                .build();
        action.execute(context);

        Assertions.assertEquals(context.getVariable(SeleniumHeaders.SELENIUM_LAST_WINDOW), "active_window");
        Assertions.assertEquals(context.getVariable(SeleniumHeaders.SELENIUM_ACTIVE_WINDOW), "new_window");
        Assertions.assertEquals(context.getVariable("myNewWindow"), "new_window");

        verify(locator).newWindow(WindowType.TAB);
        verify(locator).window("new_window");
    }

    @Test
    public void testOpenWindowWithWindowType() {
        when(webDriver.getWindowHandles()).thenReturn(Collections.singleton("active_window"))
                .thenReturn(Set.of("active_window", "new_window"));
        when(webDriver.getWindowHandle()).thenReturn("active_window");
        when(locator.newWindow(WindowType.WINDOW)).thenReturn(webDriver);

        OpenWindowAction action = new OpenWindowAction.Builder()
                .browser(seleniumBrowser)
                .type("window")
                .build();
        action.execute(context);

        verify(locator).newWindow(WindowType.WINDOW);
        Assertions.assertEquals(context.getVariable(SeleniumHeaders.SELENIUM_ACTIVE_WINDOW), "new_window");
    }

    @Test
    public void testOpenWindowWithWindowTypeMethod() {
        when(webDriver.getWindowHandles()).thenReturn(Collections.singleton("active_window"))
                .thenReturn(Set.of("active_window", "new_window"));
        when(webDriver.getWindowHandle()).thenReturn("active_window");
        when(locator.newWindow(WindowType.WINDOW)).thenReturn(webDriver);

        OpenWindowAction action = new OpenWindowAction.Builder()
                .browser(seleniumBrowser)
                .windowType(WindowType.WINDOW)
                .build();
        action.execute(context);

        verify(locator).newWindow(WindowType.WINDOW);
    }

    @Test
    public void testInvalidWindowType() {
        var e = Assertions.assertThrows(CitrusRuntimeException.class,
                () -> new OpenWindowAction.Builder().type("dialog"));
        Assertions.assertEquals("Invalid window type 'dialog' - use one of tab, window", e.getMessage());
    }

    @Test
    public void testOpenWindowFailed() {
        var e = Assertions.assertThrows(CitrusRuntimeException.class, () -> {
        when(webDriver.getWindowHandles()).thenReturn(Collections.singleton("active_window"));
        when(webDriver.getWindowHandle()).thenReturn("active_window");

        when(locator.newWindow(WindowType.TAB)).thenReturn(webDriver);

        OpenWindowAction action = new OpenWindowAction.Builder()
                .browser(seleniumBrowser)
                .window("myNewWindow")
                .build();
        action.execute(context);
    });
        Assertions.assertTrue(e.getMessage().matches("Failed to open new window"), e.getMessage());
    }
}
