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

package org.citrusframework.base.validation.matcher.core;

import org.citrusframework.api.yaml.SchemaType;
import org.citrusframework.context.TestContext;
import org.citrusframework.exceptions.ValidationException;
import org.citrusframework.validation.matcher.StringValidationMatcher;

/**
 * ValidationMatcher ignores all new line characters in value and control value.
 *
 * @since 2.7.6
 */
@SchemaType(description = "Validates string equality after removing newline characters and ignoring letter case.")
public class IgnoreNewLineValidationMatcher implements StringValidationMatcher {

    public void validate(String fieldName, String value, String control, TestContext context) throws ValidationException {
        if (value == null) {
            throw new ValidationException(this.getClass().getSimpleName()
                    + " failed for field '" + fieldName
                    + "'. Received value is 'null', control value is '" + control + "'.");
        }

        String normalizedValue = value.replaceAll("\\r(\\n)?", "\n").replaceAll("\\n", "");
        String normalizedControl = control.replaceAll("\\r(\\n)?", "\n").replaceAll("\\n", "");

        if (!normalizedValue.equalsIgnoreCase(normalizedControl)) {
            throw new ValidationException(this.getClass().getSimpleName()
                    + " failed for field '" + fieldName
                    + "'. Received value is '" + normalizedValue
                    + "', control value is '" + normalizedControl + "'.");
        }
    }
}
