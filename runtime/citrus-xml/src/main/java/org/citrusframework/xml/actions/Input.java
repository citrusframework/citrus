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

package org.citrusframework.xml.actions;

import jakarta.xml.bind.annotation.XmlAttribute;
import jakarta.xml.bind.annotation.XmlElement;
import jakarta.xml.bind.annotation.XmlRootElement;

import org.citrusframework.TestActionBuilder;
import org.citrusframework.actions.InputAction;
import org.citrusframework.util.StringUtils;

@XmlRootElement(name = "input")
public class Input implements TestActionBuilder<InputAction> {

    protected final InputAction.Builder builder = new InputAction.Builder();

    @XmlElement
    public void setDescription(String value) {
        builder.description(value);
    }

    @XmlAttribute
    public void setMessage(String message) {
        if (StringUtils.hasText(message)) {
            builder.message(message);
        }
    }

    @XmlAttribute
    public void setVariable(String variable) {
        if (StringUtils.hasText(variable)) {
            builder.result(variable);
        }
    }

    @XmlAttribute(name = "valid-answers")
    public void setValidAnswers(String validAnswers) {
        if (StringUtils.hasText(validAnswers)) {
            builder.answers(validAnswers);
        }
    }

    @Override
    public InputAction build() {
        return builder.build();
    }
}
