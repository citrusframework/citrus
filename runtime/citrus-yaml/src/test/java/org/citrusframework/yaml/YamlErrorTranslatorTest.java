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

package org.citrusframework.yaml;

import org.citrusframework.exceptions.CitrusRuntimeException;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.error.YAMLException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class YamlErrorTranslatorTest {

    private final Yaml yaml = new Yaml(new CitrusYamlConstructor(YamlTestCase.class, new LoaderOptions()));

    @Test
    void shouldTranslateUnknownKey() {
        YAMLException cause = assertThrows(YAMLException.class, () -> yaml.load("unknownKey: foo"));

        CitrusRuntimeException exception = YamlErrorTranslator.translate(cause);

        assertTrue(exception.getMessage().matches("(?s)line 1, column \\d+: unknown key 'unknownKey' in 'YamlTestCase'.*"),
                exception.getMessage());
        assertTrue(exception.getMessage().matches("(?s).*expected one of: [a-zA-Z].*"), exception.getMessage());
        assertTrue(exception.getMessage().contains("author"), exception.getMessage());
        assertTrue(exception.getMessage().lines().count() <= 5, exception.getMessage());
    }

    @Test
    void shouldTranslateUnknownKeyDeepInBean() {
        YAMLException cause = assertThrows(YAMLException.class, () -> yaml.load("""
                actions:
                  - echo:
                      mesage: hello
                """));

        CitrusRuntimeException exception = YamlErrorTranslator.translate(cause);

        assertTrue(exception.getMessage().matches("(?s)line 3, column \\d+: unknown key 'mesage' in 'Echo'.*"),
                exception.getMessage());
        assertTrue(exception.getMessage().contains("expected one of: description, message"), exception.getMessage());
    }

    @Test
    void shouldTranslateNameValueShapeError() {
        YAMLException cause = assertThrows(YAMLException.class, () -> yaml.load("""
                variables:
                  greeting:
                    value: hello
                """));

        CitrusRuntimeException exception = YamlErrorTranslator.translate(cause);

        assertTrue(exception.getMessage().contains("cannot create property 'variables'"), exception.getMessage());
        assertTrue(exception.getMessage().contains("expected a list of name/value entries or a map of name: value"),
                exception.getMessage());
        assertTrue(exception.getMessage().lines().count() <= 5, exception.getMessage());
    }

    @Test
    void shouldFallBackForUnmarkedException() {
        CitrusRuntimeException exception = YamlErrorTranslator.translate(new YAMLException("boom"));

        assertTrue(exception.getMessage().lines().count() <= 5, exception.getMessage());
        assertTrue(!exception.getMessage().isBlank());
    }

    @Test
    void shouldKeepOriginalCause() {
        YAMLException cause = assertThrows(YAMLException.class, () -> yaml.load("unknownKey: foo"));

        CitrusRuntimeException exception = YamlErrorTranslator.translate(cause);

        assertEquals(cause, exception.getCause());
    }
}
