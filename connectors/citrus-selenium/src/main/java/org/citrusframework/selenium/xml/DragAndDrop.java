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

package org.citrusframework.selenium.xml;

import jakarta.xml.bind.annotation.XmlElement;
import jakarta.xml.bind.annotation.XmlRootElement;
import org.citrusframework.TestActor;
import org.citrusframework.api.actions.selenium.SeleniumElementActionBuilderBase;
import org.citrusframework.selenium.actions.AbstractSeleniumAction;
import org.citrusframework.selenium.actions.DragAndDropAction;
import org.citrusframework.selenium.endpoint.SeleniumBrowser;
import org.citrusframework.selenium.model.ElementLocator;

@XmlRootElement(name = "drag-and-drop")
public class DragAndDrop extends AbstractSeleniumAction.Builder<DragAndDropAction, DragAndDrop> implements ElementAware {

    private final DragAndDropAction.Builder delegate = new DragAndDropAction.Builder();

    @Override
    @XmlElement
    public void setElement(Element element) {
        ElementAware.super.setElement(element);
    }

    @XmlElement
    public void setTarget(Element target) {
        ElementLocator locator = ElementAware.toElementLocator(target);
        if (locator != null) {
            delegate.target(locator);
        }
    }

    @Override
    public SeleniumElementActionBuilderBase<?, ?> getElementBuilder() {
        return delegate;
    }

    @Override
    public DragAndDrop description(String description) {
        delegate.description(description);
        return this;
    }

    @Override
    public DragAndDrop actor(TestActor actor) {
        delegate.actor(actor);
        return this;
    }

    @Override
    public DragAndDrop browser(SeleniumBrowser seleniumBrowser) {
        delegate.browser(seleniumBrowser);
        return this;
    }

    @Override
    public DragAndDropAction build() {
        return delegate.build();
    }
}
