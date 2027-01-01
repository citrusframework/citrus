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

package org.citrusframework.yaml.actions;

import org.citrusframework.TestActionBuilder;
import org.citrusframework.actions.InputAction;
import org.citrusframework.api.yaml.SchemaProperty;
import org.citrusframework.util.StringUtils;

public class Input implements TestActionBuilder<InputAction> {

    protected final InputAction.Builder builder = new InputAction.Builder();

    @SchemaProperty(advanced = true, description = "Test action description printed when the action is executed.")
    public void setDescription(String value) {
        builder.description(value);
    }

    @SchemaProperty(description = "The message displayed to the user before reading input.")
    public void setMessage(String message) {
        if (StringUtils.hasText(message)) {
            builder.message(message);
        }
    }

    @SchemaProperty(description = "The name of the variable that stores the user input.")
    public void setVariable(String variable) {
        if (StringUtils.hasText(variable)) {
            builder.result(variable);
        }
    }

    @SchemaProperty(description = "The valid answers separated by a slash, for example 'y/n'.")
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
