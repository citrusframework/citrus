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

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.citrusframework.util.StringUtils;

public final class ConfigKeys {

    public static final String CITRUS_VERSION = "citrus-version";
    public static final String DSL = "dsl";
    public static final String REPOS = "repos";
    public static final String LOGGING_LEVEL = "logging-level";
    public static final String RUNTIME = "runtime";

    private static final List<String> DSL_VALUES = List.of("yaml", "xml", "groovy", "java");
    private static final List<String> LOGGING_LEVEL_VALUES = List.of("off", "trace", "debug", "info", "warn", "error", "fatal");
    private static final List<String> RUNTIME_VALUES = List.of("junit5", "spring-boot", "quarkus");
    private static final Set<String> KNOWN_KEYS = Set.of(CITRUS_VERSION, DSL, REPOS, LOGGING_LEVEL, RUNTIME);

    private ConfigKeys() {
        // prevent instantiation of utility class
    }

    public static boolean isKnown(String key) {
        return key != null && KNOWN_KEYS.contains(key);
    }

    public static String normalize(String key, String value) {
        if (!isKnown(key)) {
            return value == null ? null : value.trim();
        }

        String trimmed = value == null ? "" : value.trim();
        return switch (key) {
            case CITRUS_VERSION -> {
                if (!StringUtils.hasText(trimmed)) {
                    throw invalidValue(key, value, "non-blank version string");
                }
                yield trimmed;
            }
            case DSL -> normalizeOption(key, value, trimmed, DSL_VALUES);
            case LOGGING_LEVEL -> normalizeOption(key, value, trimmed, LOGGING_LEVEL_VALUES).toUpperCase(Locale.ROOT);
            case RUNTIME -> normalizeOption(key, value, trimmed, RUNTIME_VALUES);
            case REPOS -> {
                List<String> entries = splitRepos(trimmed);
                if (entries.isEmpty()) {
                    throw invalidValue(key, value, "comma-separated non-blank entries");
                }
                yield String.join(",", entries);
            }
            default -> trimmed;
        };
    }

    public static List<String> splitRepos(String value) {
        if (value == null) {
            return List.of();
        }

        Set<String> entries = new LinkedHashSet<>();
        for (String entry : value.split(",")) {
            String trimmed = entry.trim();
            if (!trimmed.isEmpty()) {
                entries.add(trimmed);
            }
        }
        return new ArrayList<>(entries);
    }

    private static String normalizeOption(String key, String originalValue, String value, List<String> allowedValues) {
        String normalized = value.toLowerCase(Locale.ROOT);
        if (!allowedValues.contains(normalized)) {
            throw invalidValue(key, originalValue, String.join(", ", allowedValues));
        }
        return normalized;
    }

    private static IllegalArgumentException invalidValue(String key, String value, String allowed) {
        return new IllegalArgumentException(
                "Invalid value '%s' for configuration key '%s'. Allowed values: %s".formatted(value, key, allowed));
    }
}
