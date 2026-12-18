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

import java.time.Duration;

import org.citrusframework.api.actions.selenium.SeleniumWaitUntilActionBuilder;
import org.citrusframework.context.TestContext;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.selenium.endpoint.SeleniumBrowser;
import org.citrusframework.util.StringUtils;
import org.citrusframework.selenium.model.ElementLocator;
import org.openqa.selenium.NoSuchElementException;
import org.openqa.selenium.StaleElementReferenceException;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.WebDriverWait;

/**
 * Waits for the element to meet a condition. The element is looked up while waiting so the wait
 * action is able to wait for elements that appear in the DOM tree later on. Supported conditions
 * are {@code visible}, {@code hidden}, {@code present}, {@code absent}, {@code clickable},
 * {@code text}, {@code url} and {@code title}.
 *
 * @since 2.7
 */
public class WaitUntilAction extends FindElementAction {

    /** Wait timeout */
    private final Long timeout;

    /** Wait condition on element */
    private final String condition;

    /** Expected value used by wait conditions such as text, url and title */
    private final String expected;

    /**
     * Default constructor.
     */
    public WaitUntilAction(Builder builder) {
        super("wait", builder);

        this.timeout = builder.timeout;
        this.condition = builder.condition;
        this.expected = builder.expected;
    }

    @Override
    protected boolean requiresElementBeforeExecute() {
        return false;
    }

    @Override
    protected void executeWithoutElement(ElementLocator locator, SeleniumBrowser browser, TestContext context) {
        if (!StringUtils.hasText(condition)) {
            throw new CitrusRuntimeException("Missing wait condition - use one of visible, hidden, present, absent, clickable, text, url, title");
        }

        boolean requiresElement = switch (condition) {
            case "visible", "hidden", "present", "absent", "clickable", "text" -> true;
            case "url", "title" -> false;
            default -> throw new CitrusRuntimeException(String.format(
                    "Unsupported wait condition '%s' - use one of visible, hidden, present, absent, clickable, text, url, title",
                    condition));
        };

        if (requiresElement && locator == null) {
            throw new CitrusRuntimeException(String.format("Missing element selector for wait condition '%s'", condition));
        }

        String resolvedExpected = context.replaceDynamicContentInString(expected);
        if ((condition.equals("text") || condition.equals("url") || condition.equals("title"))
                && !StringUtils.hasText(resolvedExpected)) {
            throw new CitrusRuntimeException(String.format("Missing expected value for wait condition '%s'", condition));
        }

        WebDriverWait wait = new WebDriverWait(browser.getWebDriver(), Duration.ofMillis(timeout));

        switch (condition) {
            case "visible", "hidden", "present", "absent", "clickable", "text" ->
                    wait.until(driver -> matchesElementCondition(locator, browser, context, resolvedExpected));
            case "url" -> wait.until(driver -> {
                String currentUrl = driver.getCurrentUrl();
                return currentUrl != null && currentUrl.contains(resolvedExpected);
            });
            case "title" -> wait.until(driver -> {
                String title = driver.getTitle();
                return title != null && title.contains(resolvedExpected);
            });
            default -> throw new CitrusRuntimeException(String.format(
                    "Unsupported wait condition '%s' - use one of visible, hidden, present, absent, clickable, text, url, title",
                    condition));
        }
    }

    private boolean matchesElementCondition(ElementLocator locator, SeleniumBrowser browser, TestContext context, String resolvedExpected) {
        try {
            if ("absent".equals(condition)) {
                return locator.findElements(browser.getWebDriver(), context).isEmpty();
            }

            WebElement element = locator.findElement(browser.getWebDriver(), context);
            return switch (condition) {
                case "visible" -> element != null && element.isDisplayed();
                case "hidden" -> element == null || !element.isDisplayed();
                case "present" -> element != null;
                case "clickable" -> element != null && element.isDisplayed() && element.isEnabled();
                case "text" -> {
                    if (element == null) {
                        yield false;
                    }
                    String actualText = element.getText();
                    yield actualText != null && actualText.contains(resolvedExpected);
                }
                default -> false;
            };
        } catch (NoSuchElementException | StaleElementReferenceException e) {
            return "hidden".equals(condition) || "absent".equals(condition);
        }
    }

    /**
     * Gets the timeout.
     *
     * @return
     */
    public Long getTimeout() {
        return timeout;
    }

    /**
     * Gets the condition.
     *
     * @return
     */
    public String getCondition() {
        return condition;
    }

    /**
     * Gets the expected value.
     *
     * @return
     */
    public String getExpected() {
        return expected;
    }

    /**
     * Action builder.
     */
    public static class Builder extends ElementActionBuilder<WaitUntilAction, Builder>
            implements SeleniumWaitUntilActionBuilder<WaitUntilAction, Builder> {

        private Long timeout = 5000L;
        private String condition;
        private String expected;

        @Override
        public Builder visible() {
            condition("visible");
            return this;
        }

        @Override
        public Builder hidden() {
            condition("hidden");
            return this;
        }

        @Override
        public Builder condition(String condition) {
            this.condition = condition != null ? condition.toLowerCase() : null;
            return this;
        }

        @Override
        public Builder present() {
            condition("present");
            return this;
        }

        @Override
        public Builder absent() {
            condition("absent");
            return this;
        }

        @Override
        public Builder clickable() {
            condition("clickable");
            return this;
        }

        @Override
        public Builder text(String expected) {
            this.condition = "text";
            this.expected = expected;
            return this;
        }

        @Override
        public Builder url(String expected) {
            this.condition = "url";
            this.expected = expected;
            return this;
        }

        @Override
        public Builder title(String expected) {
            this.condition = "title";
            this.expected = expected;
            return this;
        }

        @Override
        public Builder expected(String expected) {
            this.expected = expected;
            return this;
        }

        @Override
        public Builder timeout(Long timeout) {
            if (timeout != null) {
                this.timeout = timeout;
            }
            return this;
        }

        @Override
        public WaitUntilAction build() {
            return new WaitUntilAction(this);
        }
    }
}
