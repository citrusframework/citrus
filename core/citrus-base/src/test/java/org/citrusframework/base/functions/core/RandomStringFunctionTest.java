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
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.citrusframework.base.UnitTestSupport;
import org.citrusframework.exceptions.InvalidFunctionUsageException;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import static java.util.Collections.emptyList;
import static java.util.Collections.singletonList;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class RandomStringFunctionTest extends UnitTestSupport {

    private final RandomStringFunction function = new RandomStringFunction();

    @Test
    void configureChecksPositionalLimitsWithoutGeneratingStrings() {
        var parameters = function.getParameters();
        parameters.configure(List.of("0"), context);
        Assertions.assertEquals(0, parameters.getLength());
        parameters.configure(List.of("2147483647", "unknown", "notBoolean", "-2147483648"), context);
        Assertions.assertEquals(Integer.MAX_VALUE, parameters.getLength());
        Assertions.assertEquals(RandomStringFunction.NotationMethod.MIXED, parameters.getNotationMethod());
        Assertions.assertFalse(parameters.isIncludeNumbers());
        Assertions.assertEquals(Integer.MIN_VALUE, parameters.getMinNumberOfLetters());

        Assertions.assertAll(
                () -> assertThrows(InvalidFunctionUsageException.class, () -> parameters.configure(List.of(), context)),
                () -> assertThrows(InvalidFunctionUsageException.class, () -> parameters.configure(List.of("-1"), context)),
                () -> assertThrows(InvalidFunctionUsageException.class, () -> parameters.configure(List.of("1", "MIXED", "true", "0", "5"), context)),
                () -> assertThrows(NumberFormatException.class, () -> parameters.configure(List.of("2147483648"), context)),
                () -> assertThrows(NumberFormatException.class, () -> parameters.configure(List.of("1", "MIXED", "true", "-2147483649"), context)));
    }

    @Test
    public void testZeroLength() {
        Assertions.assertEquals("", function.execute(singletonList("0"), context));
    }

    @Test
    public void testZeroMinimumAndMaximumLength() {
        Assertions.assertEquals("", function.execute(List.of("0", "MIXED", "true", "0"), context));
    }

    @Test
    public void testLengthOne() {
        Assertions.assertEquals(1, function.execute(singletonList("1"), context).length());
    }

    @Test
    public void testSingleLetterAlphabet() {
        Assertions.assertEquals("A", RandomStringFunction.getRandomString(1, new char[] {'A'}, false, -1));
    }

    @Test
    public void testAllDigitsReachable() {
        String value = RandomStringFunction.getRandomString(1000, new char[] {'A'}, true, -1);

        Assertions.assertEquals('A', value.charAt(0));
        Assertions.assertTrue(value.matches("[A0-9]+"));
        Assertions.assertTrue(value.contains("9"));
    }

    @Test
    public void testFunction() {
        List<String> params = new ArrayList<>();
        params.add("3");

        Assertions.assertEquals(3, function.execute(params, context).length());

        params = new ArrayList<>();
        params.add("3");
        params.add("UPPERCASE");

        Assertions.assertEquals(3, function.execute(params, context).length());

        params = new ArrayList<>();
        params.add("3");
        params.add("LOWERCASE");

        Assertions.assertEquals(3, function.execute(params, context).length());

        params = new ArrayList<>();
        params.add("3");
        params.add("MIXED");

        Assertions.assertEquals(3, function.execute(params, context).length());

        params = new ArrayList<>();
        params.add("3");
        params.add("UNKNOWN");

        Assertions.assertEquals(3, function.execute(params, context).length());
    }

    @Test
    public void testWithNumbers() {
        List<String> params;
        params = new ArrayList<>();
        params.add("10");
        params.add("UPPERCASE");
        params.add("true");

        Assertions.assertEquals(10, function.execute(params, context).length());

        params = new ArrayList<>();
        params.add("10");
        params.add("LOWERCASE");
        params.add("true");

        Assertions.assertEquals(10, function.execute(params, context).length());

        params = new ArrayList<>();
        params.add("10");
        params.add("MIXED");
        params.add("true");

        Assertions.assertEquals(10, function.execute(params, context).length());

        params = new ArrayList<>();
        params.add("10");
        params.add("UNKNOWN");
        params.add("true");

        Assertions.assertEquals(10, function.execute(params, context).length());
    }

    @Test
    public void testWrongParameterUsage() {
        assertThrows(InvalidFunctionUsageException.class, () -> function.execute(singletonList("-1"), context));
    }

    @Test
    public void testNoParameters() {
        assertThrows(InvalidFunctionUsageException.class, () -> function.execute(emptyList(), context));
    }

    @Test
    public void testTooManyParameters() {
        List<String> params = new ArrayList<>();
        params.add("3");
        params.add("UPPERCASE");
        params.add("true");
        params.add("0");
        params.add("too many");

        assertThrows(InvalidFunctionUsageException.class, () -> function.execute(params, context));
    }

    @Test
    public void testRandomSize() {
        List<String> params;
        params = new ArrayList<>();
        params.add("10");
        params.add("UPPERCASE");
        params.add("true");
        params.add("8");

        Set<Integer> sizes = new HashSet<>();

        for (int i = 0; i < 1000; i++) {
            String text = function.execute(params, context);
            sizes.add(text.length());
        }

        Assertions.assertTrue(sizes.contains(8));
        Assertions.assertTrue(sizes.contains(9));
        Assertions.assertTrue(sizes.contains(10));
    }
}
