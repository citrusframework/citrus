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

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Optional;
import java.util.Properties;

import org.citrusframework.util.StringUtils;

public class ConfigStore {

    private static final String GLOBAL_DIRECTORY = ".citrus-jbang";
    private static final String CONFIG_FILE_NAME = "citrus-cli.properties";
    private static final String HEADER_COMMENT = "Citrus JBang CLI configuration";

    private final Path globalFile;
    private final Path localFile;

    public ConfigStore(Path globalFile, Path localFile) {
        this.globalFile = globalFile;
        this.localFile = localFile;
    }

    public static ConfigStore defaultStore() {
        Path global = Paths.get(System.getProperty("user.home"), GLOBAL_DIRECTORY, CONFIG_FILE_NAME);
        Path local = Paths.get(CONFIG_FILE_NAME).toAbsolutePath().normalize();
        return new ConfigStore(global, local);
    }

    public Path file(ConfigScope scope) {
        return switch (scope) {
            case GLOBAL -> globalFile;
            case LOCAL -> localFile;
        };
    }

    public Properties load(ConfigScope scope) {
        Path file = file(scope);
        Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            properties.load(reader);
        } catch (NoSuchFileException e) {
            return new Properties();
        } catch (IOException | IllegalArgumentException e) {
            throw new ConfigException("Failed to read configuration file " + file + ": " + e.getMessage(), e);
        }
        return properties;
    }

    public Properties loadEffective() {
        Properties properties = new Properties();
        properties.putAll(load(ConfigScope.GLOBAL));
        properties.putAll(load(ConfigScope.LOCAL));
        return properties;
    }

    public Optional<ConfigEntry> lookup(String key) {
        Properties local = load(ConfigScope.LOCAL);
        String localValue = local.getProperty(key);
        if (localValue != null) {
            return Optional.of(new ConfigEntry(key, localValue, ConfigScope.LOCAL, localFile));
        }

        Properties global = load(ConfigScope.GLOBAL);
        String globalValue = global.getProperty(key);
        if (globalValue != null) {
            return Optional.of(new ConfigEntry(key, globalValue, ConfigScope.GLOBAL, globalFile));
        }

        return Optional.empty();
    }

    public void store(ConfigScope scope, Properties properties) {
        Path file = file(scope);
        Path tempFile = null;
        try {
            Path directory = file.toAbsolutePath().getParent();
            if (directory != null) {
                Files.createDirectories(directory);
            } else {
                directory = Paths.get(".").toAbsolutePath();
            }

            tempFile = Files.createTempFile(directory, file.getFileName().toString(), ".tmp");
            try (Writer writer = Files.newBufferedWriter(tempFile, StandardCharsets.UTF_8)) {
                properties.store(writer, HEADER_COMMENT);
            }

            try {
                Files.move(tempFile, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tempFile, file, StandardCopyOption.REPLACE_EXISTING);
            }
            tempFile = null;
        } catch (IOException e) {
            throw new ConfigException("Failed to write configuration file " + file + ": " + e.getMessage(), e);
        } finally {
            if (tempFile != null) {
                try {
                    Files.deleteIfExists(tempFile);
                } catch (IOException ignored) {
                    // best effort cleanup of temporary file
                }
            }
        }
    }

    public String resolve(String key, String explicitValue, String defaultValue) {
        if (StringUtils.hasText(explicitValue)) {
            return explicitValue.trim();
        }

        Optional<ConfigEntry> entry = lookup(key);
        if (entry.isPresent()) {
            try {
                return ConfigKeys.normalize(key, entry.get().value());
            } catch (IllegalArgumentException e) {
                throw new ConfigException("Invalid value '%s' for configuration key '%s' in %s: %s".formatted(
                        entry.get().value(), key, entry.get().file(), e.getMessage()), e);
            }
        }

        return defaultValue;
    }
}
