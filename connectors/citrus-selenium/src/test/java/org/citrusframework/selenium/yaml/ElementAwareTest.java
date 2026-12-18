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

package org.citrusframework.selenium.yaml;

import java.util.function.Consumer;

import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.junit.jupiter.AbstractUnitTest;
import org.citrusframework.selenium.endpoint.SeleniumBrowser;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.openqa.selenium.By;
import org.openqa.selenium.SearchContext;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.locators.RelativeLocator;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;


public class ElementAwareTest extends AbstractUnitTest {

    private final SeleniumBrowser seleniumBrowser = new SeleniumBrowser();
    private final WebDriver webDriver = Mockito.mock(WebDriver.class);
    private final WebElement webElement = Mockito.mock(WebElement.class);

    @BeforeEach
    public void setup() {
        Mockito.reset(webDriver, webElement);

        seleniumBrowser.setWebDriver(webDriver);

        when(webDriver.findElement(any(By.class))).thenReturn(webElement);

        when(webElement.isDisplayed()).thenReturn(true);
        when(webElement.isEnabled()).thenReturn(true);
        when(webElement.getTagName()).thenReturn("button");
    }

    @Test
    public void shouldResolveIdLocator() {
        executeFindElement(element -> element.setId("${field}"));

        verify(webDriver).findElement(By.id("myButton"));
    }

    @Test
    public void shouldResolveNameLocator() {
        executeFindElement(element -> element.setName("${field}"));

        verify(webDriver).findElement(By.name("myButton"));
    }

    @Test
    public void shouldResolveLinkTextLocator() {
        executeFindElement(element -> element.setLinkText("${field}"));

        verify(webDriver).findElement(By.linkText("myButton"));
    }

    @Test
    public void shouldResolvePartialLinkTextLocator() {
        executeFindElement(element -> element.setPartialLinkText("${field}"));

        verify(webDriver).findElement(By.partialLinkText("myButton"));
    }

    @Test
    public void shouldResolveXpathLocator() {
        executeFindElement(element -> element.setXpath("${field}"));

        verify(webDriver).findElement(By.xpath("myButton"));
    }

    @Test
    public void shouldResolveCssSelectorLocator() {
        executeFindElement(element -> element.setCssSelector("${field}"));

        verify(webDriver).findElement(By.cssSelector("myButton"));
    }

    @Test
    public void shouldResolveClassNameLocator() {
        executeFindElement(element -> element.setClassName("${field}"));

        verify(webDriver).findElement(By.className("myButton"));
    }

    @Test
    public void shouldResolveTagNameLocator() {
        executeFindElement(element -> element.setTagName("${field}"));

        verify(webDriver).findElement(By.tagName("myButton"));
    }

    @Test
    public void shouldResolvePropertyLocator() {
        executeFindElement(element -> {
            ElementAware.Element.Property property = new ElementAware.Element.Property();
            property.setName("id");
            property.setValue("${field}");
            element.setProperty(property);
        });

        verify(webDriver).findElement(By.id("myButton"));
    }

    @Test
    public void shouldResolveShadowRootLocator() {
        SearchContext shadowRoot = Mockito.mock(SearchContext.class);
        when(webElement.getShadowRoot()).thenReturn(shadowRoot);
        when(shadowRoot.findElement(By.cssSelector("myButton"))).thenReturn(webElement);

        executeFindElement(element -> {
            element.setCssSelector("myButton");
            ElementAware.Element host = new ElementAware.Element();
            host.setId("host");
            element.setShadowRoot(host);
        });

        verify(webDriver).findElement(By.id("host"));
        verify(shadowRoot).findElement(By.cssSelector("myButton"));
    }

    @Test
    public void shouldResolveRelativeLocator() {
        ArgumentCaptor<By> byCaptor = ArgumentCaptor.forClass(By.class);
        when(webDriver.findElement(By.cssSelector(".toolbar"))).thenReturn(webElement);
        when(webDriver.findElement(any(By.class))).thenReturn(webElement);

        executeFindElement(element -> {
            element.setCssSelector(".save");
            ElementAware.Element anchor = new ElementAware.Element();
            anchor.setCssSelector(".toolbar");
            element.setRelativeTo(anchor);
            element.setDirection("below");
        });

        verify(webDriver, Mockito.times(2)).findElement(byCaptor.capture());
        Assertions.assertTrue(byCaptor.getAllValues().stream()
                .anyMatch(RelativeLocator.RelativeBy.class::isInstance));
        Assertions.assertTrue(byCaptor.getAllValues().stream()
                .anyMatch(by -> by.toString().equals(By.cssSelector(".toolbar").toString())));
    }

    @Test
    public void shouldResolveCustomLocatorBeanReference() {
        By customBy = By.cssSelector(".custom");
        context.getReferenceResolver().bind("myCustomBy", customBy);

        executeFindElement(element -> element.setLocator("myCustomBy"));

        verify(webDriver).findElement(customBy);
    }

    @Test
    public void shouldRejectDirectionWithoutRelativeSelector() {
        var e = Assertions.assertThrows(CitrusRuntimeException.class, () -> {
            executeFindElement(element -> {
                element.setId("myButton");
                element.setDirection("below");
            });
        });
        Assertions.assertEquals("Locator direction requires a relative-to selector", e.getMessage());
    }

    @Test
    public void shouldRejectUnknownDirection() {
        var e = Assertions.assertThrows(CitrusRuntimeException.class, () -> {
            executeFindElement(element -> {
                element.setCssSelector(".save");
                ElementAware.Element anchor = new ElementAware.Element();
                anchor.setCssSelector(".toolbar");
                element.setRelativeTo(anchor);
                element.setDirection("diagonal");
            });
        });
        Assertions.assertEquals("Invalid locator direction 'diagonal' - use one of above, below, left, right, near", e.getMessage());
    }

    @Test
    public void shouldRejectRelativeSelectorWithoutDirection() {
        var e = Assertions.assertThrows(CitrusRuntimeException.class, () -> {
            executeFindElement(element -> {
                element.setCssSelector(".save");
                ElementAware.Element anchor = new ElementAware.Element();
                anchor.setCssSelector(".toolbar");
                element.setRelativeTo(anchor);
            });
        });
        Assertions.assertEquals("Relative-to selector requires a direction", e.getMessage());
    }

    private void executeFindElement(Consumer<ElementAware.Element> locator) {
        context.setVariable("field", "myButton");

        ElementAware.Element element = new ElementAware.Element();
        locator.accept(element);

        FindElement findElement = new FindElement();
        findElement.setElement(element);

        findElement.browser(seleniumBrowser).build().execute(context);
    }
}
