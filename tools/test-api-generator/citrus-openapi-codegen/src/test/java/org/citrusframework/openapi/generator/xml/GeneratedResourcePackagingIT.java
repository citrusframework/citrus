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

package org.citrusframework.openapi.generator.xml;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class GeneratedResourcePackagingIT {

    private static final String BUILDER_PATH = "META-INF/citrus/xml/builder";

    @Test
    void generatedXmlActionBindingsAreOnlyPackagedForTests() throws Exception {
        Path baseDir = Path.of(System.getProperty("basedir", ".")).toAbsolutePath();

        assertThat(baseDir.resolve("target/classes").resolve(BUILDER_PATH))
                .as("generated test-only XML builder registrations in main output")
                .doesNotExist();
        assertThat(baseDir.resolve("target/test-classes").resolve(BUILDER_PATH).resolve("send-get-pet-by-id"))
                .as("generated XML builder registrations in test output")
                .exists();
    }
}
