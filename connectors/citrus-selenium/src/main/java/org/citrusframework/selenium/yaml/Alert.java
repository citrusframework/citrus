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
import org.citrusframework.selenium.actions.AlertAction;
import org.citrusframework.selenium.endpoint.SeleniumBrowser;
import org.citrusframework.api.yaml.SchemaProperty;

public class Alert extends AbstractSeleniumAction.Builder<AlertAction, Alert> {

    private final AlertAction.Builder delegate = new AlertAction.Builder();

    /**
     * Add alert text validation.
     */
    @SchemaProperty(description = "Expected text displayed in the alert dialog.")
    public void setText(String text) {
        this.delegate.text(text);
    }

    /**
     * Send input text to an alert prompt.
     */
    @SchemaProperty(description = "Input text sent to an alert prompt before accepting or dismissing.")
    public void setInput(String input) {
        this.delegate.input(input);
    }

    /**
     * Accept alert dialog.
     */
    @SchemaProperty(description = "Accepts the alert when true; dismisses it when false.")
    public void setAccept(boolean accept) {
        if (accept) {
            this.delegate.accept();
        } else {
            this.delegate.dismiss();
        }
    }

    /**
     * Dismiss alert dialog.
     */
    @SchemaProperty(description = "Dismisses the alert when true; accepts it when false.")
    public void setDismiss(boolean dismiss) {
        if (dismiss) {
            this.delegate.dismiss();
        } else {
            this.delegate.accept();
        }
    }

    @Override
    public Alert description(String description) {
        delegate.description(description);
        return this;
    }

    @Override
    public Alert actor(TestActor actor) {
        delegate.actor(actor);
        return this;
    }

    @Override
    public Alert browser(SeleniumBrowser seleniumBrowser) {
        delegate.browser(seleniumBrowser);
        return this;
    }

    @Override
    public AlertAction build() {
        return delegate.build();
    }
}
