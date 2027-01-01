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
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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
    private static final Pattern CITRUS_VERSION_PATTERN = Pattern.compile("[0-9][0-9A-Za-z.+_-]*");
    private static final Pattern REPOSITORY_NAME_PATTERN = Pattern.compile("^([A-Za-z0-9_.-]+):(.*)$");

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
                if (!StringUtils.hasText(trimmed) || !CITRUS_VERSION_PATTERN.matcher(trimmed).matches()) {
                    throw invalidValue(key, value, "Maven version starting with a digit (letters, digits, '.', '+', '_', '-')");
                }
                yield trimmed;
            }
            case DSL -> normalizeOption(key, value, trimmed, DSL_VALUES);
            case LOGGING_LEVEL -> normalizeOption(key, value, trimmed, LOGGING_LEVEL_VALUES).toUpperCase(Locale.ROOT);
            case RUNTIME -> normalizeOption(key, value, trimmed, RUNTIME_VALUES);
            case REPOS -> {
                if (value == null) {
                    throw invalidValue(key, value, "comma-separated non-blank entries");
                }
                if (value.isEmpty()) {
                    yield "";
                }
                List<String> entries = splitRepos(trimmed);
                if (entries.isEmpty()) {
                    throw invalidValue(key, value, "comma-separated non-blank entries");
                }
                try {
                    parseRepositories(entries);
                } catch (IllegalArgumentException e) {
                    throw new IllegalArgumentException(
                            "Invalid value '%s' for configuration key '%s'. %s".formatted(value, key, e.getMessage()), e);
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

    public static Map<String, String> parseRepositories(List<String> repositories) {
        List<RepositoryEntry> entries = new ArrayList<>();
        Set<String> namedEntries = new LinkedHashSet<>();

        if (repositories != null) {
            for (String rawEntry : repositories) {
                if (rawEntry == null) {
                    continue;
                }
                String entry = rawEntry.trim();
                if (entry.isEmpty()) {
                    continue;
                }

                Matcher matcher = REPOSITORY_NAME_PATTERN.matcher(entry);
                if (matcher.matches()) {
                    String candidateName = matcher.group(1);
                    String remainder = matcher.group(2).trim();
                    if (remainder.isEmpty()) {
                        throw new IllegalArgumentException("Invalid repository entry '%s': missing a URL".formatted(entry));
                    }
                    if (looksLikeUrl(remainder)) {
                        if (!namedEntries.add(candidateName)) {
                            throw new IllegalArgumentException("Duplicate repository name '%s'".formatted(candidateName));
                        }
                        entries.add(new RepositoryEntry(candidateName, remainder, true));
                        continue;
                    }
                }

                entries.add(new RepositoryEntry(null, entry, false));
            }
        }

        Map<String, String> parsed = new LinkedHashMap<>();
        int bareIndex = 1;
        for (RepositoryEntry entry : entries) {
            if (entry.named()) {
                parsed.put(entry.name(), entry.url());
            } else {
                String name;
                do {
                    name = bareIndex == 1 ? "custom" : "custom-" + bareIndex;
                    bareIndex++;
                } while (namedEntries.contains(name) || parsed.containsKey(name));
                parsed.put(name, entry.url());
            }
        }
        return parsed;
    }

    private static boolean looksLikeUrl(String value) {
        return value.contains("://") || value.startsWith("file:");
    }

    private record RepositoryEntry(String name, String url, boolean named) {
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
