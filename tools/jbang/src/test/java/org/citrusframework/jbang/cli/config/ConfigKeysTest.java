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

package org.citrusframework.jbang.cli.config;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.citrusframework.jbang.cli.config.ConfigKeys.CITRUS_VERSION;
import static org.citrusframework.jbang.cli.config.ConfigKeys.DSL;
import static org.citrusframework.jbang.cli.config.ConfigKeys.LOGGING_LEVEL;
import static org.citrusframework.jbang.cli.config.ConfigKeys.REPOS;
import static org.citrusframework.jbang.cli.config.ConfigKeys.RUNTIME;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfigKeysTest {

    @Test
    void shouldNormalizeKnownValues() {
        assertEquals("yaml", ConfigKeys.normalize(DSL, "YAML"));
        assertEquals("spring-boot", ConfigKeys.normalize(RUNTIME, "SPRING-BOOT"));
        assertEquals("4.5.0", ConfigKeys.normalize(CITRUS_VERSION, " 4.5.0 "));
        assertEquals("https://a.example/repo,corp:https://b.example/repo",
                ConfigKeys.normalize(REPOS, "https://a.example/repo, corp:https://b.example/repo,,https://a.example/repo"));
    }

    @Test
    void shouldNormalizeAllLoggingLevels() {
        for (String level : List.of("off", "trace", "debug", "info", "warn", "error", "fatal")) {
            assertEquals(level.toUpperCase(), ConfigKeys.normalize(LOGGING_LEVEL, level));
            assertEquals(level.toUpperCase(), ConfigKeys.normalize(LOGGING_LEVEL, level.toUpperCase()));
        }
    }

    @Test
    void shouldSplitAndDeduplicateRepositories() {
        assertEquals(List.of("https://a.example/repo", "corp:https://b.example/repo"),
                ConfigKeys.splitRepos(" https://a.example/repo, corp:https://b.example/repo, , https://a.example/repo "));
    }

    @Test
    void shouldRejectInvalidKnownValuesWithAllowedValues() {
        assertInvalid(DSL, "cobol", "yaml", "xml", "groovy", "java");
        assertInvalid(RUNTIME, "testng", "junit5", "spring-boot", "quarkus");
        assertInvalid(LOGGING_LEVEL, "loud", "off", "trace", "debug", "info", "warn", "error", "fatal");
        assertInvalid(CITRUS_VERSION, "  ", "Maven version");
        assertInvalid(REPOS, " , , ", "comma-separated");

        for (String invalidVersion : List.of("latest", "5.2 .1", "5.2.1;echo hi")) {
            IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                    () -> ConfigKeys.normalize(CITRUS_VERSION, invalidVersion));
            assertTrue(exception.getMessage().contains("Invalid value"),
                    () -> "Expected invalid version error: " + exception.getMessage());
        }
        for (String validVersion : List.of("5.3.0-SNAPSHOT", "4.10.3", "5.0.0-M1")) {
            assertEquals(validVersion, ConfigKeys.normalize(CITRUS_VERSION, " " + validVersion + " "));
        }
    }

    @Test
    void shouldValidateRepositoryEntriesAndAllowEmptyClearValue() {
        assertEquals("", ConfigKeys.normalize(REPOS, ""));

        assertInvalid(REPOS, "corp:", "missing a URL");
        assertInvalid(REPOS, "   ", "comma-separated");

        IllegalArgumentException duplicate = assertThrows(IllegalArgumentException.class,
                () -> ConfigKeys.normalize(REPOS, "corp:https://a.example/repo,corp:https://b.example/repo"));
        assertTrue(duplicate.getMessage().contains("Duplicate repository name 'corp'"), duplicate.getMessage());

        assertEquals(Map.of(
                "custom", "https://a.example/repo",
                "corp", "https://b.example/repo",
                "custom-2", "repo.local:8081/maven"),
                ConfigKeys.parseRepositories(List.of(
                        "https://a.example/repo",
                        "corp:https://b.example/repo",
                        "repo.local:8081/maven")));
    }

    @Test
    void shouldPassThroughUnknownKey() {
        assertFalse(ConfigKeys.isKnown("my.key"));
        assertEquals("value", ConfigKeys.normalize("my.key", "  value "));
        assertTrue(ConfigKeys.isKnown(CITRUS_VERSION));
        assertTrue(ConfigKeys.isKnown(DSL));
        assertTrue(ConfigKeys.isKnown(REPOS));
        assertTrue(ConfigKeys.isKnown(LOGGING_LEVEL));
        assertTrue(ConfigKeys.isKnown(RUNTIME));
    }

    private static void assertInvalid(String key, String value, String... allowedTokens) {
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> ConfigKeys.normalize(key, value));
        for (String token : allowedTokens) {
            assertTrue(exception.getMessage().contains(token),
                    () -> "Expected message to contain '" + token + "': " + exception.getMessage());
        }
    }
}
