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

package org.citrusframework.springintegration.xml;

import java.nio.charset.StandardCharsets;

import org.citrusframework.TestCase;
import org.citrusframework.base.endpoint.DefaultEndpointFactory;
import org.citrusframework.container.SequenceBeforeTest;
import org.citrusframework.context.TestContext;
import org.citrusframework.spring.context.SpringBeanReferenceResolver;
import org.citrusframework.springintegration.actions.PurgeMessageChannelAction;
import org.citrusframework.springintegration.config.handler.CitrusSpringIntegrationTestcaseNamespaceHandler;
import org.citrusframework.springintegration.config.xml.PurgeMessageChannelActionParser;
import org.citrusframework.xml.migration.SpringXmlTestMigration;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.GenericXmlApplicationContext;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.integration.channel.QueueChannel;
import org.springframework.integration.core.MessageSelector;
import org.springframework.integration.support.MessageBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * Migrates a legacy Spring Integration Spring XML test with the namespace migration tool from #2219
 * and loads/executes the result with citrus-spring-xml.
 */
class SpringXmlSpringIntegrationNamespaceMigrationTest {

    @Test
    void shouldLoadAndExecuteNamespaceMigratedSpringIntegrationTest() throws Exception {
        String legacy = new ClassPathResource("org/citrusframework/springintegration/xml/LegacySpringIntegrationSpring.xml")
                .getContentAsString(StandardCharsets.UTF_8);

        String migrated = new SpringXmlTestMigration().migrateTest(legacy, SpringXmlTestMigration.Mode.NAMESPACE);

        assertThat(SpringXmlTestMigration.getWarnings(migrated)).isEmpty();
        assertThat(migrated).doesNotContain("MIGRATION WARNING")
                .doesNotContain("<si:")
                .doesNotContain("spring-integration/testcase")
                .contains("<purge-channels")
                .contains("http://citrusframework.org/schema/xml/testcase")
                .contains("http://citrusframework.org/schema/xml/testcase/citrus-testcase.xsd")
                .contains("message-selector=\"testMessageSelector\"")
                .contains("<channel name=\"testChannel1\"")
                .contains("<channel name=\"testChannel2\"")
                .contains("<channel ref=\"testChannel\"");
        assertThat(migrated.split("<purge-channels", -1)).hasSize(3);

        try (var applicationContext = new GenericXmlApplicationContext(new ByteArrayResource(migrated.getBytes(StandardCharsets.UTF_8)))) {
            QueueChannel testChannel = applicationContext.getBean("testChannel", QueueChannel.class);
            QueueChannel testChannel1 = applicationContext.getBean("testChannel1", QueueChannel.class);
            QueueChannel testChannel2 = applicationContext.getBean("testChannel2", QueueChannel.class);
            MessageSelector testMessageSelector = applicationContext.getBean("testMessageSelector", MessageSelector.class);

            SequenceBeforeTest beforeTest = applicationContext.getBean("beforeTest", SequenceBeforeTest.class);
            assertThat(beforeTest.getActions()).singleElement().isInstanceOfSatisfying(PurgeMessageChannelAction.class,
                    purge -> {
                        assertThat(purge.getName()).isEqualTo("purge-channel");
                        assertThat(purge.getChannelNames()).containsExactly("testChannel1", "testChannel2");
                        assertThat(purge.getChannels()).isEmpty();
                        assertThat(purge.getMessageSelector())
                                .isInstanceOf(PurgeMessageChannelAction.AllAcceptingMessageSelector.class);
                    });

            TestCase testCase = applicationContext.getBean("LegacySpringIntegrationSpringXmlTest", TestCase.class);
            assertThat(testCase.getActions()).singleElement().isInstanceOfSatisfying(PurgeMessageChannelAction.class,
                    purge -> {
                        assertThat(purge.getName()).isEqualTo("purge-channel");
                        assertThat(purge.getChannels()).containsExactly(testChannel);
                        assertThat(purge.getChannelNames()).containsExactly("testChannel1");
                        assertThat(purge.getMessageSelector()).isSameAs(testMessageSelector);
                    });

            testChannel.send(MessageBuilder.withPayload("test").build());
            testChannel1.send(MessageBuilder.withPayload("test").build());
            testChannel2.send(MessageBuilder.withPayload("test").build());

            TestContext context = new TestContext();
            context.setEndpointFactory(new DefaultEndpointFactory());
            context.setReferenceResolver(new SpringBeanReferenceResolver(applicationContext));
            assertThatCode(() -> {
                try {
                    beforeTest.getActions().get(0).execute(context);
                    assertThat(testChannel1.purge(new PurgeMessageChannelAction.AllAcceptingMessageSelector())).isEmpty();
                    assertThat(testChannel2.purge(new PurgeMessageChannelAction.AllAcceptingMessageSelector())).isEmpty();

                    testChannel1.send(MessageBuilder.withPayload("test").build());
                    testCase.execute(context);
                } finally {
                    testCase.finish(context);
                }
            }).doesNotThrowAnyException();

            assertThat(testChannel.purge(new PurgeMessageChannelAction.AllAcceptingMessageSelector())).isEmpty();
            assertThat(testChannel1.purge(new PurgeMessageChannelAction.AllAcceptingMessageSelector())).isEmpty();
        }
    }

    @Test
    @SuppressWarnings("deprecation")
    void shouldMarkLegacySpringIntegrationSpringXmlParsersDeprecated() {
        String since = "5.3.0";

        Deprecated handlerDeprecated = CitrusSpringIntegrationTestcaseNamespaceHandler.class.getAnnotation(Deprecated.class);
        assertThat(handlerDeprecated).isNotNull();
        assertThat(handlerDeprecated.since()).isEqualTo(since);

        Deprecated parserDeprecated = PurgeMessageChannelActionParser.class.getAnnotation(Deprecated.class);
        assertThat(parserDeprecated).isNotNull();
        assertThat(parserDeprecated.since()).isEqualTo(since);
    }
}
