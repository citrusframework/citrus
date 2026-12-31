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

package org.citrusframework.util;

import org.citrusframework.exceptions.CitrusRuntimeException;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class BooleanExpressionParserTest {

    @Test
    public void testExpressionParser() {
        Assertions.assertTrue(BooleanExpressionParser.evaluate("1 = 1"));
        Assertions.assertFalse(BooleanExpressionParser.evaluate("1 = 2"));
        Assertions.assertTrue(BooleanExpressionParser.evaluate("1 lt 2"));
        Assertions.assertFalse(BooleanExpressionParser.evaluate("2 lt 1"));
        Assertions.assertTrue(BooleanExpressionParser.evaluate("2 gt 1"));
        Assertions.assertFalse(BooleanExpressionParser.evaluate("1 gt 2"));
        Assertions.assertTrue(BooleanExpressionParser.evaluate("2 lt= 2"));
        Assertions.assertTrue(BooleanExpressionParser.evaluate("2 gt= 2"));
        Assertions.assertFalse(BooleanExpressionParser.evaluate("2 lt= 1"));
        Assertions.assertFalse(BooleanExpressionParser.evaluate("2 gt= 3"));
        Assertions.assertTrue(BooleanExpressionParser.evaluate("(1 = 1)"));
        Assertions.assertTrue(BooleanExpressionParser.evaluate("(1 = 1) and (2 = 2)"));
        Assertions.assertTrue(BooleanExpressionParser.evaluate("(1 lt= 1) and (2 gt= 2)"));
        Assertions.assertTrue(BooleanExpressionParser.evaluate("(1 gt 2) or (2 = 2)"));
        Assertions.assertTrue(BooleanExpressionParser.evaluate("((1 = 5) and (2 = 6)) or (2 gt 1)"));
        Assertions.assertFalse(BooleanExpressionParser.evaluate("(1 = 2)"));
        Assertions.assertFalse(BooleanExpressionParser.evaluate("(1 = 1) and (2 = 3)"));
        Assertions.assertFalse(BooleanExpressionParser.evaluate("(1 lt 1) and (2 gt 2)"));
        Assertions.assertFalse(BooleanExpressionParser.evaluate("(1 gt 2) or (2 = 3)"));
        Assertions.assertFalse(BooleanExpressionParser.evaluate("((1 = 5) and (2 = 6)) or (2 lt 1)"));
    }

    @Test
    public void testExpressionParserWithStringValues() {
        Assertions.assertTrue(BooleanExpressionParser.evaluate("true"));
        Assertions.assertTrue(BooleanExpressionParser.evaluate("true = true"));
        Assertions.assertTrue(BooleanExpressionParser.evaluate("false = false"));
        Assertions.assertFalse(BooleanExpressionParser.evaluate("false"));
        Assertions.assertFalse(BooleanExpressionParser.evaluate("true = false"));
        Assertions.assertFalse(BooleanExpressionParser.evaluate("false = true"));
        Assertions.assertTrue(BooleanExpressionParser.evaluate("( false = false ) and ( true = true )"));
        Assertions.assertFalse(BooleanExpressionParser.evaluate("( false = false ) and ( true = false )"));
        Assertions.assertTrue(BooleanExpressionParser.evaluate("(false = false) and (true = true)"));
        Assertions.assertFalse(BooleanExpressionParser.evaluate("(false = false) and (true = false)"));
        Assertions.assertTrue(BooleanExpressionParser.evaluate("(   false = false) and (true = true    )"));
        Assertions.assertFalse(BooleanExpressionParser.evaluate("(false = false    ) and     (    true = false)"));
        Assertions.assertTrue(BooleanExpressionParser.evaluate("( true = false ) or ( false = false )"));
        Assertions.assertTrue(BooleanExpressionParser.evaluate("(false = false) or (true = true)"));
        Assertions.assertTrue(BooleanExpressionParser.evaluate("(false = false) or (true = false)"));
        Assertions.assertTrue(BooleanExpressionParser.evaluate("(false = false    ) or (    true = false)"));
    }

    @Test
    public void testExpressionParserWithBooleanLiteralsAsLogicalOperands() {
        Assertions.assertTrue(BooleanExpressionParser.evaluate("true and true"));
        Assertions.assertFalse(BooleanExpressionParser.evaluate("true and false"));
        Assertions.assertFalse(BooleanExpressionParser.evaluate("false and true"));
        Assertions.assertTrue(BooleanExpressionParser.evaluate("true or false"));
        Assertions.assertTrue(BooleanExpressionParser.evaluate("false or true"));
        Assertions.assertFalse(BooleanExpressionParser.evaluate("false or false"));
        Assertions.assertTrue(BooleanExpressionParser.evaluate("(1 = 1) and true"));
        Assertions.assertTrue(BooleanExpressionParser.evaluate("true and (1 = 1)"));
        Assertions.assertFalse(BooleanExpressionParser.evaluate("(1 = 1) and false"));
        Assertions.assertTrue(BooleanExpressionParser.evaluate("(1 = 2) or true"));
        Assertions.assertFalse(BooleanExpressionParser.evaluate("(1 = 2) or false"));
    }

    @Test
    public void testExpressionParserWithDoubleEquals() {
        Assertions.assertTrue(BooleanExpressionParser.evaluate("1 == 1"));
        Assertions.assertFalse(BooleanExpressionParser.evaluate("1 == 2"));
        Assertions.assertTrue(BooleanExpressionParser.evaluate("(1 == 1) and (2 == 2)"));
        Assertions.assertTrue(BooleanExpressionParser.evaluate("true == true"));
        Assertions.assertFalse(BooleanExpressionParser.evaluate("true == false"));
    }

    @Test
    public void testExpressionParserWithNotEquals() {
        Assertions.assertTrue(BooleanExpressionParser.evaluate("1 != 2"));
        Assertions.assertFalse(BooleanExpressionParser.evaluate("1 != 1"));
        Assertions.assertTrue(BooleanExpressionParser.evaluate("(1 != 2) and (3 != 4)"));
        Assertions.assertFalse(BooleanExpressionParser.evaluate("(1 != 1) or (2 != 2)"));
    }

    @Test
    public void testExpressionParserWithNegativeNumbers() {
        Assertions.assertTrue(BooleanExpressionParser.evaluate("-1 lt 0"));
        Assertions.assertTrue(BooleanExpressionParser.evaluate("0 gt -1"));
        Assertions.assertTrue(BooleanExpressionParser.evaluate("0>-1"));
        Assertions.assertTrue(BooleanExpressionParser.evaluate("-10 = -10"));
        Assertions.assertFalse(BooleanExpressionParser.evaluate("-1 = 1"));
        Assertions.assertTrue(BooleanExpressionParser.evaluate("(-2 lt= -1) and (1 != -1)"));
        Assertions.assertThrows(CitrusRuntimeException.class, () -> BooleanExpressionParser.evaluate("5-3 = 2"));
    }

    @Test
    public void testExpressionParserWithUnknownOperator() {
        try {
            BooleanExpressionParser.evaluate("wahr");
        } catch(final CitrusRuntimeException e) {
            Assertions.assertTrue(e.getLocalizedMessage().startsWith("Unknown operator 'wahr'"));
            Assertions.assertTrue(e.getLocalizedMessage().contains("use one of:"));
            return;
        }

        Assertions.fail("Missing " + CitrusRuntimeException.class + " because of unknown operator");
    }

    @Test
    public void testExpressionParserWithBrokenExpression() {
        try {
            BooleanExpressionParser.evaluate("1 = ");
        } catch(final CitrusRuntimeException e) {
            Assertions.assertEquals("Unable to parse boolean expression '1 = '. Maybe expression is incomplete!", e.getLocalizedMessage());
            return;
        }

        Assertions.fail("Missing " + CitrusRuntimeException.class + " because of broken expression");
    }
}
