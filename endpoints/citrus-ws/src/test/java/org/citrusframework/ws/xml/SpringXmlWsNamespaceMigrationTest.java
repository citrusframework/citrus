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

package org.citrusframework.ws.xml;

import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

import org.citrusframework.TestCase;
import org.citrusframework.actions.SendMessageAction;
import org.citrusframework.base.endpoint.DefaultEndpointFactory;
import org.citrusframework.context.TestContext;
import org.citrusframework.message.MessageType;
import org.citrusframework.spring.context.SpringBeanReferenceResolver;
import org.citrusframework.validation.builder.StaticMessageBuilder;
import org.citrusframework.ws.actions.AssertSoapFault;
import org.citrusframework.ws.actions.ReceiveSoapMessageAction;
import org.citrusframework.ws.actions.SendSoapFaultAction;
import org.citrusframework.ws.actions.SendSoapMessageAction;
import org.citrusframework.ws.client.WebServiceClient;
import org.citrusframework.ws.config.handler.CitrusWsConfigNamespaceHandler;
import org.citrusframework.ws.config.handler.CitrusWsTestcaseNamespaceHandler;
import org.citrusframework.ws.config.xml.AssertSoapFaultParser;
import org.citrusframework.ws.config.xml.ReceiveSoapMessageActionParser;
import org.citrusframework.ws.config.xml.SendSoapFaultActionParser;
import org.citrusframework.ws.config.xml.SendSoapMessageActionParser;
import org.citrusframework.ws.config.xml.WebServiceClientParser;
import org.citrusframework.ws.config.xml.WebServiceServerParser;
import org.citrusframework.ws.message.SoapAttachment;
import org.citrusframework.ws.server.WebServiceServer;
import org.citrusframework.ws.validation.SimpleSoapAttachmentValidator;
import org.citrusframework.ws.validation.XmlSoapFaultValidator;
import org.citrusframework.xml.migration.SpringXmlTestMigration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.support.GenericXmlApplicationContext;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Migrates a legacy Web Service Spring XML test with the namespace migration tool from #2219
 * and loads the result with citrus-spring-xml. Execution needs a running WebServiceServer
 * (servlet context/JMS machinery in the ITs), so this test verifies the migrated test case
 * loading and the wiring/state of the built actions instead.
 */
class SpringXmlWsNamespaceMigrationTest {

    @Test
    void shouldLoadNamespaceMigratedWsTest() throws Exception {
        int port;
        try (ServerSocket socket = new ServerSocket(0)) {
            port = socket.getLocalPort();
        }

        String legacy = new ClassPathResource("org/citrusframework/ws/xml/LegacyWsSpring.xml")
                .getContentAsString(StandardCharsets.UTF_8)
                .replace("__EPHEMERAL_PORT__", String.valueOf(port));

        String migrated = new SpringXmlTestMigration().migrateTest(legacy, SpringXmlTestMigration.Mode.NAMESPACE);

        assertThat(SpringXmlTestMigration.getWarnings(migrated)).isEmpty();
        assertThat(countOccurrences(migrated, "<soap ")).isEqualTo(4);
        assertThat(migrated).doesNotContain("<ws:")
                .contains("<send-request")
                .contains("<receive-response")
                .contains("<assert-fault")
                .contains("<send-fault>")
                .contains("<fault-detail>")
                .contains("<attachment")
                .contains("http://citrusframework.org/schema/xml/testcase")
                .contains("client=\"soapClient\"")
                .contains("server=\"soapServer\"")
                .contains("fault-code=\"{http://citrusframework.org/faults}TEC-1000\"")
                .contains("soap-action=\"sayHello\"")
                .contains("attachment-validator=\"soapAttachmentValidator\"")
                .contains("validator=\"xmlSoapFaultValidator\"")
                .contains("charset=\"UTF-8\"")
                .contains("content-id=\"attachment01\"")
                .contains("content-id=\"attachment02\"");
        assertThat(countOccurrences(migrated, "client=\"soapClient\"")).isEqualTo(1);
        assertThat(countOccurrences(migrated, "server=\"soapServer\"")).isEqualTo(1);
        assertThat(countOccurrences(migrated, "endpoint=\"soapClient\"")).isEqualTo(3);

        try (var applicationContext = new GenericXmlApplicationContext(new ByteArrayResource(migrated.getBytes(StandardCharsets.UTF_8)))) {
            WebServiceClient soapClient = applicationContext.getBean("soapClient", WebServiceClient.class);
            WebServiceServer soapServer = applicationContext.getBean("soapServer", WebServiceServer.class);
            assertThat(soapServer.getPort()).isEqualTo(port);
            SimpleSoapAttachmentValidator attachmentValidator = applicationContext.getBean("soapAttachmentValidator", SimpleSoapAttachmentValidator.class);
            XmlSoapFaultValidator faultValidator = applicationContext.getBean("xmlSoapFaultValidator", XmlSoapFaultValidator.class);

            TestContext context = new TestContext();
            context.setEndpointFactory(new DefaultEndpointFactory());
            context.setReferenceResolver(new SpringBeanReferenceResolver(applicationContext));

            TestCase testCase = applicationContext.getBean("LegacyWsSpringXmlTest", TestCase.class);
            assertThat(testCase.getActions()).hasSize(4);

            SendSoapMessageAction send = (SendSoapMessageAction) testCase.getActions().get(0);
            assertThat(send.getName()).isEqualTo("soap:send-request");
            assertThat(send.getEndpointUri()).isEqualTo("soapClient");
            assertThat(send.getMtomEnabled()).isFalse();
            assertThat(String.valueOf(send.getMessageBuilder().build(context, MessageType.XML.name()).getPayload())).contains("Hello");
            assertThat(send.getAttachments()).hasSize(2);
            SoapAttachment sendAttachment = send.getAttachments().get(0);
            assertThat(sendAttachment.getContentId()).isEqualTo("attachment01");
            assertThat(sendAttachment.getContentType()).contains("text/plain");
            assertThat(sendAttachment.getCharsetName()).isEqualTo("UTF-8");
            assertThat(sendAttachment.getContent()).isEqualTo("Attachment content");
            assertThat(send.getAttachments().get(1).getContentId()).isEqualTo("attachment02");
            assertThat(send.getAttachments().get(1).getContentResourcePath())
                    .isEqualTo("classpath:org/citrusframework/ws/actions/test-attachment.xml");

            ReceiveSoapMessageAction receive = (ReceiveSoapMessageAction) testCase.getActions().get(1);
            assertThat(receive.getName()).isEqualTo("soap:receive-response");
            assertThat(receive.getEndpointUri()).isEqualTo("soapClient");
            assertThat(receive.getAttachmentValidator()).isSameAs(attachmentValidator);
            assertThat(receive.getAttachments()).hasSize(1);
            assertThat(receive.getAttachments().get(0).getContentId()).isEqualTo("attachment01");
            assertThat(receive.getAttachments().get(0).getContent()).isEqualTo("Attachment content");

            AssertSoapFault assertFault = (AssertSoapFault) testCase.getActions().get(2);
            assertThat(assertFault.getName()).isEqualTo("soap:assert-fault");
            assertThat(assertFault.getFaultCode()).isEqualTo("{http://citrusframework.org/faults}TEC-1000");
            assertThat(assertFault.getFaultString()).isEqualTo("Invalid request");
            assertThat(assertFault.getFaultActor()).isEqualTo("SERVER");
            assertThat(assertFault.getFaultDetails())
                    .containsExactly("<ErrorDetail><ErrorCode>TEC-1000</ErrorCode></ErrorDetail>");
            assertThat(assertFault.getValidator()).isSameAs(faultValidator);
            assertThat(assertFault.getActions()).hasSize(1);
            assertThat(assertFault.getActions().get(0)).isInstanceOf(SendMessageAction.class);
            assertThat(((SendMessageAction) assertFault.getActions().get(0)).getEndpointUri()).isEqualTo("soapClient");

            SendSoapFaultAction sendFault = (SendSoapFaultAction) testCase.getActions().get(3);
            assertThat(sendFault.getName()).isEqualTo("soap:send-fault");
            assertThat(sendFault.getEndpointUri()).isEqualTo("soapServer");
            assertThat(sendFault.getFaultCode()).isEqualTo("{http://citrusframework.org/faults}TEC-1000");
            assertThat(sendFault.getFaultString()).isEqualTo("Invalid request");
            assertThat(sendFault.getFaultActor()).isEqualTo("SERVER");
            assertThat(sendFault.getFaultDetails())
                    .containsExactly("<FaultDetail><Code>TEC-1000</Code></FaultDetail>");
            assertThat(((StaticMessageBuilder) sendFault.getMessageBuilder())
                    .buildMessageHeaders(context).get("operation")).isEqualTo("faultResponse");
        }
    }

    @SuppressWarnings("deprecation")
    @ParameterizedTest
    @ValueSource(classes = {
            CitrusWsTestcaseNamespaceHandler.class,
            AssertSoapFaultParser.class,
            ReceiveSoapMessageActionParser.class,
            SendSoapFaultActionParser.class,
            SendSoapMessageActionParser.class
    })
    void shouldMarkLegacyWsSpringXmlTypeDeprecated(Class<?> type) {
        Deprecated deprecation = type.getAnnotation(Deprecated.class);
        assertThat(deprecation).isNotNull();
        assertThat(deprecation.since()).isEqualTo("5.3.0");
    }

    private static int countOccurrences(String text, String token) {
        return text.split(Pattern.quote(token), -1).length - 1;
    }

    @ParameterizedTest
    @ValueSource(classes = {
            CitrusWsConfigNamespaceHandler.class,
            WebServiceClientParser.class,
            WebServiceServerParser.class
    })
    void shouldRetainSharedWsSpringXmlType(Class<?> type) {
        assertThat(type.isAnnotationPresent(Deprecated.class)).isFalse();
    }
}
