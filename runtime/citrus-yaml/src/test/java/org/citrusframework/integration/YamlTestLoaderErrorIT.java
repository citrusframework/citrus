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

package org.citrusframework.integration;

import org.citrusframework.Citrus;
import org.citrusframework.TestSource;
import org.citrusframework.annotations.CitrusFramework;
import org.citrusframework.api.common.TestLoader;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.junit.jupiter.CitrusSupport;
import org.citrusframework.yaml.YamlTestLoader;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 * Verifies the short loader errors and the map shorthand reported in #2117.
 */
@CitrusSupport
public class YamlTestLoaderErrorIT {

    @CitrusFramework
    private Citrus citrus;

    @Test
    public void shouldLoadMapShorthandVariables() {
        YamlTestLoader loader = new YamlTestLoader();
        loader.citrus(citrus)
                .context(citrus.getCitrusContext().createTestContext());
        loader.setSource(new TestSource(TestLoader.YAML, "map-shorthand.citrus.it",
                "classpath:org/citrusframework/yaml/errors/map-shorthand.citrus.it.yaml"));

        loader.load();

        Assertions.assertEquals("MapShorthandIT", loader.getTestCase().getName());
        Assertions.assertEquals("hello", loader.getTestCase().getVariableDefinitions().get("greeting"));
    }

    @Test
    public void shouldReportShortErrorForUnknownKey() {
        YamlTestLoader loader = new YamlTestLoader();
        loader.citrus(citrus)
                .context(citrus.getCitrusContext().createTestContext());
        loader.setSource(new TestSource(TestLoader.YAML, "unknown-key.citrus.it",
                "classpath:org/citrusframework/yaml/errors/unknown-key.citrus.it.yaml"));

        CitrusRuntimeException exception = Assertions.assertThrows(CitrusRuntimeException.class, loader::load);

        Assertions.assertTrue(exception.getMessage().contains("unknown key 'mesage'"), exception.getMessage());
        Assertions.assertTrue(exception.getMessage().contains("line "), exception.getMessage());
        Assertions.assertTrue(exception.getMessage().lines().count() <= 5, exception.getMessage());
    }
}
