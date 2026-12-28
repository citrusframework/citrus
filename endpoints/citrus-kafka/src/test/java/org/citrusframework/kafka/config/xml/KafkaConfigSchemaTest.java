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

package org.citrusframework.kafka.config.xml;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class KafkaConfigSchemaTest {

    @Test
    public void shouldKeepConfigSchemaCopiesIdentical() throws IOException {
        String schema = readResource("org/citrusframework/schema/citrus-kafka-config.xsd");
        String versionedSchema = readResource("org/citrusframework/schema/citrus-kafka-config-5.3.0-SNAPSHOT.xsd");

        Assertions.assertEquals(schema, versionedSchema);
    }

    private String readResource(String path) throws IOException {
        try (InputStream stream = KafkaConfigSchemaTest.class.getClassLoader().getResourceAsStream(path)) {
            Assertions.assertNotNull(stream, "Missing resource: " + path);
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
