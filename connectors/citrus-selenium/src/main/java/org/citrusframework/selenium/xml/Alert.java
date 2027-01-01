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

import jakarta.xml.bind.annotation.XmlAttribute;
import jakarta.xml.bind.annotation.XmlElement;
import jakarta.xml.bind.annotation.XmlRootElement;
import org.citrusframework.TestActor;
import org.citrusframework.selenium.actions.AbstractSeleniumAction;
import org.citrusframework.selenium.actions.AlertAction;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.selenium.endpoint.SeleniumBrowser;
import org.citrusframework.util.StringUtils;

@XmlRootElement(name = "alert")
public class Alert extends AbstractSeleniumAction.Builder<AlertAction, Alert> {

    private final AlertAction.Builder delegate = new AlertAction.Builder();
    private String input;
    private String alertInput;

    /**
     * Add alert text validation.
     * @param text
     */
    @XmlElement
    public void setText(String text) {
        this.delegate.text(text);
    }

    /**
     * Send input text to an alert prompt.
     * @param input
     */
    @XmlAttribute
    public void setInput(String input) {
        this.input = input;
    }

    /**
     * Send input text to an alert prompt using child element.
     * @param input
     */
    @XmlElement(name = "alert-input")
    public void setAlertInput(String input) {
        this.alertInput = input;
    }

    /**
     * Accept alert dialog.
     */
    @XmlAttribute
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
    @XmlAttribute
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
        if (StringUtils.hasText(input) && StringUtils.hasText(alertInput) && !input.equals(alertInput)) {
            throw new CitrusRuntimeException("Conflicting alert input attributes 'input' and 'alert-input' - use only one of them");
        }
        String effectiveInput = StringUtils.hasText(input) ? input : alertInput;
        if (StringUtils.hasText(effectiveInput)) {
            delegate.input(effectiveInput);
        }
        return delegate.build();
    }
}
