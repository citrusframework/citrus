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

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.jar.Attributes;
import java.util.jar.JarFile;
import java.util.jar.Manifest;

/**
 * Detects the JBang runtime version, if Citrus is running through JBang.
 */
public final class JBangVersion {

    private JBangVersion() {
    }

    public static String detect() {
        return detect(System.getProperty("jbang.version"), System.getenv());
    }

    static String detect(String property, Map<String, String> environment) {
        if (hasText(property)) {
            return property.trim();
        }

        String environmentVersion = environment.get("JBANG_VERSION");
        if (hasText(environmentVersion)) {
            return environmentVersion.trim();
        }

        String jbangHome = environment.get("JBANG_HOME");
        if (hasText(jbangHome)) {
            String version = readVersion(Path.of(jbangHome, "version.txt"));
            if (version != null) {
                return version;
            }
        }

        String launchCommand = environment.get("JBANG_LAUNCH_CMD");
        if (hasText(launchCommand)) {
            String version = readManifestVersion(resolveJbangJar(Path.of(launchCommand.trim())));
            if (version != null) {
                return version;
            }
        }

        return "unknown";
    }

    private static Path resolveJbangJar(Path launchCommand) {
        Path fileName = launchCommand.getFileName();
        if (fileName != null && fileName.toString().endsWith(".jar")) {
            return launchCommand;
        }
        Path parent = launchCommand.getParent();
        return parent == null ? Path.of("jbang.jar") : parent.resolve("jbang.jar");
    }

    private static String readManifestVersion(Path jarFile) {
        if (!Files.isRegularFile(jarFile)) {
            return null;
        }
        try (JarFile jar = new JarFile(jarFile.toFile())) {
            Manifest manifest = jar.getManifest();
            if (manifest == null) {
                return null;
            }
            Attributes attributes = manifest.getMainAttributes();
            String version = attributes.getValue("JBang-Version");
            if (!hasText(version)) {
                for (Map.Entry<Object, Object> entry : attributes.entrySet()) {
                    if (entry.getKey().toString().equalsIgnoreCase("JBang-Version")) {
                        version = entry.getValue() == null ? null : entry.getValue().toString();
                        break;
                    }
                }
            }
            if (hasText(version)) {
                return version.trim();
            }
        } catch (Exception e) {
            // ignore and continue with fallback
        }
        return null;
    }

    private static String readVersion(Path file) {
        try {
            if (Files.isRegularFile(file)) {
                String value = Files.readString(file).trim();
                if (!value.isEmpty()) {
                    return value;
                }
            }
        } catch (Exception e) {
            // ignore and continue with fallback
        }
        return null;
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
