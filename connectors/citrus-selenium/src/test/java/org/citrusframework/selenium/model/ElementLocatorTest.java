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

package org.citrusframework.selenium.model;

import java.util.List;
import java.util.Map;

import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.junit.jupiter.AbstractUnitTest;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.openqa.selenium.By;
import org.openqa.selenium.NoSuchElementException;
import org.openqa.selenium.SearchContext;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.locators.RelativeLocator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;


/**
 * @since 5.1
 */
public class ElementLocatorTest extends AbstractUnitTest {

    @Test
    public void testResolveBy() {
        By by = By.id("myButton");
        assertEquals(ElementLocator.of(by).resolve(context), by);
    }

    @Test
    public void testResolveId() {
        assertEquals(ElementLocator.of("id", "myButton").resolve(context), By.id("myButton"));
    }

    @Test
    public void testResolveName() {
        assertEquals(ElementLocator.of("name", "userName").resolve(context), By.name("userName"));
    }

    @Test
    public void testResolveClassName() {
        assertEquals(ElementLocator.of("class-name", "clickable").resolve(context), By.className("clickable"));
    }

    @Test
    public void testResolveLinkText() {
        assertEquals(ElementLocator.of("link-text", "Click me").resolve(context), By.linkText("Click me"));
    }

    @Test
    public void testResolvePartialLinkText() {
        assertEquals(ElementLocator.of("partial-link-text", "Click").resolve(context), By.partialLinkText("Click"));
    }

    @Test
    public void testResolveCssSelector() {
        assertEquals(ElementLocator.of("css-selector", "#myButton").resolve(context), By.cssSelector("#myButton"));
    }

    @Test
    public void testResolveTagName() {
        assertEquals(ElementLocator.of("tag-name", "button").resolve(context), By.tagName("button"));
    }

    @Test
    public void testResolveXpath() {
        assertEquals(ElementLocator.of("xpath", "//button[@id='myButton']").resolve(context), By.xpath("//button[@id='myButton']"));
    }

    @Test
    public void testResolveDynamicContent() {
        context.setVariable("buttonId", "myButton");

        assertEquals(ElementLocator.of("id", "${buttonId}").resolve(context), By.id("myButton"));
    }

    @Test
    public void testUnknownSelectorType() {
        var e = assertThrows(CitrusRuntimeException.class, () -> {
        ElementLocator.of("unknown", "myButton").resolve(context);
    });
        assertTrue(e.getMessage().matches("Unknown selector type: unknown"), e.getMessage());
    }

    @Test
    public void testFindElementAndElementsUseDriverByDefault() {
        WebDriver driver = mock(WebDriver.class);
        WebElement target = mock(WebElement.class);
        when(driver.findElement(By.id("myButton"))).thenReturn(target);
        when(driver.findElements(By.id("myButton"))).thenReturn(List.of(target));

        ElementLocator locator = ElementLocator.of("id", "myButton");

        assertSame(target, locator.findElement(driver, context));
        assertEquals(List.of(target), locator.findElements(driver, context));
        verify(driver).findElement(By.id("myButton"));
        verify(driver).findElements(By.id("myButton"));
    }

    @Test
    public void testFindElementInShadowRoot() {
        WebDriver driver = mock(WebDriver.class);
        WebElement host = mock(WebElement.class);
        WebElement target = mock(WebElement.class);
        SearchContext shadowRoot = mock(SearchContext.class);
        when(driver.findElement(By.id("host"))).thenReturn(host);
        when(host.getShadowRoot()).thenReturn(shadowRoot);
        when(shadowRoot.findElement(By.cssSelector(".save"))).thenReturn(target);

        ElementLocator locator = ElementLocator.of("css-selector", ".save")
                .withShadowRoot(ElementLocator.of("id", "host"));

        assertSame(target, locator.findElement(driver, context));
        verify(driver).findElement(By.id("host"));
        verify(shadowRoot).findElement(By.cssSelector(".save"));
    }

    @Test
    public void testFindElementsInShadowRoot() {
        WebDriver driver = mock(WebDriver.class);
        WebElement host = mock(WebElement.class);
        WebElement target = mock(WebElement.class);
        SearchContext shadowRoot = mock(SearchContext.class);
        when(driver.findElement(By.id("host"))).thenReturn(host);
        when(host.getShadowRoot()).thenReturn(shadowRoot);
        when(shadowRoot.findElements(By.className("item"))).thenReturn(List.of(target));

        ElementLocator locator = ElementLocator.of("class-name", "item")
                .withShadowRoot(ElementLocator.of("id", "host"));

        assertEquals(List.of(target), locator.findElements(driver, context));
        verify(shadowRoot).findElements(By.className("item"));
    }

    @Test
    public void testFindElementsReturnsEmptyWhenShadowRootHostIsMissing() {
        WebDriver driver = mock(WebDriver.class);
        when(driver.findElement(By.id("host"))).thenThrow(new NoSuchElementException("missing"));
        ElementLocator locator = ElementLocator.of("css-selector", ".item")
                .withShadowRoot(ElementLocator.of("id", "host"));

        assertEquals(List.of(), locator.findElements(driver, context));
        verify(driver).findElement(By.id("host"));
    }

    @Test
    public void testFindElementsReturnsEmptyWhenRelativeAnchorIsMissing() {
        WebDriver driver = mock(WebDriver.class);
        when(driver.findElement(By.cssSelector(".toolbar"))).thenThrow(new NoSuchElementException("missing"));
        ElementLocator locator = ElementLocator.of("css-selector", ".save")
                .withRelativeTo(ElementLocator.of("css-selector", ".toolbar"), ElementLocator.Direction.BELOW);

        assertEquals(List.of(), locator.findElements(driver, context));
        verify(driver).findElement(By.cssSelector(".toolbar"));
    }

    @Test
    public void testRelativeLocatorDirections() {
        assertRelativeDirection(ElementLocator.Direction.ABOVE, "above", 1);
        assertRelativeDirection(ElementLocator.Direction.BELOW, "below", 1);
        assertRelativeDirection(ElementLocator.Direction.LEFT, "left", 1);
        assertRelativeDirection(ElementLocator.Direction.RIGHT, "right", 1);
        assertRelativeDirection(ElementLocator.Direction.NEAR, "near", 2);
    }

    @Test
    public void testRelativeLocatorInsideShadowRootUsesShadowScopeForAnchorAndTarget() {
        WebDriver driver = mock(WebDriver.class);
        WebElement host = mock(WebElement.class);
        WebElement anchor = mock(WebElement.class);
        WebElement target = mock(WebElement.class);
        SearchContext shadowRoot = mock(SearchContext.class);
        ArgumentCaptor<By> byCaptor = ArgumentCaptor.forClass(By.class);

        when(driver.findElement(By.id("host"))).thenReturn(host);
        when(host.getShadowRoot()).thenReturn(shadowRoot);
        when(shadowRoot.findElement(any(By.class))).thenAnswer(invocation -> {
            By by = invocation.getArgument(0);
            return by instanceof RelativeLocator.RelativeBy ? target : anchor;
        });

        ElementLocator locator = ElementLocator.of("css-selector", ".save")
                .withShadowRoot(ElementLocator.of("id", "host"))
                .withRelativeTo(ElementLocator.of("css-selector", ".toolbar"), ElementLocator.Direction.BELOW);

        assertSame(target, locator.findElement(driver, context));
        verify(driver).findElement(By.id("host"));
        verify(shadowRoot, Mockito.times(2)).findElement(byCaptor.capture());

        assertEquals(By.cssSelector(".toolbar"), byCaptor.getAllValues().get(0));
        RelativeLocator.RelativeBy relativeBy = (RelativeLocator.RelativeBy) byCaptor.getAllValues().get(1);
        Map<String, Object> filter = relativeFilters(relativeBy).get(0);
        assertEquals("below", filter.get("kind"));
        assertEquals(anchor, ((List<?>) filter.get("args")).get(0));
    }

    @Test
    public void testNestedShadowRootsResolveInOrder() {
        WebDriver driver = mock(WebDriver.class);
        WebElement outerHost = mock(WebElement.class);
        WebElement innerHost = mock(WebElement.class);
        WebElement target = mock(WebElement.class);
        SearchContext outerShadow = mock(SearchContext.class);
        SearchContext innerShadow = mock(SearchContext.class);

        when(driver.findElement(By.id("outer"))).thenReturn(outerHost);
        when(outerHost.getShadowRoot()).thenReturn(outerShadow);
        when(outerShadow.findElement(By.id("inner"))).thenReturn(innerHost);
        when(innerHost.getShadowRoot()).thenReturn(innerShadow);
        when(innerShadow.findElement(By.cssSelector(".target"))).thenReturn(target);

        ElementLocator innerHostLocator = ElementLocator.of("id", "inner")
                .withShadowRoot(ElementLocator.of("id", "outer"));
        ElementLocator targetLocator = ElementLocator.of("css-selector", ".target")
                .withShadowRoot(innerHostLocator);

        assertSame(target, targetLocator.findElement(driver, context));
        verify(outerShadow).findElement(By.id("inner"));
        verify(innerShadow).findElement(By.cssSelector(".target"));
    }

    @Test
    public void testDynamicContentAppliesToLeafAndAnchor() {
        WebDriver driver = mock(WebDriver.class);
        WebElement anchor = mock(WebElement.class);
        WebElement target = mock(WebElement.class);
        context.setVariable("anchorClass", "toolbar");
        context.setVariable("targetClass", "save");
        when(driver.findElement(any(By.class))).thenAnswer(invocation -> {
            By by = invocation.getArgument(0);
            if (by instanceof RelativeLocator.RelativeBy) {
                return target;
            }
            return anchor;
        });

        ElementLocator locator = ElementLocator.of("css-selector", ".${targetClass}")
                .withRelativeTo(ElementLocator.of("css-selector", ".${anchorClass}"), ElementLocator.Direction.NEAR);

        assertSame(target, locator.findElement(driver, context));
        verify(driver).findElement(By.cssSelector(".toolbar"));
    }

    @Test
    public void testCustomByLocatorIsUsedAsLeaf() {
        WebDriver driver = mock(WebDriver.class);
        WebElement target = mock(WebElement.class);
        By customBy = By.linkText("Custom");
        ElementLocator locator = ElementLocator.of(customBy);
        when(driver.findElement(customBy)).thenReturn(target);

        assertSame(target, locator.findElement(driver, context));
        verify(driver).findElement(customBy);
    }

    @Test
    public void testRejectsMissingRelativeAnchorOrDirectionAndShadowHost() {
        ElementLocator locator = ElementLocator.of("id", "myButton");
        var missingAnchor = assertThrows(CitrusRuntimeException.class,
                () -> locator.withRelativeTo(null, ElementLocator.Direction.ABOVE));
        assertEquals("Relative locator requires a relative-to anchor", missingAnchor.getMessage());

        var missingDirection = assertThrows(CitrusRuntimeException.class,
                () -> locator.withRelativeTo(ElementLocator.of("id", "anchor"), null));
        assertEquals("Relative locator requires a direction", missingDirection.getMessage());

        var missingHost = assertThrows(CitrusRuntimeException.class,
                () -> locator.withShadowRoot(null));
        assertEquals("Shadow root locator requires a shadow-root host", missingHost.getMessage());
    }

    private void assertRelativeDirection(ElementLocator.Direction direction, String expectedKind, int expectedArgs) {
        WebDriver driver = mock(WebDriver.class);
        WebElement anchor = mock(WebElement.class);
        WebElement target = mock(WebElement.class);
        ArgumentCaptor<By> byCaptor = ArgumentCaptor.forClass(By.class);
        when(driver.findElement(any(By.class))).thenAnswer(invocation -> {
            By by = invocation.getArgument(0);
            return by instanceof RelativeLocator.RelativeBy ? target : anchor;
        });

        ElementLocator locator = ElementLocator.of("css-selector", ".save")
                .withRelativeTo(ElementLocator.of("css-selector", ".toolbar"), direction);

        assertSame(target, locator.findElement(driver, context));
        verify(driver, Mockito.times(2)).findElement(byCaptor.capture());
        RelativeLocator.RelativeBy relativeBy = byCaptor.getAllValues().stream()
                .filter(RelativeLocator.RelativeBy.class::isInstance)
                .map(RelativeLocator.RelativeBy.class::cast)
                .findFirst()
                .orElseThrow();

        Map<String, Object> filter = relativeFilters(relativeBy).get(0);
        assertEquals(expectedKind, filter.get("kind"));
        List<?> args = (List<?>) filter.get("args");
        assertEquals(expectedArgs, args.size());
        assertEquals(anchor, args.get(0));
        if (direction == ElementLocator.Direction.NEAR) {
            assertEquals(50, args.get(1));
        }
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> relativeFilters(By by) {
        Map<String, Object> payload = (Map<String, Object>) ((By.Remotable) by).getRemoteParameters().value();
        return (List<Map<String, Object>>) payload.get("filters");
    }
}
