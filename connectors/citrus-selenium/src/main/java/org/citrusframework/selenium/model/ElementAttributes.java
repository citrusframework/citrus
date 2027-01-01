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

import org.openqa.selenium.WebElement;

/**
 * Reads element attributes consistently by preferring the DOM attribute and falling back to
 * Selenium's legacy attribute lookup when no DOM attribute is present.
 */
public final class ElementAttributes {

    private ElementAttributes() {
    }

    /**
     * Returns the DOM attribute value, or falls back to the legacy attribute value when the DOM
     * attribute is absent.
     * @param element the web element
     * @param name the attribute name
     * @return the attribute value or {@code null}
     */
    public static String getAttribute(WebElement element, String name) {
        String value = element.getDomAttribute(name);
        return value != null ? value : element.getAttribute(name);
    }
}
