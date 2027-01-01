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

package org.citrusframework.camel.actions;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.citrusframework.context.TestContext;
import org.citrusframework.util.FileUtils;

/**
 * Derives, resolves and matches Camel integration names used by the Camel CLI actions.
 */
final class CamelIntegrationName {

    private static final String CAMEL_SUFFIX = ".camel";
    private static final Set<String> CAMEL_EXTENSIONS = Set.of("yaml", "yml", "xml", "java", "groovy", "kts", "json");

    record Match(String name, Long pid) {
    }

    private CamelIntegrationName() {
    }

    /**
     * Derives the default integration name from a file name, removing compound Camel suffixes
     * such as {@code .camel.yaml} and {@code .camel.xml}.
     */
    static String fromFileName(String fileName) {
        if (fileName == null) {
            return null;
        }

        String simpleName = FileUtils.getFileName(fileName);
        String canonical = stripCamelSuffix(simpleName);
        if (canonical != null) {
            return canonical;
        }

        return FileUtils.getBaseName(simpleName);
    }

    /**
     * Normalizes a legacy integration name so that previously derived names like
     * {@code orders.camel} and file names like {@code orders.camel.yaml} match {@code orders}.
     */
    static String normalize(String name) {
        if (name == null) {
            return null;
        }

        String canonical = stripCamelSuffix(name);
        return canonical != null ? canonical : name;
    }

    /**
     * Resolves the integration name stored in the test context by {@code run}.
     * Returns the original name when no matching context variable exists.
     */
    static String resolveContextName(String name, TestContext context) {
        if (name == null || context == null) {
            return name;
        }

        if (context.getVariables().containsKey(pidKey(name))) {
            return name;
        }

        String normalized = normalize(name);
        if (!normalized.equals(name) && context.getVariables().containsKey(pidKey(normalized))) {
            return normalized;
        }

        return name;
    }

    /**
     * Finds a running integration by exact name first, then by normalized name. Returns
     * {@code null} when no integration matches.
     */
    static Match match(String name, List<Map<String, String>> running) {
        if (name == null || running == null) {
            return null;
        }

        String normalizedName = normalize(name);

        return running.stream()
                .filter(Objects::nonNull)
                .filter(props -> hasProcessId(props) && name.equals(props.get("name")))
                .map(props -> new Match(props.get("name"), Long.valueOf(props.get("pid"))))
                .findFirst()
                .or(() -> running.stream()
                        .filter(Objects::nonNull)
                        .filter(props -> hasProcessId(props)
                                && normalizedName != null
                                && normalizedName.equals(normalize(props.get("name"))))
                        .map(props -> new Match(props.get("name"), Long.valueOf(props.get("pid"))))
                        .findFirst())
                .orElse(null);
    }

    static boolean hasProcessId(Map<String, String> props) {
        if (props == null) {
            return false;
        }
        String pid = props.get("pid");
        return pid != null && !pid.isBlank();
    }

    /**
     * Formats the error message for a missing integration, listing known running integrations.
     */
    static String notFoundMessage(String name, List<Map<String, String>> running) {
        Set<String> names = new LinkedHashSet<>();
        if (running != null) {
            for (Map<String, String> props : running) {
                if (props == null) {
                    continue;
                }
                String runningName = props.get("name");
                if (hasProcessId(props) && runningName != null && !runningName.isBlank()) {
                    names.add(runningName);
                }
            }
        }

        if (names.isEmpty()) {
            return "Camel integration '%s' not found - no running integrations".formatted(name);
        }

        return "Camel integration '%s' not found - running integrations: %s".formatted(name, String.join(", ", names));
    }

    private static String pidKey(String name) {
        return "%s:%s".formatted(name, CamelRunTestVariables.PID.suffix());
    }

    private static String stripCamelSuffix(String name) {
        if (name == null) {
            return null;
        }

        String lowerName = name.toLowerCase(Locale.ROOT);
        if (lowerName.endsWith(CAMEL_SUFFIX)) {
            String prefix = name.substring(0, name.length() - CAMEL_SUFFIX.length());
            if (!prefix.isEmpty()) {
                return prefix;
            }
        }

        int camelExtension = lowerName.lastIndexOf(CAMEL_SUFFIX + ".");
        if (camelExtension > 0) {
            String extension = lowerName.substring(camelExtension + CAMEL_SUFFIX.length() + 1);
            if (CAMEL_EXTENSIONS.contains(extension)) {
                return name.substring(0, camelExtension);
            }
        }

        return null;
    }
}
