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

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.citrusframework.jbang.cli.JsonSupport;
import tools.jackson.databind.JsonNode;

/**
 * Parses Maven Central responses and provides filtering and sorting of Citrus versions.
 */
public final class VersionCatalog {

    public static final String SORT_VERSION = "version";
    public static final String SORT_DATE = "date";

    private VersionCatalog() {
    }

    public static List<VersionInfo> parseMavenResponse(String json, VersionMetadata metadata) {
        JsonNode root;
        try {
            root = JsonSupport.json().readTree(json);
        } catch (Exception e) {
            throw new IllegalArgumentException("Failed to parse Maven Central response: " + e.getMessage(), e);
        }

        JsonNode docs = root.path("response").path("docs");
        if (!docs.isArray()) {
            throw new IllegalArgumentException("Unexpected Maven Central response: missing response.docs array");
        }

        Map<String, VersionInfo> versions = new LinkedHashMap<>();
        for (JsonNode doc : docs) {
            JsonNode versionNode = doc.path("v");
            if (!versionNode.isString() || versionNode.asString().isBlank()) {
                continue;
            }

            String version = versionNode.asString().trim();
            JsonNode timestampNode = doc.path("timestamp");
            long timestamp = timestampNode.isNumber() ? timestampNode.asLong() : 0L;
            versions.put(version, metadata.enrich(version, timestamp));
        }

        return new ArrayList<>(versions.values());
    }

    public static List<VersionInfo> filterAndSort(List<VersionInfo> versions, String fromVersion, String toVersion,
                                                  boolean ltsOnly, String sort) {
        if (fromVersion != null && !fromVersion.isBlank()) {
            VersionComparator.validate(fromVersion, "from-version");
        }
        if (toVersion != null && !toVersion.isBlank()) {
            VersionComparator.validate(toVersion, "to-version");
        }

        String sortOption = sort == null || sort.isBlank() ? SORT_VERSION : sort.trim().toLowerCase(Locale.ROOT);
        Comparator<VersionInfo> comparator;
        switch (sortOption) {
            case SORT_VERSION -> comparator = Comparator
                    .comparing(VersionInfo::version, VersionComparator.INSTANCE.reversed())
                    .thenComparing(VersionInfo::releaseDate, Comparator.nullsLast(Comparator.reverseOrder()));
            case SORT_DATE -> comparator = Comparator
                    .comparing(VersionInfo::releaseDate, Comparator.nullsLast(Comparator.reverseOrder()))
                    .thenComparing(VersionInfo::version, VersionComparator.INSTANCE.reversed());
            default -> throw new IllegalArgumentException(
                    "Unsupported sort option '%s'. Expected 'version' or 'date'".formatted(sort));
        }

        return versions.stream()
                .filter(version -> !ltsOnly || version.lts())
                .filter(version -> fromVersion == null || fromVersion.isBlank()
                        || VersionComparator.compareVersions(version.version(), fromVersion) >= 0)
                .filter(version -> toVersion == null || toVersion.isBlank()
                        || VersionComparator.compareVersions(version.version(), toVersion) <= 0)
                .sorted(comparator)
                .toList();
    }
}
