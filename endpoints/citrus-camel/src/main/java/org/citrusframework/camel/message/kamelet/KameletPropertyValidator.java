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

package org.citrusframework.camel.message.kamelet;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.citrusframework.exceptions.CitrusRuntimeException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.yaml.snakeyaml.Yaml;

/**
 * Validates Kamelet properties against the Kamelet definition loaded from the classpath.
 * When the Kamelet definition is not found (e.g. custom Kamelets not in the catalog),
 * logs a warning and proceeds without validation.
 */
public final class KameletPropertyValidator {

    private static final Logger LOG = LoggerFactory.getLogger(KameletPropertyValidator.class);

    private static final String KAMELETS_RESOURCE_PATH = "kamelets/%s.kamelet.yaml";

    private KameletPropertyValidator() {
    }

    /**
     * Validates that all required properties for the given Kamelet are present in the provided parameters.
     * @param kameletName the Kamelet template name
     * @param parameters the user-provided parameters
     * @throws CitrusRuntimeException if required properties are missing
     */
    public static void validate(String kameletName, Map<String, Object> parameters) {
        List<String> requiredProperties = loadRequiredProperties(kameletName);
        if (requiredProperties.isEmpty()) {
            return;
        }

        List<String> missing = new ArrayList<>();
        for (String required : requiredProperties) {
            if (!parameters.containsKey(required)) {
                missing.add(required);
            }
        }

        if (!missing.isEmpty()) {
            throw new CitrusRuntimeException(
                    "Kamelet '%s' is missing required properties: %s".formatted(kameletName, missing));
        }
    }

    @SuppressWarnings("unchecked")
    private static List<String> loadRequiredProperties(String kameletName) {
        String resourcePath = KAMELETS_RESOURCE_PATH.formatted(kameletName);
        try (InputStream is = Thread.currentThread().getContextClassLoader().getResourceAsStream(resourcePath)) {
            if (is == null) {
                LOG.debug("Kamelet definition '{}' not found on classpath - skipping property validation", kameletName);
                return Collections.emptyList();
            }

            Yaml yaml = new Yaml();
            Map<String, Object> kameletDef = yaml.load(is);

            Map<String, Object> spec = (Map<String, Object>) kameletDef.get("spec");
            if (spec == null) {
                return Collections.emptyList();
            }

            Map<String, Object> definition = (Map<String, Object>) spec.get("definition");
            if (definition == null) {
                return Collections.emptyList();
            }

            Object required = definition.get("required");
            if (required instanceof List<?> requiredList) {
                return requiredList.stream()
                        .map(Object::toString)
                        .toList();
            }

            return Collections.emptyList();
        } catch (Exception e) {
            LOG.warn("Failed to load Kamelet definition '{}' for property validation: {}", kameletName, e.getMessage());
            return Collections.emptyList();
        }
    }
}
