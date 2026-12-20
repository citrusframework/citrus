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

package org.citrusframework.jbang.cli;

import java.nio.file.Path;

import org.citrusframework.jbang.cli.config.ConfigScope;
import org.citrusframework.jbang.cli.config.ConfigStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class CitrusJBangMainConfigTest {

    @TempDir
    Path tempDir;

    @Test
    void shouldUseDefaultConfigStoreWhenNoneInjected() {
        ConfigStore expected = ConfigStore.defaultStore();

        ConfigStore actual = new CitrusJBangMain().getConfigStore();

        assertEquals(expected.file(ConfigScope.GLOBAL), actual.file(ConfigScope.GLOBAL));
        assertEquals(expected.file(ConfigScope.LOCAL), actual.file(ConfigScope.LOCAL));
    }

    @Test
    void shouldUseInjectedConfigStore() {
        ConfigStore store = new ConfigStore(
                tempDir.resolve("global/citrus-cli.properties"),
                tempDir.resolve("local/citrus-cli.properties"));

        CitrusJBangMain main = new CitrusJBangMain().withConfigStore(store);

        assertSame(store, main.getConfigStore());
    }
}
