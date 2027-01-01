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

import java.util.ArrayList;
import java.util.List;

import org.citrusframework.base.UnitTestSupport;
import org.citrusframework.exceptions.InvalidFunctionUsageException;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import static java.util.Collections.emptyList;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class SubstringAfterFunctionTest extends UnitTestSupport {
    SubstringAfterFunction function = new SubstringAfterFunction();

    @Test
    public void testFunction() {
        List<String> params = new ArrayList<>();
        params.add("Hallo,TestFramework");
        params.add(",");
        Assertions.assertEquals("TestFramework", function.execute(params, context));

        params.clear();
        params.add("This is a test");
        params.add("a");
        Assertions.assertEquals(" test", function.execute(params, context));
    }

    @Test
    public void testWhitespaceSearchString() {
        Assertions.assertEquals("b", function.execute(List.of("a b", " "), context));
        Assertions.assertEquals("b", function.execute(List.of("a\tb", "\t"), context));
        Assertions.assertEquals("b  c", function.execute(List.of("a  b  c", "  "), context));
        Assertions.assertEquals("ab", function.execute(List.of(" ab", " "), context));
        Assertions.assertEquals("", function.execute(List.of("ab ", " "), context));
        Assertions.assertEquals("ab", function.execute(List.of("ab", " "), context));
        Assertions.assertEquals("ab", function.execute(List.of("ab", ""), context));
    }

    @Test
    public void testSearchStringNotFound() {
        Assertions.assertEquals("Test/Framework", function.execute(List.of("Test/Framework", "::"), context));
        Assertions.assertEquals("Test/Framework", function.execute(List.of("Test/Framework", "x"), context));
    }

    @Test
    public void testNoParameters() {
        assertThrows(InvalidFunctionUsageException.class, () -> function.execute(emptyList(), context));
    }
}
