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

import org.citrusframework.CitrusSettings;
import org.citrusframework.base.UnitTestSupport;
import org.citrusframework.exceptions.ValidationException;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static java.util.Collections.singletonList;

public class DatePatternValidationMatcherTest extends UnitTestSupport {

	private DatePatternValidationMatcher matcher = new DatePatternValidationMatcher();

    @Test
    public void testValidateSuccess() {
    	matcher.validate("field", "2011-10-10", singletonList("yyyy-MM-dd"), context);
        matcher.validate("field", "10.10.2011", singletonList("dd.MM.yyyy"), context);
        matcher.validate("field", "2011-01-01T01:02:03", singletonList("yyyy-MM-dd'T'HH:mm:ss"), context);
    }

    @Test
    public void testValidateError() {
    	assertException("field", "201110-10", singletonList("yy-MM-dd"));
        assertException("field", "2011-02-30", singletonList("yyyy-MM-dd"));
        assertException("field", "2011-13-01", singletonList("yyyy-MM-dd"));
        assertException("field", "2011-10-10garbage", singletonList("yyyy-MM-dd"));
    }

    @Test
    public void testValidateNullValue() {
        ValidationException e = Assertions.assertThrows(ValidationException.class,
                () -> matcher.validate("field", null, singletonList("yyyy-MM-dd"), context));
        Assertions.assertTrue(e.getMessage().contains("field"));
        Assertions.assertTrue(e.getMessage().contains("yyyy-MM-dd"));
    }

    @Test
    public void testValidateLenientParameter() {
        // Lenient parsing rolls February 30 over into March (legacy behavior)
        matcher.validate("field", "2011-02-30", Arrays.asList("yyyy-MM-dd", "true"), context);
        assertException("field", "2011-02-30", Arrays.asList("yyyy-MM-dd", "false"));
    }

    @Test
    public void testValidateGlobalLenientProperty() {
        System.setProperty(CitrusSettings.VALIDATION_MATCHER_DATE_LENIENT_PROPERTY, "true");
        try {
            matcher.validate("field", "2011-02-30", singletonList("yyyy-MM-dd"), context);
            // Per-matcher parameter overrides the global setting
            assertException("field", "2011-02-30", Arrays.asList("yyyy-MM-dd", "false"));
        } finally {
            System.clearProperty(CitrusSettings.VALIDATION_MATCHER_DATE_LENIENT_PROPERTY);
        }
    }

    private void assertException(String fieldName, String value, List<String> control) {
    	try {
    		matcher.validate(fieldName, value, control, context);
    		Assertions.fail("Expected exception not thrown!");
    	} catch (ValidationException e) {
			Assertions.assertTrue(e.getMessage().contains(fieldName));
			Assertions.assertTrue(e.getMessage().contains(value));
			Assertions.assertTrue(e.getMessage().contains(control.get(0)));
		}
    }
}
