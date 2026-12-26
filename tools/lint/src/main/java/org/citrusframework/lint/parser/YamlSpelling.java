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

package org.citrusframework.lint.parser;

import java.util.Locale;
import java.util.regex.Pattern;

/** Shared YAML spellings for schema validation and the common model. */
public final class YamlSpelling {
    private static final Pattern DASHED = Pattern.compile("[a-z][a-z0-9]*(?:-[a-z][a-z0-9]*)++");
    private static final Pattern CAMEL = Pattern.compile("[a-z][a-zA-Z0-9]*");
    private static final Pattern WORD = Pattern.compile("-([a-z])");
    private static final Pattern CAPITAL = Pattern.compile("[A-Z]");

    private YamlSpelling() {
    }

    public static boolean booleanValue(String value) {
        return "true".equalsIgnoreCase(value) || "yes".equalsIgnoreCase(value) || "on".equalsIgnoreCase(value);
    }

    public static String property(String key) {
        return DASHED.matcher(key).matches()
                ? WORD.matcher(key).replaceAll(match -> match.group(1).toUpperCase(Locale.ROOT)) : key;
    }

    static String modelKey(String key) {
        String property = property(key);
        return CAMEL.matcher(property).matches()
                ? CAPITAL.matcher(property).replaceAll(match -> "-" + match.group().toLowerCase(Locale.ROOT)) : key;
    }
}
