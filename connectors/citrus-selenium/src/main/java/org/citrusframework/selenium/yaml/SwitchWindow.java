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
import org.citrusframework.selenium.actions.SwitchWindowAction;
import org.citrusframework.selenium.endpoint.SeleniumBrowser;
import org.citrusframework.api.yaml.SchemaProperty;
import org.citrusframework.api.yaml.SchemaType;

@SchemaType(description = "Selenium switch window action.")
public class SwitchWindow extends AbstractSeleniumAction.Builder<SwitchWindowAction, SwitchWindow> {

    private final SwitchWindowAction.Builder delegate = new SwitchWindowAction.Builder();

    @SchemaProperty(description = "Name of the browser window to switch or focus to.")
    public void setName(String name) {
        this.delegate.window(name);
    }

    @SchemaProperty(description = "Name of the browser window to switch or focus to.")
    public void setWindow(String name) {
        this.delegate.window(name);
    }

    @Override
    public SwitchWindow description(String description) {
        delegate.description(description);
        return this;
    }

    @Override
    public SwitchWindow actor(TestActor actor) {
        delegate.actor(actor);
        return this;
    }

    @Override
    public SwitchWindow browser(SeleniumBrowser seleniumBrowser) {
        delegate.browser(seleniumBrowser);
        return this;
    }

    @Override
    public SwitchWindowAction build() {
        return delegate.build();
    }
}
