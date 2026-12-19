/*
 * Copyright 2016 Atlassian Pty Ltd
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
 *
 * Derived from com.atlassian.oai:openapi-request-validator-core 3.0.0
 * (https://github.com/atlassian/openapi-request-validator).
 * Modified by the Citrus project:
 * - moved from package com.atlassian.oai.validator to org.citrusframework.openapi.validator
 */
package org.citrusframework.openapi.validator.report;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;

import static java.nio.file.StandardCopyOption.REPLACE_EXISTING;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;

public class LevelLoaderTest {

    private static final String ERROR_KEY = "validation.test.error";
    private static final String WARN_KEY = "validation.test.warn";
    private static final String INFO_KEY = "validation.test.info";
    private static final String IGNORE_KEY = "validation.test.ignore";
    private static final String DEFAULT_LEVEL_KEY = "defaultLevel";
    private static final String SYSPROP_PREFIX = "swagger.";

    @AfterEach
    public void tearDown() {
        System.clearProperty(SYSPROP_PREFIX + ERROR_KEY);
        System.clearProperty(SYSPROP_PREFIX + WARN_KEY);
        System.clearProperty(SYSPROP_PREFIX + INFO_KEY);
        System.clearProperty(SYSPROP_PREFIX + IGNORE_KEY);
        System.clearProperty(SYSPROP_PREFIX + DEFAULT_LEVEL_KEY);
    }

    @Test
    public void classpathLoader_loadsLevels_whenFileExists() {
        final LevelLoader loader = LevelLoader.classpathLoader();
        assertLevelsLoadedCorrectly(loader);
        assertDefaultLevelLoadedCorrectly(loader);
    }

    @Test
    public void systemPropertiesLoader_loadsLevels_whenPropertiesSet() {
        System.setProperty(SYSPROP_PREFIX + ERROR_KEY, "ERROR");
        System.setProperty(SYSPROP_PREFIX + WARN_KEY, "WARN");
        System.setProperty(SYSPROP_PREFIX + INFO_KEY, "INFO");
        System.setProperty(SYSPROP_PREFIX + IGNORE_KEY, "IGNORE");
        System.setProperty(SYSPROP_PREFIX + DEFAULT_LEVEL_KEY, "ERROR");

        final LevelLoader loader = LevelLoader.systemPropertyLoader();
        assertLevelsLoadedCorrectly(loader);
        assertDefaultLevelLoadedCorrectly(loader);
    }

    @Test
    public void systemPropertiesLoader_doesNotLoadLevels_whenNoPropertiesSet() {
        final LevelLoader loader = LevelLoader.systemPropertyLoader();
        assertThat(loader.loadLevels().size(), is(0));
        assertThat(loader.defaultLevel(), is(Optional.empty()));
    }

    @Test
    public void propertiesLoader_skipsPropertyRemovedWhileLoading() {
        final Properties props = new Properties() {
            @Override
            public Set<String> stringPropertyNames() {
                return Set.of(ERROR_KEY, WARN_KEY);
            }
        };
        props.setProperty(WARN_KEY, "WARN");

        final LevelLoader loader = new LevelLoader.PropertiesLoader(props, null);
        assertThat(loader.loadLevels(), is(Map.of(WARN_KEY, ValidationReport.Level.WARN)));
    }

    @Test
    public void propertiesFileLoader_loadsLevels_whenFileExists() throws Exception {
        final Path tempFile = Files.createTempFile("swagger-validator-test", ".properties");
        Files.copy(getClass().getResourceAsStream("/swagger-validator.properties"), tempFile, REPLACE_EXISTING);
        tempFile.toFile().deleteOnExit();

        final LevelLoader loader = new LevelLoader.PropertiesLoader(tempFile.toFile(), null);
        assertLevelsLoadedCorrectly(loader);
        assertDefaultLevelLoadedCorrectly(loader);
    }

    @Test
    public void propertiesFileLoader_doesNotLoadLevels_whenFileNotFound() {
        final LevelLoader loader =
                new LevelLoader.PropertiesLoader(System.getProperty("user.dir") + "/nonexistentfile.properties", null);
        assertThat(loader.loadLevels().size(), is(0));
        assertThat(loader.defaultLevel(), is(Optional.empty()));
    }

    private void assertLevelsLoadedCorrectly(final LevelLoader loader) {
        final Map<String, ValidationReport.Level> levels = loader.loadLevels();
        assertThat(levels.get(ERROR_KEY), is(ValidationReport.Level.ERROR));
        assertThat(levels.get(WARN_KEY), is(ValidationReport.Level.WARN));
        assertThat(levels.get(INFO_KEY), is(ValidationReport.Level.INFO));
        assertThat(levels.get(IGNORE_KEY), is(ValidationReport.Level.IGNORE));
        assertThat(levels.size(), is(4));
    }

    private void assertDefaultLevelLoadedCorrectly(final LevelLoader loader) {
        assertThat(loader.defaultLevel(), is(Optional.of(ValidationReport.Level.ERROR)));
    }
}
