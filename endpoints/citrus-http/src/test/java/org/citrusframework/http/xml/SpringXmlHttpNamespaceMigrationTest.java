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

package org.citrusframework.http.xml;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.citrusframework.TestCase;
import org.citrusframework.actions.ReceiveMessageAction;
import org.citrusframework.actions.SendMessageAction;
import org.citrusframework.base.endpoint.DefaultEndpointFactory;
import org.citrusframework.base.endpoint.adapter.EmptyResponseEndpointAdapter;
import org.citrusframework.container.Async;
import org.citrusframework.container.SequenceBeforeTest;
import org.citrusframework.context.TestContext;
import org.citrusframework.http.client.HttpClient;
import org.citrusframework.http.server.HttpServer;
import org.citrusframework.spring.context.SpringBeanReferenceResolver;
import org.citrusframework.validation.DefaultMessageHeaderValidator;
import org.citrusframework.xml.migration.SpringXmlTestMigration;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.GenericXmlApplicationContext;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * Migrates a legacy HTTP Spring XML test with the namespace migration tool from #2219
 * and loads/executes the result with citrus-spring-xml.
 */
class SpringXmlHttpNamespaceMigrationTest {

    @Test
    void shouldLoadAndExecuteNamespaceMigratedHttpTest() throws IOException {
        String legacy = new ClassPathResource("org/citrusframework/http/xml/LegacyHttpSpringXmlTest.xml")
                .getContentAsString(StandardCharsets.UTF_8);

        String migrated = new SpringXmlTestMigration().migrateTest(legacy, SpringXmlTestMigration.Mode.NAMESPACE);

        assertThat(SpringXmlTestMigration.getWarnings(migrated)).isEmpty();
        assertThat(migrated).doesNotContain("MIGRATION WARNING")
                .doesNotContain("<http:")
                .contains("<http client=\"httpClient\">")
                .contains("<http server=\"httpServer\">")
                .contains("<receive-request>")
                .contains("<send-response>")
                .contains("<send-request>")
                .contains("<receive-response>")
                .contains("<data>Hello Citrus!</data>");
        assertThat(migrated.split("<response status=\"200\">", -1)).hasSize(3);

        try (var applicationContext = new GenericXmlApplicationContext(new ByteArrayResource(migrated.getBytes(StandardCharsets.UTF_8)))) {
            SequenceBeforeTest beforeTest = applicationContext.getBean("beforeTest", SequenceBeforeTest.class);
            assertThat(beforeTest.getActions()).singleElement().isInstanceOfSatisfying(SendMessageAction.class,
                    send -> assertThat(send.getName()).isEqualTo("http:send-request"));

            TestCase testCase = applicationContext.getBean("LegacyHttpSpringXmlTest", TestCase.class);
            assertThat(testCase.getActions()).satisfiesExactly(
                    action -> assertThat(action).isInstanceOf(Async.class),
                    action -> assertThat(action).isInstanceOfSatisfying(SendMessageAction.class,
                            send -> assertThat(send.getName()).isEqualTo("http:send-request")),
                    action -> assertThat(action).isInstanceOf(ReceiveMessageAction.class));

            HttpServer server = applicationContext.getBean("httpServer", HttpServer.class);
            HttpServer hookServer = applicationContext.getBean("httpHookServer", HttpServer.class);
            hookServer.setEndpointAdapter(new EmptyResponseEndpointAdapter());
            server.initialize();
            hookServer.initialize();
            try {
                applicationContext.getBean("httpClient", HttpClient.class).getEndpointConfiguration()
                        .setRequestUrl("http://localhost:" + server.getPort());
                applicationContext.getBean("hookHttpClient", HttpClient.class).getEndpointConfiguration()
                        .setRequestUrl("http://localhost:" + hookServer.getPort());
                TestContext context = new TestContext();
                context.setEndpointFactory(new DefaultEndpointFactory());
                context.setReferenceResolver(new SpringBeanReferenceResolver(applicationContext));
                context.getMessageValidatorRegistry().addMessageValidator(
                        "defaultMessageHeaderValidator", new DefaultMessageHeaderValidator());
                assertThatCode(() -> {
                    try {
                        beforeTest.getActions().get(0).execute(context);
                        testCase.execute(context);
                    } finally {
                        testCase.finish(context);
                    }
                }).doesNotThrowAnyException();
            } finally {
                hookServer.stop();
                server.stop();
            }
        }
    }
}
