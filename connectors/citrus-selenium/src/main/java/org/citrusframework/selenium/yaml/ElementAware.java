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

import java.util.function.BiConsumer;

import org.citrusframework.api.actions.selenium.SeleniumElementActionBuilderBase;
import org.citrusframework.api.yaml.SchemaProperty;
import org.citrusframework.api.yaml.SchemaType;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.selenium.model.ElementLocator;
import org.citrusframework.util.StringUtils;

public interface ElementAware {

    /**
     * Gets the element aware builder to work with.
     * @return the element aware builder.
     */
    SeleniumElementActionBuilderBase<?, ?> getElementBuilder();

    /**
     * Sets the element properties on the element aware builder. Locator values may use test variables
     * which are resolved when the action is executed.
     * @param element
     */
    default void setElement(Element element) {
        ElementLocator locator = toElementLocator(element);
        if (locator != null) {
            getElementBuilder().element(locator);
        }
    }

    /**
     * Converts a YAML element model into a recursive locator descriptor.
     * @param element the YAML element model
     * @return the locator descriptor or {@code null} when no selector is configured
     */
    static ElementLocator toElementLocator(Element element) {
        if (element == null) {
            return null;
        }

        String property = null;
        String propertyValue = null;
        boolean hasSelector = false;
        if (element.getId() != null) {
            property = "id";
            propertyValue = element.getId();
            hasSelector = true;
        } else if (element.getName() != null) {
            property = "name";
            propertyValue = element.getName();
            hasSelector = true;
        } else if (element.getLinkText() != null) {
            property = "link-text";
            propertyValue = element.getLinkText();
            hasSelector = true;
        } else if (element.getPartialLinkText() != null) {
            property = "partial-link-text";
            propertyValue = element.getPartialLinkText();
            hasSelector = true;
        } else if (element.getXpath() != null) {
            property = "xpath";
            propertyValue = element.getXpath();
            hasSelector = true;
        } else if (element.getCssSelector() != null) {
            property = "css-selector";
            propertyValue = element.getCssSelector();
            hasSelector = true;
        } else if (element.getProperty() != null) {
            property = element.getProperty().getName();
            propertyValue = element.getProperty().getValue();
            hasSelector = true;
        } else if (element.getClassName() != null) {
            property = "class-name";
            propertyValue = element.getClassName();
            hasSelector = true;
        } else if (element.getTagName() != null) {
            property = "tag-name";
            propertyValue = element.getTagName();
            hasSelector = true;
        }

        ElementLocator locator;
        if (StringUtils.hasText(element.getLocator())) {
            if (hasSelector) {
                throw new CitrusRuntimeException("Element locator reference must not be combined with selector attributes");
            }
            locator = ElementLocator.ofReference(element.getLocator());
        } else if (hasSelector) {
            locator = ElementLocator.of(property, propertyValue);
        } else {
            locator = null;
        }

        ElementLocator shadowRoot = toElementLocator(element.getShadowRoot());
        if (shadowRoot != null) {
            if (locator == null) {
                throw new CitrusRuntimeException("Shadow-root locator requires an element selector");
            }
            locator = locator.withShadowRoot(shadowRoot);
        }

        ElementLocator relativeTo = toElementLocator(element.getRelativeTo());
        if (StringUtils.hasText(element.getDirection())) {
            if (relativeTo == null) {
                throw new CitrusRuntimeException("Locator direction requires a relative-to selector");
            }
            if (locator == null) {
                throw new CitrusRuntimeException("Relative locator requires an element selector");
            }
            locator = locator.withRelativeTo(relativeTo, ElementLocator.Direction.fromString(element.getDirection()));
        } else if (relativeTo != null) {
            throw new CitrusRuntimeException("Relative-to selector requires a direction");
        }

        return locator;
    }

    /**
     * Sets the element properties using the given consumer. Used by actions that work with
     * more than one element, e.g. drag and drop with source and target element.
     * @param element
     * @param propertyConsumer
     */
    static void setElement(Element element, BiConsumer<String, String> propertyConsumer) {
        if (element.getId() != null) {
            propertyConsumer.accept("id", element.id);
        } else if (element.getName() != null) {
            propertyConsumer.accept("name", element.name);
        } else if (element.getLinkText() != null) {
            propertyConsumer.accept("link-text", element.linkText);
        } else if (element.getPartialLinkText() != null) {
            propertyConsumer.accept("partial-link-text", element.partialLinkText);
        } else if (element.getXpath() != null) {
            propertyConsumer.accept("xpath", element.xpath);
        } else if (element.getCssSelector() != null) {
            propertyConsumer.accept("css-selector", element.cssSelector);
        } else if (element.getProperty() != null) {
            propertyConsumer.accept(element.getProperty().getName(), element.getProperty().getValue());
        } else if (element.getClassName() != null) {
            propertyConsumer.accept("class-name", element.className);
        } else if (element.getTagName() != null) {
            propertyConsumer.accept("tag-name", element.tagName);
        }
    }

    @SchemaType(name = "SeleniumElement", description = "Selenium element locator specification.")
    class Element {
        private String id;
        private String name;
        private String tagName;
        private String className;
        private Property property;

        private String linkText;
        private String partialLinkText;
        private String xpath;
        private String cssSelector;
        private String direction;
        private String locator;
        private Element shadowRoot;
        private Element relativeTo;

        @SchemaProperty(description = "HTML element ID selector.")
        public void setId(String id) {
            this.id = id;
        }

        public String getId() {
            return id;
        }

        @SchemaProperty(description = "HTML element name attribute selector.")
        public void setName(String name) {
            this.name = name;
        }

        public String getName() {
            return name;
        }

        public String getTagName() {
            return tagName;
        }

        @SchemaProperty(description = "HTML tag name selector.")
        public void setTagName(String tagName) {
            this.tagName = tagName;
        }

        public String getClassName() {
            return className;
        }

        @SchemaProperty(description = "HTML class name selector.")
        public void setClassName(String className) {
            this.className = className;
        }

        @SchemaProperty(description = "Link text selector.")
        public void setLinkText(String linkText) {
            this.linkText = linkText;
        }

        public String getLinkText() {
            return linkText;
        }

        @SchemaProperty(description = "Partial link text selector.")
        public void setPartialLinkText(String partialLinkText) {
            this.partialLinkText = partialLinkText;
        }

        public String getPartialLinkText() {
            return partialLinkText;
        }

        @SchemaProperty(description = "XPath selector for the target element.")
        public void setXpath(String xpath) {
            this.xpath = xpath;
        }

        public String getXpath() {
            return xpath;
        }

        @SchemaProperty(description = "CSS selector for the target element.")
        public void setCssSelector(String cssSelector) {
            this.cssSelector = cssSelector;
        }

        public String getCssSelector() {
            return cssSelector;
        }

        @SchemaProperty(description = "Custom element property locator with name/value pair.")
        public void setProperty(Property property) {
            this.property = property;
        }

        public Property getProperty() {
            return property;
        }

        @SchemaProperty(description = "Relative position to the relative-to anchor element: above, below, left, right or near.")
        public void setDirection(String direction) {
            this.direction = direction;
        }

        public String getDirection() {
            return direction;
        }

        @SchemaProperty(description = "Custom Selenium By bean reference.")
        public void setLocator(String locator) {
            this.locator = locator;
        }

        public String getLocator() {
            return locator;
        }

        @SchemaProperty(description = "Shadow root host element selector.")
        public void setShadowRoot(Element shadowRoot) {
            this.shadowRoot = shadowRoot;
        }

        public Element getShadowRoot() {
            return shadowRoot;
        }

        @SchemaProperty(description = "Anchor element selector for relative lookups.")
        public void setRelativeTo(Element relativeTo) {
            this.relativeTo = relativeTo;
        }

        public Element getRelativeTo() {
            return relativeTo;
        }

        public static class Property {
            private String name;
            private String value;

            @SchemaProperty
            public void setName(String name) {
                this.name = name;
            }

            public String getName() {
                return name;
            }

            @SchemaProperty
            public void setValue(String value) {
                this.value = value;
            }

            public String getValue() {
                return value;
            }
        }
    }
}
