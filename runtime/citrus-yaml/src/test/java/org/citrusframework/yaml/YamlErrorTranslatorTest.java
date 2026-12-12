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

import java.util.List;

import org.citrusframework.exceptions.CitrusRuntimeException;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.error.Mark;
import org.yaml.snakeyaml.error.MarkedYAMLException;
import org.yaml.snakeyaml.error.YAMLException;
import org.yaml.snakeyaml.introspector.Property;
import org.yaml.snakeyaml.introspector.PropertyUtils;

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
    void shouldTranslateNameValueShapeErrorForKebabCaseKey() {
        CitrusYamlConstructor constructor = new CitrusYamlConstructor(KebabBean.class, new LoaderOptions());
        constructor.setPropertyUtils(new DashToCamelCasePropertyUtils());
        YAMLException cause = assertThrows(YAMLException.class,
                () -> new Yaml(constructor).load("""
                        system-properties:
                          greeting:
                            value: hello
                        """));

        CitrusRuntimeException exception = YamlErrorTranslator.translate(cause);

        assertTrue(exception.getMessage().contains("cannot create property 'system-properties'"), exception.getMessage());
        assertTrue(exception.getMessage().contains("expected a list of name/value entries or a map of name: value"),
                exception.getMessage());
        assertTrue(exception.getMessage().lines().count() <= 5, exception.getMessage());
    }

    @Test
    void shouldListInterfaceSettersAsExpectedKeys() {
        Yaml beanYaml = new Yaml(new CitrusYamlConstructor(DefaultBean.class, new LoaderOptions()));
        YAMLException cause = assertThrows(YAMLException.class, () -> beanYaml.load("unknownKey: foo"));

        CitrusRuntimeException exception = YamlErrorTranslator.translate(cause);

        assertTrue(exception.getMessage().contains("expected one of: mode"), exception.getMessage());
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

    @Test
    void shouldKeepGenericFallbackShortForMultiLineProblem() {
        Mark mark = new Mark("source", 0, 6, 0, "data".toCharArray(), 0);
        MarkedYAMLException multiLine = new TestMarkedException(
                "first problem line\nsecond line\nthird\nfourth\nfifth\nsixth\nseventh", mark);

        CitrusRuntimeException exception = YamlErrorTranslator.translate(multiLine);

        assertTrue(exception.getMessage().contains("first problem line"), exception.getMessage());
        assertTrue(exception.getMessage().lines().count() <= 5, exception.getMessage());
    }

    @Test
    void shouldNotRenderNullProblemInGenericFallback() {
        Mark mark = new Mark("source", 0, 0, 0, "data".toCharArray(), 0);
        MarkedYAMLException nullProblem = new TestMarkedException(null, mark);

        CitrusRuntimeException exception = YamlErrorTranslator.translate(nullProblem);

        assertTrue(!exception.getMessage().isBlank(), exception.getMessage());
        assertTrue(!exception.getMessage().contains("null"), exception.getMessage());
        assertTrue(exception.getMessage().lines().count() <= 5, exception.getMessage());
    }

    @Test
    void shouldReportSetterErrorMessage() {
        Yaml beanYaml = new Yaml(new CitrusYamlConstructor(RejectingBean.class, new LoaderOptions()));
        YAMLException cause = assertThrows(YAMLException.class, () -> beanYaml.load("""
                mode: fast
                """));

        CitrusRuntimeException exception = YamlErrorTranslator.translate(cause);

        assertTrue(exception.getMessage().matches("line 1, column \\d+: mode 'fast' is not supported - use slow"),
                exception.getMessage());
    }

    @Test
    void shouldReportSetterErrorMessageOverItsCause() {
        Yaml beanYaml = new Yaml(new CitrusYamlConstructor(RejectingBean.class, new LoaderOptions()));
        YAMLException cause = assertThrows(YAMLException.class, () -> beanYaml.load("""
                mode: broken
                """));

        CitrusRuntimeException exception = YamlErrorTranslator.translate(cause);

        assertTrue(exception.getMessage().matches("line 1, column \\d+: mode 'broken' failed to load"),
                exception.getMessage());
    }

    /**
     * A bean reached through a kebab-case YAML key, like the Camel CLI 'system-properties' key,
     * with the dash-to-camelCase property lookup the loaders install.
     */
    public static class KebabBean {

        private List<KebabEntry> systemProperties;

        public void setSystemProperties(List<KebabEntry> systemProperties) {
            this.systemProperties = systemProperties;
        }
    }

    public static class KebabEntry {

        private String name;
        private String value;

        public void setName(String name) {
            this.name = name;
        }

        public void setValue(String value) {
            this.value = value;
        }
    }

    /** A bean whose only setter lives on an interface default method. */
    public interface ConfigBean {

        default void setMode(String mode) {
            // setter exists only on the interface
        }
    }

    public static class DefaultBean implements ConfigBean {
    }

    /** A bean whose setter rejects the value with a Citrus error. */
    public static class RejectingBean {

        public void setMode(String mode) {
            if ("fast".equals(mode)) {
                throw new CitrusRuntimeException("mode '%s' is not supported - use slow".formatted(mode));
            }

            throw new CitrusRuntimeException("mode '%s' failed to load".formatted(mode),
                    new IllegalStateException("inner detail"));
        }
    }

    /** Mirrors the dash-to-camelCase property lookup the YAML loaders install. */
    private static final class DashToCamelCasePropertyUtils extends PropertyUtils {

        @Override
        public Property getProperty(Class<?> type, String name) {
            return super.getProperty(type, camelCase(name));
        }
    }

    private static String camelCase(String name) {
        if (name.indexOf('-') < 0) {
            return name;
        }

        StringBuilder result = new StringBuilder();
        for (String part : name.split("-")) {
            if (result.isEmpty()) {
                result.append(part);
            } else {
                result.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
            }
        }
        return result.toString();
    }

    private static final class TestMarkedException extends MarkedYAMLException {

        private TestMarkedException(String problem, Mark problemMark) {
            super(null, null, problem, problemMark);
        }
    }
}
