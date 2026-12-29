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

package org.citrusframework.camel.actions;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.apache.camel.util.json.JsonObject;
import org.apache.camel.util.json.Jsoner;
import org.citrusframework.camel.UnitTestSupport;
import org.citrusframework.camel.cli.CamelCli;
import org.citrusframework.camel.cli.CamelCliTransientException;
import org.citrusframework.context.TestContext;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.exceptions.ValidationException;
import org.citrusframework.jbang.ProcessAndOutput;
import org.citrusframework.spi.Resources;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class CamelCmdSendActionTest extends UnitTestSupport {

    private static final String JSON_BODY = "{\"sku\": \"CAMEL-MUG\", \"price\": 9.5}";

    @Mock
    private CamelCli camelCli;

    @Mock
    private ProcessAndOutput pao;

    private Path replyFile;

    @Test
    public void shouldSendMessage() {
        when(camelCli.send(any(String[].class))).thenAnswer(invocation -> {
            String[] args = (String[]) invocation.getRawArguments()[0];
            Assertions.assertArrayEquals(new String[] {
                    "my-route",
                    "--timeout",
                    "5000",
                    "--header",
                    "foo=bar",
                    "--body",
                    "Hello",
                    "--endpoint",
                    "direct:echo",
                    "--reply"
            }, args);

            return pao;
        });

        when(pao.getOutput()).thenReturn("Reply received - Hello");

        context.getReferenceResolver().bind("camelCli", camelCli);

        CamelCmdSendAction action = new CamelCmdSendAction.Builder()
                .integration("my-route")
                .timeout(5000)
                .header("foo", "bar")
                .body("Hello")
                .endpoint("direct:echo")
                .reply(true)
                .withReferenceResolver(context.getReferenceResolver())
                .build();

        action.execute(context);
    }

    @Test
    public void shouldResolveLegacyIntegrationNameForSendCommand() {
        when(camelCli.send(any(String[].class))).thenAnswer(invocation -> {
            String[] args = (String[]) invocation.getRawArguments()[0];
            Assertions.assertEquals("kafka-orders", args[0]);
            return pao;
        });

        context.getReferenceResolver().bind("camelCli", camelCli);
        context.setVariable("kafka-orders:pid", 12345L);

        new CamelCmdSendAction.Builder()
                .integration("kafka-orders.camel")
                .withReferenceResolver(context.getReferenceResolver())
                .build()
                .execute(context);
    }

    @Test
    public void shouldRestartSendCommandOnTransientCliFailure() {
        when(camelCli.send(any(String[].class)))
                .thenThrow(new CamelCliTransientException("Send timeout while sending message via Camel CLI"))
                .thenReturn(pao);

        when(pao.getOutput()).thenReturn("Reply received - Hello");

        context.getReferenceResolver().bind("camelCli", camelCli);

        CamelCmdSendAction action = new CamelCmdSendAction.Builder()
                .integration("my-route")
                .body("Hello")
                .reply(true)
                .withReferenceResolver(context.getReferenceResolver())
                .build();

        action.execute(context);

        verify(camelCli, times(2)).send(any(String[].class));
    }

    @Test
    public void shouldFailWhenSendCommandFailsRepeatedly() {
        when(camelCli.send(any(String[].class)))
                .thenThrow(new CamelCliTransientException("Send timeout while sending message via Camel CLI"));

        context.getReferenceResolver().bind("camelCli", camelCli);

        CamelCmdSendAction action = new CamelCmdSendAction.Builder()
                .integration("my-route")
                .body("Hello")
                .withReferenceResolver(context.getReferenceResolver())
                .build();

        CitrusRuntimeException error = Assertions.assertThrows(CitrusRuntimeException.class, () -> action.execute(context));
        Assertions.assertTrue(error.getMessage().contains("Send timeout"));
        verify(camelCli, times(2)).send(any(String[].class));
    }

    @Test
    public void shouldNotRestartSendCommandOnPermanentCliFailure() {
        when(camelCli.send(any(String[].class)))
                .thenThrow(new CitrusRuntimeException("Error while sending message via Camel CLI: 'Unknown option' Exit code: 2"));

        context.getReferenceResolver().bind("camelCli", camelCli);

        CamelCmdSendAction action = new CamelCmdSendAction.Builder()
                .integration("my-route")
                .body("Hello")
                .withReferenceResolver(context.getReferenceResolver())
                .build();

        CitrusRuntimeException error = Assertions.assertThrows(CitrusRuntimeException.class, () -> action.execute(context));
        Assertions.assertTrue(error.getMessage().contains("Exit code: 2"));
        verify(camelCli, times(1)).send(any(String[].class));
    }

    @Test
    public void shouldSaveReply() {
        String body = "{\"sku\": \"CAMEL-MUG\",\n \"path\": \"C:\\\\temp/x\"}";
        mockReply(replyOf(Jsoner.escape(body)));

        sendAndReceive().saveReply("${name}").build().execute(contextWithVariable("name", "quote"));

        Assertions.assertEquals(body, context.getVariable("quote"));
    }

    @Test
    public void shouldSaveReplyThatIsNotEscaped() {
        mockReply(replyOf("{\"price\": 9.5}"));

        sendAndReceive().saveReply("quote").build().execute(context);

        Assertions.assertEquals("{\"price\": 9.5}", context.getVariable("quote"));
    }

    @Test
    public void shouldSaveEmptyReply() {
        mockReply("""
                {"status":"success","message":{"body":{"type":"null"}}}
                """);

        sendAndReceive().saveReply("quote").build().execute(context);

        Assertions.assertEquals("", context.getVariable("quote"));
    }

    @Test
    public void shouldVerifyJsonReply() {
        mockReply(replyOf(Jsoner.escape(JSON_BODY)));

        sendAndReceive()
                .verifyReply("{\"price\": \"@isNumber()@\", \"sku\": \"${sku}\"}")
                .build()
                .execute(contextWithVariable("sku", "CAMEL-MUG"));
    }

    @Test
    public void shouldVerifyReplyFromResource() {
        mockReply(replyOf(Jsoner.escape(JSON_BODY)));

        sendAndReceive()
                .verifyReply(Resources.create("classpath:org/citrusframework/camel/integration/quote-reply.json"))
                .build()
                .execute(context);
    }

    @Test
    public void shouldVerifyReplyWithValidationProcessor() {
        mockReply(replyOf(Jsoner.escape(JSON_BODY)));
        AtomicReference<String> reply = new AtomicReference<>();

        sendAndReceive()
                .verifyReply((message, ctx) -> reply.set(message.getPayload(String.class)))
                .build()
                .execute(context);

        Assertions.assertEquals(JSON_BODY, reply.get());
    }

    @Test
    public void shouldFailOnJsonReplyMismatch() {
        mockReply(replyOf(Jsoner.escape(JSON_BODY)));

        CamelCmdSendAction action = sendAndReceive()
                .saveReply("quote")
                .verifyReply("{\"sku\": \"CAMEL-MUG\", \"price\": 10}")
                .build();

        ValidationException error = Assertions.assertThrows(ValidationException.class, () -> action.execute(context));
        Assertions.assertTrue(error.getMessage().contains("price"), error.getMessage());
        Assertions.assertEquals(JSON_BODY, context.getVariable("quote"));
    }

    @Test
    public void shouldVerifyPlainTextReply() {
        mockReply(replyOf("HELLO"));

        sendAndReceive().verifyReply("HELLO").build().execute(context);
        sendAndReceive().verifyReply("@startsWith(HE)@").build().execute(context);

        CamelCmdSendAction action = sendAndReceive().verifyReply("BYE").build();
        Assertions.assertThrows(ValidationException.class, () -> action.execute(context));
    }

    @Test
    public void shouldVerifyEmptyReply() {
        mockReply("""
                {"status":"success","message":{"body":{"type":"null"}}}
                """);

        sendAndReceive().verifyReply("").build().execute(context);

        CamelCmdSendAction action = sendAndReceive().verifyReply("HELLO").build();
        Assertions.assertThrows(ValidationException.class, () -> action.execute(context));
    }

    @Test
    public void shouldFailWhenRouteFails() {
        mockReply("""
                {"status":"error","exception":{"type":"java.lang.IllegalStateException","message":"boom"}}
                """);

        CamelCmdSendAction action = sendAndReceive().saveReply("quote").build();

        CitrusRuntimeException error = Assertions.assertThrows(CitrusRuntimeException.class, () -> action.execute(context));
        Assertions.assertTrue(error.getMessage().contains("java.lang.IllegalStateException: boom"), error.getMessage());
        Assertions.assertFalse(context.getVariables().containsKey("quote"));
    }

    @Test
    public void shouldFailWhenReplyIsMissing() {
        mockReply("");
        when(pao.getOutput()).thenReturn("Timeout");

        CamelCmdSendAction action = sendAndReceive().saveReply("quote").build();

        CitrusRuntimeException error = Assertions.assertThrows(CitrusRuntimeException.class, () -> action.execute(context));
        Assertions.assertTrue(error.getMessage().contains("Timeout"), error.getMessage());
    }

    @Test
    public void shouldFailWhenReplyIsClipped() {
        mockReply(replyOf("abc... [Body clipped after 3 chars, total length is 9]"));

        CamelCmdSendAction action = sendAndReceive().saveReply("quote").build();

        CitrusRuntimeException error = Assertions.assertThrows(CitrusRuntimeException.class, () -> action.execute(context));
        Assertions.assertTrue(error.getMessage().contains("clipped"), error.getMessage());
    }

    private CamelCmdSendAction.Builder sendAndReceive() {
        context.getReferenceResolver().bind("camelCli", camelCli);
        return new CamelCmdSendAction.Builder()
                .integration("quote")
                .endpoint("direct:quote")
                .withReferenceResolver(context.getReferenceResolver());
    }

    private TestContext contextWithVariable(String name, String value) {
        context.setVariable(name, value);
        return context;
    }

    /**
     * Reply as written by the Camel CLI. Camel usually escapes the body value before it is added to the Json object.
     */
    private static String replyOf(String value) {
        return new JsonObject(Map.of("status", "success", "message",
                new JsonObject(Map.of("body", new JsonObject(Map.of("type", "java.lang.String", "value", value)))))).toJson();
    }

    /**
     * Mocks the Camel CLI to write the given content to the reply file.
     */
    private void mockReply(String content) {
        when(camelCli.send(any(String[].class))).thenAnswer(invocation -> {
            List<String> args = Arrays.asList((String[]) invocation.getRawArguments()[0]);
            Assertions.assertTrue(args.contains("--reply"));
            replyFile = Path.of(args.get(args.indexOf("--reply-file") + 1));
            Files.writeString(replyFile, content);
            return pao;
        });
    }

    @AfterEach
    public void verifyReplyFileDeleted() throws IOException {
        if (replyFile != null) {
            Assertions.assertFalse(Files.deleteIfExists(replyFile), "Reply file has not been deleted");
        }
    }
}
