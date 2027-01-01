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

package org.citrusframework.base.report;

import java.io.InputStream;
import java.io.Reader;
import java.net.URI;
import java.net.URL;
import java.time.temporal.TemporalAccessor;
import java.time.temporal.TemporalAmount;
import java.util.Date;
import java.util.UUID;

import javax.xml.transform.Source;

import org.citrusframework.context.TestContext;
import org.citrusframework.spi.Resource;

/**
 * Text of a test variable in the flow report.
 */
final class VariableText {

    private VariableText() {
        // prevent instantiation
    }

    /**
     * Gets the text of a simple value. Any other object has no text, because most of them are internal, such as processes
     * and parsed documents, and their string representation can hold anything.
     * @return the text, or null when the report leaves out the value
     */
    static String of(Object value) {
        boolean simple = value instanceof CharSequence
                || value instanceof Number
                || value instanceof Boolean
                || value instanceof Character
                || value instanceof Enum<?>
                || value instanceof UUID
                || value instanceof Date
                || value instanceof TemporalAccessor
                || value instanceof TemporalAmount
                || value instanceof URI
                || value instanceof URL;
        return simple ? value.toString() : null;
    }

    /**
     * Gets the text that a secret has when a test uses the variable in an expression. The report does not show it, but has
     * to find it in later steps.
     * @return the text, or null when the value has none or can be read only once
     */
    static String ofSecret(Object value, TestContext context) {
        try {
            String text = of(value);
            if (text != null || value instanceof InputStream || value instanceof Reader || value instanceof Source
                    || value instanceof Resource) {
                return text;
            }
            return context.getTypeConverter().convertIfNecessary(value, String.class);
        } catch (RuntimeException | StackOverflowError e) {
            TestActionDetails.logFailure(e);
            return null;
        }
    }
}
