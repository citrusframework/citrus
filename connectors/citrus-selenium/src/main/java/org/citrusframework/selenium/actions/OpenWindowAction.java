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

import java.util.Set;

import org.citrusframework.api.actions.selenium.SeleniumOpenWindowActionBuilder;
import org.citrusframework.context.TestContext;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.selenium.endpoint.SeleniumBrowser;
import org.citrusframework.selenium.endpoint.SeleniumHeaders;
import org.citrusframework.util.StringUtils;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WindowType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Opens a new browser tab or window using the W3C WebDriver new window command.
 * @since 2.7
 */
public class OpenWindowAction extends AbstractSeleniumAction {

    /** Logger */
    private static final Logger logger = LoggerFactory.getLogger(OpenWindowAction.class);

    /** Window name to open */
    private final String windowName;

    /** The type of browsing context to open */
    private final WindowType windowType;

    /**
     * Default constructor.
     */
    public OpenWindowAction(Builder builder) {
        super("open-window", builder);

        this.windowName = builder.windowName;
        this.windowType = builder.windowType;
    }

    @Override
    protected void execute(SeleniumBrowser browser, TestContext context) {
        WebDriver webDriver = browser.getWebDriver();
        Set<String> windowHandles = webDriver.getWindowHandles();
        String lastWindow = webDriver.getWindowHandle();
        context.setVariable(SeleniumHeaders.SELENIUM_LAST_WINDOW, lastWindow);

        webDriver.switchTo().newWindow(windowType);

        Set<String> newWindowHandles = webDriver.getWindowHandles();
        String newWindow = null;
        for (String window : newWindowHandles) {
            if (!windowHandles.contains(window)) {
                newWindow = window;
            }
        }

        if (StringUtils.hasText(newWindow)) {
            webDriver.switchTo().window(newWindow);
            logger.debug("Open window: {}", newWindow);
            context.setVariable(SeleniumHeaders.SELENIUM_ACTIVE_WINDOW, newWindow);
            context.setVariable(windowName, newWindow);
        } else {
            throw new CitrusRuntimeException("Failed to open new window");
        }
    }

    /**
     * Gets the windowName.
     * @return
     */
    public String getWindowName() {
        return windowName;
    }

    /**
     * Gets the window type.
     * @return
     */
    public WindowType getWindowType() {
        return windowType;
    }

    /**
     * Action builder.
     */
    public static class Builder extends AbstractSeleniumAction.Builder<OpenWindowAction, Builder>
            implements SeleniumOpenWindowActionBuilder<OpenWindowAction, Builder> {

        private String windowName = SeleniumHeaders.SELENIUM_ACTIVE_WINDOW;
        private WindowType windowType = WindowType.TAB;

        @Override
        public Builder window(String name) {
            this.windowName = name;
            return this;
        }

        @Override
        public Builder type(String type) {
            if ("tab".equalsIgnoreCase(type == null ? null : type.trim())) {
                this.windowType = WindowType.TAB;
            } else if ("window".equalsIgnoreCase(type == null ? null : type.trim())) {
                this.windowType = WindowType.WINDOW;
            } else {
                throw new CitrusRuntimeException(String.format("Invalid window type '%s' - use one of tab, window", type));
            }
            return this;
        }

        public Builder windowType(WindowType windowType) {
            if (windowType == null) {
                throw new CitrusRuntimeException("Window type must not be null");
            }
            this.windowType = windowType;
            return this;
        }

        @Override
        public OpenWindowAction build() {
            return new OpenWindowAction(this);
        }
    }
}
