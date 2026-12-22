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
import org.citrusframework.validation.matcher.ValidationMatcher;

import java.util.List;
import java.util.UUID;

/**
 * This validation matcher checks if a valid UUID version 4 is present.
 */
@SchemaType(description = "Validates that the received value is a version 4 UUID.")
public class UuidV4ValidationMatcher implements ValidationMatcher {

    @Override
    public void validate(String fieldName, String value, List<String> controlParameters, TestContext context) throws ValidationException {
        if (value == null) {
            throwValidationException(fieldName, null);
        }

        try {
            UUID uuid = UUID.fromString(value);

            if (uuid.version() != 4 || !uuid.toString().equalsIgnoreCase(value)) {
                throwValidationException(fieldName, value);
            }
        } catch (IllegalArgumentException e) {
            throwValidationException(fieldName, value);
        }
    }

    private void throwValidationException(String fieldName, String value) {
        throw new ValidationException(this.getClass().getSimpleName()
                + " failed for field '" + fieldName
                + "'. Received value '" + value + "' is not a uuid v4.");
    }
}
