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

package org.citrusframework.base.functions.core;

import java.util.Collections;

import org.citrusframework.base.UnitTestSupport;
import org.citrusframework.exceptions.InvalidFunctionUsageException;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;

public class AbsoluteFunctionTest extends UnitTestSupport {
    AbsoluteFunction function = new AbsoluteFunction();

    @Test
    public void testFunction() {
        Assertions.assertEquals("0.0", function.execute(Collections.singletonList("-0.0"), context));
        Assertions.assertEquals("0", function.execute(Collections.singletonList("-0"), context));
        Assertions.assertEquals("2.0", function.execute(Collections.singletonList("2.0"), context));
        Assertions.assertEquals("2", function.execute(Collections.singletonList("2"), context));
        Assertions.assertEquals("2.5", function.execute(Collections.singletonList("2.5"), context));
        Assertions.assertEquals("2.0", function.execute(Collections.singletonList("-2.0"), context));
        Assertions.assertEquals("2", function.execute(Collections.singletonList("-2"), context));
        Assertions.assertEquals("2.5", function.execute(Collections.singletonList("-2.5"), context));
    }

    @Test
    public void testIntegerMinValue() {
        Assertions.assertEquals("2147483648", function.execute(Collections.singletonList("-2147483648"), context));
        Assertions.assertEquals("2147483647", function.execute(Collections.singletonList("-2147483647"), context));
    }

    @Test
    public void testWrongParameterUsage() {
        assertThrows(NumberFormatException.class, () -> {
            function.execute(Collections.singletonList("no digit"), context);
        });
    }

    @Test
    public void testNoParameters() {
        assertThrows(InvalidFunctionUsageException.class, () -> {
            function.execute(Collections.<String>emptyList(), context);
        });
    }
}
