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

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;

public class LevelResolverTest {

    private LevelResolver classUnderTest;

    @BeforeEach
    public void setup() {
        final Map<String, ValidationReport.Level> levels = new HashMap<>();
        levels.put("a.b.c.d", ValidationReport.Level.ERROR);
        levels.put("a.b.c", ValidationReport.Level.WARN);
        levels.put("aa.bb", ValidationReport.Level.INFO);

        classUnderTest = LevelResolver.create()
                .withLoader(null)
                .withLevels(levels)
                .withDefaultLevel(ValidationReport.Level.IGNORE)
                .build();
    }

    @Test
    public void getLevel_withExactMatch_shouldReturnLevelForKey() {
        assertThat(classUnderTest.getLevel("a.b.c"), is(ValidationReport.Level.WARN));
    }

    @Test
    public void getLevel_withChildKey_shouldReturnLevelForClosestParentKey() {
        assertThat(classUnderTest.getLevel("a.b.c.d.e"), is(ValidationReport.Level.ERROR));
    }

    @Test
    public void getLevel_withUnknownKey_shouldReturnDefaultLevel() {
        assertThat(classUnderTest.getLevel("a.b"), is(ValidationReport.Level.IGNORE));
    }

    @Test
    public void getLevel_withNoMappings_shouldReturnDefaultLevel() {
        final LevelResolver resolver = LevelResolver.create()
                .withLoader(null)
                .withDefaultLevel(ValidationReport.Level.IGNORE)
                .build();
        assertThat(resolver.getLevel("a.b.c"), is(ValidationReport.Level.IGNORE));
    }

    @Test
    public void getLevel_returnsError_ifNoOtherConfiguration() {
        final LevelResolver resolver = LevelResolver.create().withLoader(null).build();
        assertThat(resolver.getLevel("a.b.c"), is(ValidationReport.Level.ERROR));
    }

    @Test
    public void builder_appliesLoadedLevels_afterProgrammaticLevels() {
        final LevelResolver resolver = LevelResolver.create()
                // The swagger-validator.properties file will be loaded and override any programmatic levels
                .withLoader(LevelLoader.classpathLoader())
                .withLevel("validation.test.warn", ValidationReport.Level.IGNORE)
                .withDefaultLevel(ValidationReport.Level.IGNORE)
                .build();

        assertThat(resolver.getLevel("validation.test.warn"), is(ValidationReport.Level.WARN));
        assertThat(resolver.getLevel("foo"), is(ValidationReport.Level.ERROR));
    }

}
