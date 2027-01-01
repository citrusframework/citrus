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

package org.citrusframework.validation.matcher.parameter;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class NumberParameterTest {

    @ParameterizedTest
    @CsvSource({"1, 1", "-42, -42"})
    void asIntegerParsesValue(String value, int expected) {
        NumberParameter parameter = new NumberParameter();
        parameter.setValue(value);

        Assertions.assertEquals(expected, parameter.asInteger());
    }

    @Test
    void asIntegerRejectsInvalidValue() {
        NumberParameter parameter = new NumberParameter();
        parameter.setValue("no number");

        Assertions.assertThrows(NumberFormatException.class, parameter::asInteger);
    }
}
