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
import java.util.Map;
import java.util.Set;

import org.citrusframework.util.FileUtils;

/**
 * Derives and matches Camel integration names used by the Camel CLI actions.
 */
final class CamelIntegrationName {

    private static final String CAMEL_SUFFIX = ".camel.";
    private static final String CAMEL_EXTENSION = ".camel";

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
        int camelSuffix = simpleName.indexOf(CAMEL_SUFFIX);
        if (camelSuffix > 0) {
            return simpleName.substring(0, camelSuffix);
        }

        return FileUtils.getBaseName(fileName);
    }

    /**
     * Normalizes a legacy integration name so that previously derived names like
     * {@code orders.camel} and file names like {@code orders.camel.yaml} match {@code orders}.
     */
    static String normalize(String name) {
        if (name == null) {
            return null;
        }

        int camelSuffix = name.indexOf(CAMEL_SUFFIX);
        if (camelSuffix > 0) {
            return name.substring(0, camelSuffix);
        }

        if (name.endsWith(CAMEL_EXTENSION) && name.length() > CAMEL_EXTENSION.length()) {
            return name.substring(0, name.length() - CAMEL_EXTENSION.length());
        }

        return name;
    }

    /**
     * Formats the error message for a missing integration, listing known running integrations.
     */
    static String notFoundMessage(String name, List<Map<String, String>> running) {
        Set<String> names = new LinkedHashSet<>();
        for (Map<String, String> props : running) {
            String runningName = props.get("name");
            if (runningName != null && !runningName.isBlank()) {
                names.add(runningName);
            }
        }

        if (names.isEmpty()) {
            return "Camel integration '%s' not found - no running integrations".formatted(name);
        }

        return "Camel integration '%s' not found - running integrations: %s".formatted(name, String.join(", ", names));
    }
}
