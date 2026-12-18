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
import java.util.Locale;

import org.citrusframework.context.TestContext;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.openqa.selenium.By;
import org.openqa.selenium.NoSuchElementException;
import org.openqa.selenium.SearchContext;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.locators.RelativeLocator;

/**
 * Locates a web element on the current page using a selector property and value. The locator
 * resolves the selector into a Selenium {@link By} instance during test execution so dynamic
 * content such as test variables in the selector value are resolved properly.
 *
 * Supported selector properties are {@code id}, {@code name}, {@code class-name},
 * {@code link-text}, {@code partial-link-text}, {@code css-selector}, {@code tag-name}
 * and {@code xpath}.
 *
 * @since 5.1
 */
public class ElementLocator {

    /**
     * Relative position of the target element with respect to the configured anchor element.
     */
    public enum Direction {
        ABOVE, BELOW, LEFT, RIGHT, NEAR;

        /**
         * Parses a direction name case-insensitively.
         * @param value the direction name
         * @return the matching direction
         */
        public static Direction fromString(String value) {
            try {
                return valueOf(value.trim().toUpperCase(Locale.ROOT));
            } catch (RuntimeException e) {
                throw new CitrusRuntimeException(String.format(
                        "Invalid locator direction '%s' - use one of above, below, left, right, near", value), e);
            }
        }
    }

    private final By by;
    private final String property;
    private final String propertyValue;
    private final String locatorReference;
    private final ElementLocator shadowRootHost;
    private final ElementLocator relativeTo;
    private final Direction direction;

    private ElementLocator(By by, String property, String propertyValue) {
        this(by, property, propertyValue, null, null, null, null);
    }

    private ElementLocator(By by, String property, String propertyValue, String locatorReference,
            ElementLocator shadowRootHost, ElementLocator relativeTo, Direction direction) {
        this.by = by;
        this.property = property;
        this.propertyValue = propertyValue;
        this.locatorReference = locatorReference;
        this.shadowRootHost = shadowRootHost;
        this.relativeTo = relativeTo;
        this.direction = direction;
    }

    /**
     * Creates a locator from a pre-built {@link By} instance. The {@code By} instance is used as is.
     * @param by
     * @return
     */
    public static ElementLocator of(By by) {
        return new ElementLocator(by, null, null);
    }

    /**
     * Creates a locator from a selector property and value.
     * @param property
     * @param propertyValue
     * @return
     */
    public static ElementLocator of(String property, String propertyValue) {
        return new ElementLocator(null, property, propertyValue);
    }

    /**
     * Creates a locator from a custom {@link By} bean reference resolved through the test context
     * reference resolver during execution.
     * @param locatorReference the bean reference name
     * @return
     */
    public static ElementLocator ofReference(String locatorReference) {
        if (locatorReference == null || locatorReference.isBlank()) {
            throw new CitrusRuntimeException("Locator reference must not be blank");
        }
        return new ElementLocator(null, null, null, locatorReference, null, null, null);
    }

    /**
     * Returns a locator that searches this locator inside the shadow root of the given host locator.
     * @param host the locator identifying the shadow host element
     * @return a composed locator
     */
    public ElementLocator withShadowRoot(ElementLocator host) {
        if (host == null) {
            throw new CitrusRuntimeException("Shadow root locator requires a shadow-root host");
        }
        return new ElementLocator(by, property, propertyValue, locatorReference, host, relativeTo, direction);
    }

    /**
     * Returns a locator that searches this locator relative to the given anchor locator.
     * @param anchor the locator identifying the anchor element
     * @param direction the relative direction
     * @return a composed locator
     */
    public ElementLocator withRelativeTo(ElementLocator anchor, Direction direction) {
        if (anchor == null) {
            throw new CitrusRuntimeException("Relative locator requires a relative-to anchor");
        }
        if (direction == null) {
            throw new CitrusRuntimeException("Relative locator requires a direction");
        }
        return new ElementLocator(by, property, propertyValue, locatorReference, shadowRootHost, anchor, direction);
    }

    /**
     * Resolves the locator into a Selenium {@link By} instance. Any dynamic content in the
     * selector value gets resolved with the given test context.
     * @param context
     * @return
     */
    public By resolve(TestContext context) {
        if (shadowRootHost != null) {
            throw new CitrusRuntimeException("Shadow root locators require findElement or findElements execution");
        }

        By leafBy = resolveLeaf(context);
        if (relativeTo != null) {
            return applyDirection(leafBy, relativeTo.resolve(context), direction);
        }
        return leafBy;
    }

    /**
     * Finds the first matching element, resolving shadow-root and relative locator compositions.
     * @param driver the web driver
     * @param context the test context
     * @return the matching element
     */
    public WebElement findElement(WebDriver driver, TestContext context) {
        return findElementInScope(driver, context);
    }

    /**
     * Finds all matching elements, resolving shadow-root and relative locator compositions.
     * @param driver the web driver
     * @param context the test context
     * @return matching elements
     */
    public List<WebElement> findElements(WebDriver driver, TestContext context) {
        return findElementsInScope(driver, context);
    }

    private WebElement findElementInScope(SearchContext scope, TestContext context) {
        SearchContext effectiveScope = effectiveScope(scope, context);
        By leafBy = resolveLeaf(context);
        if (relativeTo != null) {
            WebElement anchor = relativeTo.findElementInScope(effectiveScope, context);
            return effectiveScope.findElement(applyDirection(leafBy, anchor, direction));
        }
        return effectiveScope.findElement(leafBy);
    }

    private List<WebElement> findElementsInScope(SearchContext scope, TestContext context) {
        SearchContext effectiveScope;
        try {
            effectiveScope = effectiveScope(scope, context);
        } catch (NoSuchElementException e) {
            return List.of();
        }

        By leafBy = resolveLeaf(context);
        if (relativeTo != null) {
            WebElement anchor;
            try {
                anchor = relativeTo.findElementInScope(effectiveScope, context);
            } catch (NoSuchElementException e) {
                return List.of();
            }
            return effectiveScope.findElements(applyDirection(leafBy, anchor, direction));
        }
        return effectiveScope.findElements(leafBy);
    }

    private SearchContext effectiveScope(SearchContext scope, TestContext context) {
        if (shadowRootHost == null) {
            return scope;
        }

        WebElement host = shadowRootHost.findElementInScope(scope, context);
        SearchContext shadowRoot = host.getShadowRoot();
        if (shadowRoot == null) {
            throw new CitrusRuntimeException(String.format("Failed to access shadow root for element '%s'", shadowRootHost));
        }
        return shadowRoot;
    }

    /**
     * Creates a readable description of this locator for error messages.
     * @param context the test context used to resolve dynamic content
     * @return locator description
     */
    public String describe(TestContext context) {
        if (shadowRootHost == null && relativeTo == null) {
            return resolveLeaf(context).toString();
        }

        StringBuilder description = new StringBuilder();
        if (shadowRootHost != null) {
            description.append("shadow-root ").append(shadowRootHost.describe(context)).append(" -> ");
        }
        description.append("target ").append(resolveLeaf(context));
        if (relativeTo != null) {
            description.append(" ").append(direction.name().toLowerCase()).append(" ").append(relativeTo.describe(context));
        }
        return description.toString();
    }

    private By resolveLeaf(TestContext context) {
        if (by != null) {
            return by;
        }

        if (locatorReference != null) {
            By resolved = context.getReferenceResolver().resolve(locatorReference, By.class);
            if (resolved == null) {
                throw new CitrusRuntimeException("Failed to resolve locator reference '" + locatorReference + "'");
            }
            return resolved;
        }

        String value = context.replaceDynamicContentInString(propertyValue);

        return switch (property) {
            case "id" -> By.id(value);
            case "name" -> By.name(value);
            case "class-name" -> By.className(value);
            case "link-text" -> By.linkText(value);
            case "partial-link-text" -> By.partialLinkText(value);
            case "css-selector" -> By.cssSelector(value);
            case "tag-name" -> By.tagName(value);
            case "xpath" -> By.xpath(value);
            default -> throw new CitrusRuntimeException("Unknown selector type: " + property);
        };
    }

    private By applyDirection(By leafBy, WebElement anchor, Direction relativeDirection) {
        return applyDirection(RelativeLocator.with(leafBy), anchor, relativeDirection);
    }

    private By applyDirection(By leafBy, By anchorBy, Direction relativeDirection) {
        return applyDirection(RelativeLocator.with(leafBy), anchorBy, relativeDirection);
    }

    private By applyDirection(RelativeLocator.RelativeBy relativeBy, WebElement anchor, Direction relativeDirection) {
        if (relativeDirection == null) {
            throw new CitrusRuntimeException("Relative locator requires a direction");
        }
        return switch (relativeDirection) {
            case ABOVE -> relativeBy.above(anchor);
            case BELOW -> relativeBy.below(anchor);
            case LEFT -> relativeBy.toLeftOf(anchor);
            case RIGHT -> relativeBy.toRightOf(anchor);
            case NEAR -> relativeBy.near(anchor);
        };
    }

    private By applyDirection(RelativeLocator.RelativeBy relativeBy, By anchorBy, Direction relativeDirection) {
        if (relativeDirection == null) {
            throw new CitrusRuntimeException("Relative locator requires a direction");
        }
        return switch (relativeDirection) {
            case ABOVE -> relativeBy.above(anchorBy);
            case BELOW -> relativeBy.below(anchorBy);
            case LEFT -> relativeBy.toLeftOf(anchorBy);
            case RIGHT -> relativeBy.toRightOf(anchorBy);
            case NEAR -> relativeBy.near(anchorBy);
        };
    }

    /**
     * Gets the by.
     */
    public By getBy() {
        return by;
    }

    /**
     * Gets the property.
     */
    public String getProperty() {
        return property;
    }

    /**
     * Gets the propertyValue.
     */
    public String getPropertyValue() {
        return propertyValue;
    }

    /**
     * Gets the custom locator bean reference.
     */
    public String getLocatorReference() {
        return locatorReference;
    }

    /**
     * Gets the shadow root host locator.
     */
    public ElementLocator getShadowRootHost() {
        return shadowRootHost;
    }

    /**
     * Gets the relative anchor locator.
     */
    public ElementLocator getRelativeTo() {
        return relativeTo;
    }

    /**
     * Gets the relative direction.
     */
    public Direction getDirection() {
        return direction;
    }
}
