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

package org.citrusframework.jbang.cli.version;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Local cache for the Maven Central version list response with a configurable time-to-live.
 */
public class VersionCache {

    public static final String DEFAULT_FILE_NAME = "version-list.json";
    public static final Duration DEFAULT_TTL = Duration.ofHours(24);

    private static final Pattern DURATION_PATTERN = Pattern.compile("^\\s*(\\d+)\\s*(ms|s|m|h|d)?\\s*$", Pattern.CASE_INSENSITIVE);

    private final Path file;
    private final Duration ttl;

    public VersionCache(Path file, Duration ttl) {
        this.file = file;
        this.ttl = ttl == null ? DEFAULT_TTL : ttl;
    }

    public static Path defaultCacheFile() {
        return Path.of(System.getProperty("user.home"), ".citrus-jbang", DEFAULT_FILE_NAME);
    }

    public static Duration parseTtl(String value) {
        if (value == null || value.isBlank()) {
            return DEFAULT_TTL;
        }

        String trimmed = value.trim();
        if (trimmed.startsWith("P") || trimmed.startsWith("p")) {
            try {
                return Duration.parse(trimmed.toUpperCase());
            } catch (Exception e) {
                throw new IllegalArgumentException("Invalid cache TTL '" + value + "'", e);
            }
        }

        Matcher matcher = DURATION_PATTERN.matcher(trimmed);
        if (!matcher.matches()) {
            throw new IllegalArgumentException("Invalid cache TTL '" + value + "'. Use a duration such as 24h, 30m or PT24H");
        }

        long amount = Long.parseLong(matcher.group(1));
        String unit = matcher.group(2);
        if (unit == null) {
            return Duration.ofHours(amount);
        }
        return switch (unit.toLowerCase()) {
            case "ms" -> Duration.ofMillis(amount);
            case "s" -> Duration.ofSeconds(amount);
            case "m" -> Duration.ofMinutes(amount);
            case "h" -> Duration.ofHours(amount);
            case "d" -> Duration.ofDays(amount);
            default -> throw new IllegalArgumentException("Invalid cache TTL '" + value + "'");
        };
    }

    public Path getFile() {
        return file;
    }

    public Duration getTtl() {
        return ttl;
    }

    public boolean isFresh() {
        if (!ttl.isPositive() || !Files.isRegularFile(file)) {
            return false;
        }
        try {
            long age = System.currentTimeMillis() - Files.getLastModifiedTime(file).toMillis();
            return age <= ttl.toMillis();
        } catch (IOException e) {
            return false;
        }
    }

    public Optional<String> readIfFresh() {
        if (!isFresh()) {
            return Optional.empty();
        }
        try {
            return Optional.of(Files.readString(file, StandardCharsets.UTF_8));
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    public Optional<String> read() throws IOException {
        if (!Files.isRegularFile(file)) {
            return Optional.empty();
        }
        return Optional.of(Files.readString(file, StandardCharsets.UTF_8));
    }

    public void write(String content) throws IOException {
        Path parent = file.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }

        Path temp = Files.createTempFile(parent, DEFAULT_FILE_NAME, ".tmp");
        try {
            Files.writeString(temp, content, StandardCharsets.UTF_8);
            try {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
