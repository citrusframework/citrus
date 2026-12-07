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

package org.citrusframework.spring.xml;

import java.io.IOException;

import org.citrusframework.TestCase;
import org.citrusframework.actions.ReceiveMessageAction;
import org.citrusframework.actions.SendMessageAction;
import org.citrusframework.container.SequenceBeforeTest;
import org.citrusframework.container.Template;
import org.citrusframework.xml.migration.SpringXmlTestMigration;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.GenericXmlApplicationContext;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;

class SpringXmlNamespaceMigrationTest {

    @Test
    void shouldLoadNamespaceMigratedTest() throws IOException {
        String legacy = new ClassPathResource("org/citrusframework/spring/xml/LegacyMigrationTest.xml").getContentAsString(UTF_8);

        String migrated = new SpringXmlTestMigration().migrateTest(legacy, SpringXmlTestMigration.Mode.NAMESPACE);

        assertThat(migrated).doesNotContain("http://www.citrusframework.org/schema/testcase");
        try (var applicationContext = new GenericXmlApplicationContext(new ByteArrayResource(migrated.getBytes(UTF_8)))) {
            SequenceBeforeTest beforeTest = applicationContext.getBean("legacyBeforeTest", SequenceBeforeTest.class);
            assertThat(beforeTest.getActions()).hasSize(2);

            TestCase testCase = applicationContext.getBean("LegacyMigrationTest", TestCase.class);
            assertThat(testCase.getActions()).satisfiesExactly(
                    action -> assertThat(action).isInstanceOf(Template.class),
                    action -> assertThat(action).isInstanceOf(SendMessageAction.class),
                    action -> assertThat(action).isInstanceOf(ReceiveMessageAction.class));
        }
    }
}
