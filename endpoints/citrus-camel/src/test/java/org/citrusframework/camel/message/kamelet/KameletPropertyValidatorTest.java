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

package org.citrusframework.camel.message.kamelet;

import java.util.Map;

import org.citrusframework.exceptions.CitrusRuntimeException;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class KameletPropertyValidatorTest {

    @Test
    void shouldPassWhenAllRequiredPropertiesPresent() {
        // test-kamelet has "field" as required property (defined in test resources)
        Assertions.assertDoesNotThrow(() ->
                KameletPropertyValidator.validate("test-kamelet", Map.of("field", "value")));
    }

    @Test
    void shouldFailWhenRequiredPropertyMissing() {
        CitrusRuntimeException exception = Assertions.assertThrows(CitrusRuntimeException.class, () ->
                KameletPropertyValidator.validate("test-kamelet", Map.of()));

        Assertions.assertTrue(exception.getMessage().contains("field"),
                "Error should mention missing property 'field': " + exception.getMessage());
    }

    @Test
    void shouldSkipValidationWhenDefinitionNotFound() {
        Assertions.assertDoesNotThrow(() ->
                KameletPropertyValidator.validate("non-existent-kamelet", Map.of()));
    }

    @Test
    void shouldPassWithExtraProperties() {
        Assertions.assertDoesNotThrow(() ->
                KameletPropertyValidator.validate("test-kamelet",
                        Map.of("field", "value", "extraProp", "extraValue")));
    }
}
