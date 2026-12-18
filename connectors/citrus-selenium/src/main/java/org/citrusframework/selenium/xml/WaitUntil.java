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
import org.citrusframework.api.actions.selenium.SeleniumElementActionBuilderBase;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.selenium.actions.AbstractSeleniumAction;
import org.citrusframework.selenium.actions.WaitUntilAction;
import org.citrusframework.selenium.endpoint.SeleniumBrowser;
import org.citrusframework.util.StringUtils;

@XmlRootElement(name = "wait")
public class WaitUntil extends AbstractSeleniumAction.Builder<WaitUntilAction, WaitUntil> implements ElementAware {

    private final WaitUntilAction.Builder delegate = new WaitUntilAction.Builder();
    private String until;
    private String condition;

    @Override
    @XmlElement
    public void setElement(Element element) {
        ElementAware.super.setElement(element);
    }

    @XmlAttribute
    public void setTimeout(long timeout) {
        this.delegate.timeout(timeout);
    }

    @XmlAttribute
    public void setUntil(String until) {
        this.until = until;
    }

    @XmlAttribute
    public void setCondition(String condition) {
        this.condition = condition;
    }

    @XmlAttribute
    public void setExpected(String expected) {
        this.delegate.expected(expected);
    }

    @Override
    public SeleniumElementActionBuilderBase<?, ?> getElementBuilder() {
        return delegate;
    }

    @Override
    public WaitUntil description(String description) {
        delegate.description(description);
        return this;
    }

    @Override
    public WaitUntil actor(TestActor actor) {
        delegate.actor(actor);
        return this;
    }

    @Override
    public WaitUntil browser(SeleniumBrowser seleniumBrowser) {
        delegate.browser(seleniumBrowser);
        return this;
    }

    @Override
    public WaitUntilAction build() {
        validateConditionAliases();
        if (StringUtils.hasText(until)) {
            delegate.condition(until);
        } else if (StringUtils.hasText(condition)) {
            delegate.condition(condition);
        }
        return delegate.build();
    }

    private void validateConditionAliases() {
        if (StringUtils.hasText(until) && StringUtils.hasText(condition) && !until.equals(condition)) {
            throw new CitrusRuntimeException("Conflicting wait attributes 'until' and 'condition' - use only one of them");
        }
    }
}
