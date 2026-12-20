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

/**
 * Detects the JBang runtime version, if Citrus is running through JBang.
 */
public final class JBangVersion {

    private JBangVersion() {
    }

    public static String detect() {
        String property = System.getProperty("jbang.version");
        if (hasText(property)) {
            return property.trim();
        }

        String environment = System.getenv("JBANG_VERSION");
        if (hasText(environment)) {
            return environment.trim();
        }

        String jbangHome = System.getenv("JBANG_HOME");
        if (hasText(jbangHome)) {
            String version = readVersion(Path.of(jbangHome, "version.txt"));
            if (version != null) {
                return version;
            }
        }

        String version = readVersion(Path.of(System.getProperty("user.home", "."), ".jbang", "cache", "version.txt"));
        if (version != null) {
            return version;
        }

        return "unknown";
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
