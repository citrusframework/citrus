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

import java.io.InputStream;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import org.citrusframework.jbang.cli.JsonSupport;
import org.citrusframework.util.ClassLoaderHelper;
import tools.jackson.databind.JsonNode;

/**
 * Loads embedded release metadata for known Citrus versions and enriches versions reported by Maven Central.
 */
public class VersionMetadata {

    public static final String DEFAULT_RESOURCE = "META-INF/citrus-jbang/version-metadata.json";

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ISO_LOCAL_DATE;

    private final Map<String, Entry> entries;

    public VersionMetadata(Map<String, Entry> entries) {
        this.entries = entries == null ? Collections.emptyMap() : Collections.unmodifiableMap(new LinkedHashMap<>(entries));
    }

    public static VersionMetadata loadDefault() {
        try (InputStream stream = ClassLoaderHelper.getClassLoader().getResourceAsStream(DEFAULT_RESOURCE)) {
            if (stream == null) {
                return new VersionMetadata(Collections.emptyMap());
            }
            return parse(JsonSupport.json().readTree(stream));
        } catch (Exception e) {
            return new VersionMetadata(Collections.emptyMap());
        }
    }

    public static VersionMetadata parse(String json) {
        try {
            return parse(JsonSupport.json().readTree(json));
        } catch (Exception e) {
            throw new IllegalArgumentException("Failed to parse Citrus version metadata: " + e.getMessage(), e);
        }
    }

    private static VersionMetadata parse(JsonNode root) {
        Map<String, Entry> entries = new LinkedHashMap<>();
        JsonNode versions = root.path("versions");
        if (versions.isObject()) {
            for (Map.Entry<String, JsonNode> property : versions.properties()) {
                JsonNode value = property.getValue();
                String releaseDate = text(value, "releaseDate");
                Integer minJdk = integer(value, "minJdk");
                Boolean lts = bool(value, "lts");
                Boolean eol = bool(value, "eol");
                entries.put(property.getKey(), new Entry(releaseDate, minJdk, lts, eol));
            }
        }
        return new VersionMetadata(entries);
    }

    public Entry find(String version) {
        return entries.get(version);
    }

    public VersionInfo enrich(String version, long timestamp) {
        Entry entry = entries.get(version);
        String releaseDate = timestamp > 0
                ? Instant.ofEpochMilli(timestamp).atZone(ZoneOffset.UTC).toLocalDate().format(DATE_FORMATTER)
                : entry != null ? entry.releaseDate() : null;
        int minJdk = entry != null && entry.minJdk() != null ? entry.minJdk() : deriveMinJdk(version);
        boolean lts = entry != null && Boolean.TRUE.equals(entry.lts());
        boolean eol = entry != null && Boolean.TRUE.equals(entry.eol());
        return new VersionInfo(version, releaseDate, minJdk, lts, eol);
    }

    protected static int deriveMinJdk(String version) {
        if (VersionComparator.compareVersions(version, "5.2.0") >= 0) {
            return 21;
        }
        if (VersionComparator.compareVersions(version, "4.0.0") >= 0) {
            return 17;
        }
        return 11;
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isString() ? value.asString() : null;
    }

    private static Integer integer(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isNumber() ? value.asInt() : null;
    }

    private static Boolean bool(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isBoolean() ? value.asBoolean() : null;
    }

    public record Entry(String releaseDate, Integer minJdk, Boolean lts, Boolean eol) {
    }
}
