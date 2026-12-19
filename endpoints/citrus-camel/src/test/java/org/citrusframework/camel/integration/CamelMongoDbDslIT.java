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

package org.citrusframework.camel.integration;

import com.mongodb.client.MongoClient;
import org.citrusframework.annotations.CitrusTestSource;
import org.citrusframework.api.common.TestLoader;
import org.citrusframework.junit.jupiter.CitrusSupport;
import org.citrusframework.spi.BindToRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.EnabledIf;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.parallel.Isolated;

@CitrusSupport
@Isolated("Uses shared Testcontainers MongoDB instance")
// Windows: MongoDB ITs need Linux containers via Testcontainers (tracked in #2323).
@DisabledOnOs(OS.WINDOWS)
@EnabledIf("org.citrusframework.camel.integration.MongoDbTestSupport#isDockerAvailable")
public class CamelMongoDbDslIT {

    @BindToRegistry
    private final MongoClient ordersDb = MongoDbTestSupport.getMongoClient();

    @Test
    @CitrusTestSource(
            type = TestLoader.YAML,
            sources = "classpath:org/citrusframework/camel/integration/camel-mongodb.citrus.it.yaml"
    )
    void shouldExecuteMongoDbOperationsInYaml() {
    }

    @Test
    @CitrusTestSource(
            type = TestLoader.XML,
            sources = "classpath:org/citrusframework/camel/integration/CamelMongoDbIT.xml"
    )
    void shouldExecuteMongoDbOperationsInXml() {
    }
}
