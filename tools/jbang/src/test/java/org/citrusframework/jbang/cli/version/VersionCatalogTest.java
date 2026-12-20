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

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class VersionCatalogTest {

    private static final VersionMetadata METADATA = VersionMetadata.loadDefault();

    @Test
    public void shouldParseMavenCentralResponse() {
        String json = mavenResponse(new String[][] {
                { "4.5.0", "2024-12-11" },
                { "4.4.2", "2024-11-15" },
                { "5.2.0", "2026-11-13" },
                { "9.0.0", "2027-01-01" }
        });

        List<VersionInfo> versions = VersionCatalog.parseMavenResponse(json, METADATA);

        Assertions.assertEquals(4, versions.size());
        VersionInfo lts = find(versions, "4.5.0");
        Assertions.assertEquals("2024-12-11", lts.releaseDate());
        Assertions.assertEquals(17, lts.minJdk());
        Assertions.assertEquals("17+", lts.jdk());
        Assertions.assertTrue(lts.lts());

        VersionInfo regular = find(versions, "4.4.2");
        Assertions.assertEquals("2024-11-15", regular.releaseDate());
        Assertions.assertFalse(regular.lts());

        VersionInfo java21 = find(versions, "5.2.0");
        Assertions.assertEquals(21, java21.minJdk());

        VersionInfo unknown = find(versions, "9.0.0");
        Assertions.assertEquals(21, unknown.minJdk());
        Assertions.assertFalse(unknown.lts());
        Assertions.assertFalse(unknown.eol());
    }

    @Test
    public void shouldFilterInclusiveVersionRangeAndLts() {
        List<VersionInfo> versions = List.of(
                new VersionInfo("4.3.0", "2024-08-14", 17, true, false),
                new VersionInfo("4.4.2", "2024-11-15", 17, false, false),
                new VersionInfo("4.5.0", "2024-12-11", 17, true, false),
                new VersionInfo("4.10.0", "2026-03-19", 17, false, false),
                new VersionInfo("5.0.0", "2026-08-04", 17, false, false));

        List<String> range = VersionCatalog.filterAndSort(versions, "4.4.0", "4.5.0", false, "version")
                .stream().map(VersionInfo::version).toList();
        Assertions.assertEquals(List.of("4.5.0", "4.4.2"), range);

        List<String> lts = VersionCatalog.filterAndSort(versions, null, null, true, "version")
                .stream().map(VersionInfo::version).toList();
        Assertions.assertEquals(List.of("4.5.0", "4.3.0"), lts);
    }

    @Test
    public void shouldSortByVersionOrDate() {
        List<VersionInfo> versions = List.of(
                new VersionInfo("4.4.2", "2024-11-15", 17, false, false),
                new VersionInfo("4.10.0", "2026-03-19", 17, false, false),
                new VersionInfo("4.5.0", "2025-01-01", 17, true, false));

        List<String> byVersion = VersionCatalog.filterAndSort(versions, null, null, false, "version")
                .stream().map(VersionInfo::version).toList();
        Assertions.assertEquals(List.of("4.10.0", "4.5.0", "4.4.2"), byVersion);

        List<String> byDate = VersionCatalog.filterAndSort(versions, null, null, false, "date")
                .stream().map(VersionInfo::version).toList();
        Assertions.assertEquals(List.of("4.10.0", "4.5.0", "4.4.2"), byDate);
    }

    @Test
    public void shouldRejectInvalidSortAndRangeOptions() {
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> VersionCatalog.filterAndSort(List.of(), null, null, false, "bogus"));
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> VersionCatalog.filterAndSort(List.of(), "not-a-version", null, false, "version"));
    }

    @Test
    public void shouldCompareVersionsNumericallyAndConsiderMilestones() {
        Assertions.assertTrue(VersionComparator.compareVersions("4.10.0", "4.9.4") > 0);
        Assertions.assertTrue(VersionComparator.compareVersions("5.0.0", "4.10.0") > 0);
        Assertions.assertTrue(VersionComparator.compareVersions("5.0.0-M1", "5.0.0-M2") < 0);
        Assertions.assertTrue(VersionComparator.compareVersions("5.0.0-M1", "5.0.0") < 0);
        Assertions.assertEquals(0, VersionComparator.compareVersions("4.5.0", "4.5"));
        Assertions.assertTrue(VersionComparator.compareVersions("5.0.0-RC1", "5.0.0-M2") > 0);
    }

    @Test
    public void shouldRejectMalformedMavenResponse() {
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> VersionCatalog.parseMavenResponse("not json", METADATA));
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> VersionCatalog.parseMavenResponse("{\"response\":{}}", METADATA));
    }

    private static VersionInfo find(List<VersionInfo> versions, String version) {
        return versions.stream().filter(v -> v.version().equals(version)).findFirst().orElseThrow();
    }

    static String mavenResponse(String[][] releases) {
        StringBuilder docs = new StringBuilder();
        for (int i = 0; i < releases.length; i++) {
            if (i > 0) {
                docs.append(',');
            }
            String version = releases[i][0];
            long timestamp = Instant.parse(releases[i][1] + "T00:00:00Z").toEpochMilli();
            docs.append("{\"v\":\"").append(version).append("\",\"timestamp\":").append(timestamp).append('}');
        }
        return "{\"response\":{\"numFound\":" + releases.length + ",\"docs\":[" + docs + "]}}";
    }
}
