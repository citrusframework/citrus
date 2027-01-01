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

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.StringReader;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermission;
import java.util.List;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

import org.citrusframework.util.StringUtils;

public class ConfigStore {

    private static final String GLOBAL_DIRECTORY = ".citrus-jbang";
    private static final String CONFIG_FILE_NAME = "citrus-cli.properties";
    private static final String HEADER_COMMENT = "Citrus JBang CLI configuration";
    private static final ConcurrentHashMap<Path, Object> UPDATE_LOCKS = new ConcurrentHashMap<>();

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
        try {
            byte[] bytes = Files.readAllBytes(file);
            Properties properties = new Properties();
            properties.load(new StringReader(decode(bytes)));
            return properties;
        } catch (NoSuchFileException e) {
            return new Properties();
        } catch (IOException | IllegalArgumentException e) {
            throw new ConfigException("Failed to read configuration file " + file + ": " + e.getMessage(), e);
        }
    }

    private static String decode(byte[] bytes) {
        int offset = 0;
        if (bytes.length >= 3
                && (bytes[0] & 0xFF) == 0xEF
                && (bytes[1] & 0xFF) == 0xBB
                && (bytes[2] & 0xFF) == 0xBF) {
            offset = 3;
        }
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes, offset, bytes.length - offset))
                    .toString();
        } catch (CharacterCodingException e) {
            return new String(bytes, offset, bytes.length - offset, StandardCharsets.ISO_8859_1);
        }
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
            Path target = Files.exists(file) ? file.toRealPath() : file;
            Path directory = target.toAbsolutePath().getParent();
            if (directory != null) {
                Files.createDirectories(directory);
            } else {
                directory = Paths.get(".").toAbsolutePath();
            }

            Set<PosixFilePermission> permissions = null;
            if (Files.exists(target)) {
                try {
                    permissions = Files.getPosixFilePermissions(target);
                } catch (UnsupportedOperationException ignored) {
                    // non-POSIX file system
                }
            }

            tempFile = Files.createTempFile(directory, target.getFileName().toString(), ".tmp");
            writeProperties(tempFile, properties);
            if (permissions != null) {
                try {
                    Files.setPosixFilePermissions(tempFile, permissions);
                } catch (UnsupportedOperationException ignored) {
                    // non-POSIX file system
                }
            }

            try {
                Files.move(tempFile, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tempFile, target, StandardCopyOption.REPLACE_EXISTING);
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

    public void update(ConfigScope scope, Consumer<Properties> updater) {
        Path file = file(scope);
        Path lockFile = file.resolveSibling(file.getFileName().toString() + ".lock").toAbsolutePath().normalize();
        Object updateLock = UPDATE_LOCKS.computeIfAbsent(lockFile, key -> new Object());
        synchronized (updateLock) {
            try {
                Path directory = lockFile.getParent();
                if (directory != null) {
                    Files.createDirectories(directory);
                }
                try (FileChannel channel = FileChannel.open(lockFile, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                     FileLock ignored = channel.lock()) {
                    Properties properties = load(scope);
                    updater.accept(properties);
                    store(scope, properties);
                }
            } catch (IOException e) {
                throw new ConfigException("Failed to update configuration file " + file + ": " + e.getMessage(), e);
            }
        }
    }

    private static void writeProperties(Path file, Properties properties) throws IOException {
        List<String> keys = properties.stringPropertyNames().stream().sorted().toList();
        try (BufferedWriter writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            writer.write("# " + HEADER_COMMENT);
            writer.newLine();
            for (String key : keys) {
                writer.write(escapeKey(key));
                writer.write('=');
                writer.write(escapeValue(properties.getProperty(key)));
                writer.newLine();
            }
        }
    }

    private static String escapeKey(String key) {
        StringBuilder escaped = new StringBuilder();
        for (int i = 0; i < key.length(); i++) {
            char c = key.charAt(i);
            switch (c) {
                case '\\' -> escaped.append("\\\\");
                case '=' -> escaped.append("\\=");
                case ':' -> escaped.append("\\:");
                case '#' -> escaped.append("\\#");
                case '!' -> escaped.append("\\!");
                case ' ' -> escaped.append("\\ ");
                case '\t' -> escaped.append("\\t");
                case '\n' -> escaped.append("\\n");
                case '\r' -> escaped.append("\\r");
                case '\f' -> escaped.append("\\f");
                default -> appendEscapedChar(escaped, c);
            }
        }
        return escaped.toString();
    }

    private static String escapeValue(String value) {
        if (value == null) {
            return "";
        }
        StringBuilder escaped = new StringBuilder();
        boolean leading = true;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (leading && (c == ' ' || c == '\t' || c == '\f')) {
                switch (c) {
                    case ' ' -> escaped.append("\\ ");
                    case '\t' -> escaped.append("\\t");
                    default -> escaped.append("\\f");
                }
                continue;
            }
            leading = false;
            switch (c) {
                case '\\' -> escaped.append("\\\\");
                case '\n' -> escaped.append("\\n");
                case '\r' -> escaped.append("\\r");
                case '\t' -> escaped.append("\\t");
                case '\f' -> escaped.append("\\f");
                default -> appendEscapedChar(escaped, c);
            }
        }
        return escaped.toString();
    }

    private static void appendEscapedChar(StringBuilder escaped, char c) {
        if (c < 0x20 || c == 0x7F) {
            escaped.append("\\u%04x".formatted((int) c));
        } else {
            escaped.append(c);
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
