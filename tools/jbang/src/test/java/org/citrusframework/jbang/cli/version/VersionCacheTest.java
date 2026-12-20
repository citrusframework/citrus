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
import java.nio.file.attribute.FileTime;
import java.time.Duration;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

public class VersionCacheTest {

    @Test
    public void shouldParseTtlValues() {
        Assertions.assertEquals(Duration.ofHours(24), VersionCache.parseTtl("24h"));
        Assertions.assertEquals(Duration.ofMinutes(30), VersionCache.parseTtl("30m"));
        Assertions.assertEquals(Duration.ofSeconds(45), VersionCache.parseTtl("45s"));
        Assertions.assertEquals(Duration.ofMillis(500), VersionCache.parseTtl("500ms"));
        Assertions.assertEquals(Duration.ofDays(2), VersionCache.parseTtl("2d"));
        Assertions.assertEquals(Duration.ofHours(6), VersionCache.parseTtl("6"));
        Assertions.assertEquals(Duration.ofHours(24), VersionCache.parseTtl("PT24H"));
        Assertions.assertEquals(VersionCache.DEFAULT_TTL, VersionCache.parseTtl(null));
        Assertions.assertThrows(IllegalArgumentException.class, () -> VersionCache.parseTtl("forever"));
    }

    @Test
    public void shouldCacheAndExpireResponse(@TempDir Path tempDir) throws Exception {
        Path file = tempDir.resolve("version-list.json");
        VersionCache cache = new VersionCache(file, Duration.ofHours(24));

        Assertions.assertTrue(cache.readIfFresh().isEmpty());

        String payload = "{\"response\":{\"docs\":[]}}";
        cache.write(payload);

        Assertions.assertTrue(Files.isRegularFile(file));
        Assertions.assertEquals(payload, Files.readString(file));
        Assertions.assertEquals(payload, cache.readIfFresh().orElseThrow());

        Files.setLastModifiedTime(file, FileTime.fromMillis(System.currentTimeMillis() - Duration.ofHours(25).toMillis()));
        Assertions.assertFalse(cache.isFresh());
        Assertions.assertTrue(cache.readIfFresh().isEmpty());
        Assertions.assertEquals(payload, cache.read().orElseThrow());
    }

    @Test
    public void shouldTreatZeroTtlAsExpired(@TempDir Path tempDir) throws Exception {
        Path file = tempDir.resolve("version-list.json");
        VersionCache cache = new VersionCache(file, Duration.ZERO);
        cache.write("{}");

        Assertions.assertFalse(cache.isFresh());
        Assertions.assertTrue(cache.readIfFresh().isEmpty());
    }
}
