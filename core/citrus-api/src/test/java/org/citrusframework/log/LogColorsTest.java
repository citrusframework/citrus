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

package org.citrusframework.log;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

@Isolated("Resolves the JVM-wide log color mode")
public class LogColorsTest {

    @ParameterizedTest
    @CsvSource(value = {
        "xterm-256color | false |     | true",
        "xterm-256color | true  |     | true",
        "NULL           | true  |     | true",
        "dumb           | false |     | false",
        "dumb           | true  |     | true",
        "NULL           | false |     | false",
        "xterm-256color | true  | 1   | false",
        "xterm-256color | false | 1   | false"
}, delimiterString = "|", nullValues = "NULL")
    void detectsColorFromTerminalConsoleAndNoColor(String term, boolean consolePresent, String noColor, boolean expected) {
        assertThat(LogColors.detectTerminalColor(term, consolePresent, noColor)).isEqualTo(expected);
    }

    @Test
    void emptyNoColorIsIgnored() {
        assertThat(LogColors.detectTerminalColor("xterm", false, "")).isTrue();
    }

    @Test
    void whitespaceOnlyNoColorCountsAsSet() {
        assertThat(LogColors.detectTerminalColor("xterm", true, " ")).isFalse();
    }

    @Test
    void explicitModesOverrideTerminalDetection() {
        String previous = System.getProperty(CitrusLogSettings.LOG_COLOR_PROPERTY);
        try {
            System.setProperty(CitrusLogSettings.LOG_COLOR_PROPERTY, "always");
            LogColors.resetColorsEnabled();
            assertThat(LogColors.isColorEnabled()).isTrue();

            System.setProperty(CitrusLogSettings.LOG_COLOR_PROPERTY, "never");
            LogColors.resetColorsEnabled();
            assertThat(LogColors.isColorEnabled()).isFalse();
        } finally {
            if (previous == null) {
                System.clearProperty(CitrusLogSettings.LOG_COLOR_PROPERTY);
            } else {
                System.setProperty(CitrusLogSettings.LOG_COLOR_PROPERTY, previous);
            }
            LogColors.resetColorsEnabled();
        }
    }
}
