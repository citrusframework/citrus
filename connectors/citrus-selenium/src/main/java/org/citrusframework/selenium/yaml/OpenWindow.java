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

import org.citrusframework.TestActor;
import org.citrusframework.selenium.actions.AbstractSeleniumAction;
import org.citrusframework.selenium.actions.OpenWindowAction;
import org.citrusframework.selenium.endpoint.SeleniumBrowser;
import org.citrusframework.api.yaml.SchemaProperty;

public class OpenWindow extends AbstractSeleniumAction.Builder<OpenWindowAction, OpenWindow> {

    private final OpenWindowAction.Builder delegate = new OpenWindowAction.Builder();

    @SchemaProperty(description = "Name to assign to the newly opened browser window.")
    public void setName(String name) {
        this.delegate.window(name);
    }

    @SchemaProperty(description = "Name to assign to the newly opened browser window.")
    public void setWindow(String windowName) {
        this.delegate.window(windowName);
    }

    @SchemaProperty(description = "Type of browsing context to open: tab or window.")
    public void setType(String type) {
        this.delegate.type(type);
    }

    @Override
    public OpenWindow description(String description) {
        delegate.description(description);
        return this;
    }

    @Override
    public OpenWindow actor(TestActor actor) {
        delegate.actor(actor);
        return this;
    }

    @Override
    public OpenWindow browser(SeleniumBrowser seleniumBrowser) {
        delegate.browser(seleniumBrowser);
        return this;
    }

    @Override
    public OpenWindowAction build() {
        return delegate.build();
    }
}
