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

package org.citrusframework.validation.text;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.citrusframework.CitrusSettings;
import org.citrusframework.context.TestContextFactory;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.exceptions.ValidationException;
import org.citrusframework.message.DefaultMessage;
import org.citrusframework.message.Message;
import org.citrusframework.message.MessageType;
import org.citrusframework.junit.jupiter.AbstractUnitTest;
import org.citrusframework.validation.context.DefaultValidationContext;
import org.citrusframework.validation.context.ValidationContext;
import org.citrusframework.validation.context.script.DefaultScriptValidationContext;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class PlainTextMessageValidatorTest extends AbstractUnitTest {

    private PlainTextMessageValidator validator = new PlainTextMessageValidator();
    private final ValidationContext validationContext = new DefaultValidationContext();

    @Override
    protected TestContextFactory createTestContextFactory() {
        validator = new PlainTextMessageValidator();
        return TestContextFactory.newInstance();
    }

    @Test
    public void testPlainTextValidation() {
        Message receivedMessage = new DefaultMessage("Hello World!");
        Message controlMessage = new DefaultMessage("Hello World!");

        validator.validateMessage(receivedMessage, controlMessage, context, validationContext);
    }

    @Test
    public void testPlainTextValidationWithIgnore() {
        Message receivedMessage = new DefaultMessage(String.format("Hello World, time is %s!", System.currentTimeMillis()));
        Message controlMessage = new DefaultMessage("Hello World, time is @ignore@!");

        validator.validateMessage(receivedMessage, controlMessage, context, validationContext);

        controlMessage = new DefaultMessage("Hello @ignore@, time is @ignore@!");
        validator.validateMessage(receivedMessage, controlMessage, context, validationContext);

        controlMessage = new DefaultMessage("Hello @ignore@, time is @ignore@!");
        validator.validateMessage(receivedMessage, controlMessage, context, validationContext);

        controlMessage = new DefaultMessage("Hello @ignore@, time is @ignore(100)@");
        validator.validateMessage(receivedMessage, controlMessage, context, validationContext);

        controlMessage = new DefaultMessage("@ignore(11)@, time is @ignore@!");
        validator.validateMessage(receivedMessage, controlMessage, context, validationContext);

        controlMessage = new DefaultMessage("@ignore@");
        validator.validateMessage(receivedMessage, controlMessage, context, validationContext);

        receivedMessage = new DefaultMessage(UUID.randomUUID().toString());
        controlMessage = new DefaultMessage("@ignore@-@ignore@-@ignore@-@ignore@-@ignore@");
        validator.validateMessage(receivedMessage, controlMessage, context, validationContext);

        receivedMessage = new DefaultMessage("1a2b3c4d_5e6f7g8h");
        controlMessage = new DefaultMessage("1a@ignore(4)@4d_@ignore(6)@8h");
        validator.validateMessage(receivedMessage, controlMessage, context, validationContext);

        receivedMessage = new DefaultMessage("Your id is 1a2b3c4d_5e6f7g8h");
        controlMessage = new DefaultMessage("Your id is @ignore@");
        validator.validateMessage(receivedMessage, controlMessage, context, validationContext);
    }

    @Test
    public void testPlainTextValidationCreateVariable() {
        Long time = System.currentTimeMillis();
        Message receivedMessage = new DefaultMessage(String.format("Hello World, time is %s!", time));
        Message controlMessage = new DefaultMessage("Hello World, time is @variable(time)@!");

        validator.validateMessage(receivedMessage, controlMessage, context, validationContext);

        Assertions.assertEquals(time.toString(), context.getVariable("time"));

        controlMessage = new DefaultMessage("Hello @variable('world')@, time is @variable(time)@!");
        validator.validateMessage(receivedMessage, controlMessage, context, validationContext);

        Assertions.assertEquals("World", context.getVariable("world"));
        Assertions.assertEquals(time.toString(), context.getVariable("time"));

        String id = UUID.randomUUID().toString();
        receivedMessage = new DefaultMessage(id);
        controlMessage = new DefaultMessage("@variable('id')@");
        validator.validateMessage(receivedMessage, controlMessage, context, validationContext);

        Assertions.assertEquals(id, context.getVariable("id"));

        receivedMessage = new DefaultMessage("Today is 24.12.2017");
        controlMessage = new DefaultMessage("Today is @variable('date')@");
        validator.validateMessage(receivedMessage, controlMessage, context, validationContext);

        Assertions.assertEquals("24.12.2017", context.getVariable("date"));

        receivedMessage = new DefaultMessage("Today is 2017-12-24");
        controlMessage = new DefaultMessage("Today is @variable('date')@");
        validator.validateMessage(receivedMessage, controlMessage, context, validationContext);

        Assertions.assertEquals("2017-12-24", context.getVariable("date"));
    }

    @Test
    public void testPlainTextValidationValidationMatcher() {
        Message receivedMessage = new DefaultMessage("Hello World, my lucky number is 5!");
        Message controlMessage = new DefaultMessage("Hello World, my lucky number is @isNumber@!");

        validator.validateMessage(receivedMessage, controlMessage, context, validationContext);

        controlMessage = new DefaultMessage("Hello World, my lucky number is @isNumber()@!");
        validator.validateMessage(receivedMessage, controlMessage, context, validationContext);

        receivedMessage = new DefaultMessage("Hello World, my favorite numbers are 2, 4, 6 and 8!");

        controlMessage = new DefaultMessage("Hello World, my favorite numbers are @isNumber()@, @isNumber@, @isNumber@ and @isNumber()@!");
        validator.validateMessage(receivedMessage, controlMessage, context, validationContext);

        controlMessage = new DefaultMessage("Hello World, my favorite numbers are @ignore@, @ignore@, @isNumber@ and @isNumber()@!");
        validator.validateMessage(receivedMessage, controlMessage, context, validationContext);
    }

    @Test
    public void testPlainTextValidationValidationMatcherFail() {
        Message receivedMessage = new DefaultMessage("Hello World, my lucky number is five!");
        Message controlMessage = new DefaultMessage("Hello World, my lucky number is @isNumber@!");

        Assertions.assertThrows(ValidationException.class, () ->
            validator.validateMessage(receivedMessage, controlMessage, context, validationContext));
    }

    @Test
    public void shouldIgnoreTextWithSpecialCharacters() {
        validator.validateMessage(new DefaultMessage("Price: $100 now"),
                new DefaultMessage("Price: @ignore(4)@ now"), context, validationContext);

        validator.validateMessage(new DefaultMessage("Price: US$ now"),
                new DefaultMessage("Price: @ignore(3)@ now"), context, validationContext);

        validator.validateMessage(new DefaultMessage("Path: C:\\tmp now"),
                new DefaultMessage("Path: @ignore(6)@ now"), context, validationContext);
    }

    @Test
    public void shouldFailValidationWhenReceivedTextIsTooShort() {
        for (String placeholder : new String[] {"@ignore@", "@ignore(3)@", "@variable('id')@", "@isNumber()@"}) {
            Message receivedMessage = new DefaultMessage("Hello");
            Message controlMessage = new DefaultMessage("Hello, my id is " + placeholder);

            Assertions.assertThrows(ValidationException.class, () ->
                validator.validateMessage(receivedMessage, controlMessage, context, validationContext), placeholder);
        }
    }

    @Test
    public void testPlainTextValidationWithIgnoreFail() {
        Message receivedMessage = new DefaultMessage("Hello World!");
        Message controlMessage = new DefaultMessage("Hello @ignore@");

        ValidationException e = Assertions.assertThrows(ValidationException.class, () ->
            validator.validateMessage(receivedMessage, controlMessage, context, validationContext));
        Assertions.assertFalse(e.getMessage().contains("only whitespaces!"));

        Assertions.assertTrue(e.getMessage().contains("expected 'Hello World'"));
        Assertions.assertTrue(e.getMessage().contains("but was 'Hello World!'"));
    }

    @Test
    public void testPlainTextValidationContains() {
        Message receivedMessage = new DefaultMessage("Hello World!");
        Message controlMessage = new DefaultMessage("@contains('World!')@");

        validator.validateMessage(receivedMessage, controlMessage, context, validationContext);
    }

    @Test
    public void testPlainTextValidationContainsError() {
        Message receivedMessage = new DefaultMessage("Hello World!");
        Message controlMessage = new DefaultMessage("@contains('Space!')@");

        Assertions.assertThrows(ValidationException.class, () ->
            validator.validateMessage(receivedMessage, controlMessage, context, validationContext));
    }

    @Test
    public void testPlainTextValidationVariableSupport() {
        Message receivedMessage = new DefaultMessage("Hello World!");
        Message controlMessage = new DefaultMessage("Hello ${world}!");

        context.setVariable("world", "World");

        validator.validateMessage(receivedMessage, controlMessage, context, validationContext);
    }

    @Test
    public void testPlainTextValidationWrongValue() {
        Message receivedMessage = new DefaultMessage("Hello World!");
        Message controlMessage = new DefaultMessage("Hello Citrus!");

        ValidationException e = Assertions.assertThrows(ValidationException.class, () ->
            validator.validateMessage(receivedMessage, controlMessage, context, validationContext));
        Assertions.assertFalse(e.getMessage().contains("only whitespaces!"));

        Assertions.assertTrue(e.getMessage().contains("expected 'Hello Citrus!'"));
        Assertions.assertTrue(e.getMessage().contains("but was 'Hello World!'"));
    }

    @Test
    public void shouldAutoConvertByteArrayPayloadToText() {
        System.setProperty(PlainTextMessageValidator.AUTO_CONVERSION_PROPERTY, "true");
        try {
            PlainTextMessageValidator autoConvertingValidator = new PlainTextMessageValidator();
            Message receivedMessage = new DefaultMessage("id,item\n1,bücher".getBytes(Charset.forName(CitrusSettings.getFileEncoding())));
            Message controlMessage = new DefaultMessage("id,item\n1,bücher");

            autoConvertingValidator.validateMessage(receivedMessage, controlMessage, context, validationContext);
        } finally {
            System.clearProperty(PlainTextMessageValidator.AUTO_CONVERSION_PROPERTY);
        }
    }

    @Test
    public void shouldAutoConvertInputStreamPayloadToText() {
        System.setProperty(PlainTextMessageValidator.AUTO_CONVERSION_PROPERTY, "true");
        try {
            PlainTextMessageValidator autoConvertingValidator = new PlainTextMessageValidator();
            Message receivedMessage = new DefaultMessage(new ByteArrayInputStream("id,item\n1,bücher".getBytes(Charset.forName(CitrusSettings.getFileEncoding()))));
            Message controlMessage = new DefaultMessage("id,item\n1,bücher");

            autoConvertingValidator.validateMessage(receivedMessage, controlMessage, context, validationContext);
        } finally {
            System.clearProperty(PlainTextMessageValidator.AUTO_CONVERSION_PROPERTY);
        }
    }

    @Test
    public void shouldNotAutoConvertBinaryPayloadByDefault() {
        Message receivedMessage = new DefaultMessage("id,item\n1,book".getBytes(StandardCharsets.UTF_8));
        Message controlMessage = new DefaultMessage("id,item\n1,book");

        Assertions.assertThrows(ValidationException.class, () ->
                new PlainTextMessageValidator().validateMessage(receivedMessage, controlMessage, context, validationContext));
    }

    @Test
    public void shouldEnableAutoConversionOnValidatorInstance() {
        PlainTextMessageValidator autoConvertingValidator = new PlainTextMessageValidator();
        autoConvertingValidator.setAutoConvertContent(true);

        Assertions.assertTrue(autoConvertingValidator.isAutoConvertContent());
    }

    @Test
    public void shouldUseConfiguredFileEncodingForAutoConversion() {
        System.setProperty(PlainTextMessageValidator.AUTO_CONVERSION_PROPERTY, "true");
        System.setProperty(CitrusSettings.CITRUS_FILE_ENCODING_PROPERTY, "ISO-8859-1");
        try {
            PlainTextMessageValidator autoConvertingValidator = new PlainTextMessageValidator();
            String payload = "id,item\n1,bücher";
            Message receivedMessage = new DefaultMessage(payload.getBytes(Charset.forName("ISO-8859-1")));
            Message controlMessage = new DefaultMessage(payload);

            autoConvertingValidator.validateMessage(receivedMessage, controlMessage, context, validationContext);
        } finally {
            System.clearProperty(PlainTextMessageValidator.AUTO_CONVERSION_PROPERTY);
            System.clearProperty(CitrusSettings.CITRUS_FILE_ENCODING_PROPERTY);
        }
    }

    @Test
    public void shouldFailWithCitrusRuntimeExceptionWhenInputStreamCannotBeRead() {
        System.setProperty(PlainTextMessageValidator.AUTO_CONVERSION_PROPERTY, "true");
        System.setProperty(CitrusSettings.CACHE_INPUT_STREAM_PROPERTY, "false");
        try {
            PlainTextMessageValidator autoConvertingValidator = new PlainTextMessageValidator();
            Message receivedMessage = new DefaultMessage(new InputStream() {
                @Override
                public int read() throws IOException {
                    throw new IOException("Read failed");
                }
            });
            Message controlMessage = new DefaultMessage("id,item");

            CitrusRuntimeException e = Assertions.assertThrows(CitrusRuntimeException.class, () ->
                    autoConvertingValidator.validateMessage(receivedMessage, controlMessage, context, validationContext));
            Assertions.assertTrue(e.getMessage().contains("Failed to convert InputStream message payload to text"));
            Assertions.assertEquals("Read failed", e.getCause().getMessage());
        } finally {
            System.clearProperty(PlainTextMessageValidator.AUTO_CONVERSION_PROPERTY);
            System.clearProperty(CitrusSettings.CACHE_INPUT_STREAM_PROPERTY);
        }
    }

    @Test
    public void testPlainTextValidationLeadingTrailingWhitespace() {
        Message receivedMessage = new DefaultMessage("   Hello World!   ");
        Message controlMessage = new DefaultMessage("Hello World!");

        validator.validateMessage(receivedMessage, controlMessage, context, validationContext);
    }

    @Test
    public void testPlainTextValidationMultiline() {
        Message receivedMessage = new DefaultMessage("Hello\nWorld!\n");
        Message controlMessage = new DefaultMessage("Hello\nWorld!\n");

        validator.validateMessage(receivedMessage, controlMessage, context, validationContext);
    }

    @Test
    public void testPlainTextValidationNormalizeWhitespaces() {
        Message receivedMessage = new DefaultMessage(" Hello\r\n\n  \t World!\t\t\n\n    ");
        Message controlMessage = new DefaultMessage("Hello\n World!\n");

        validator.setIgnoreNewLineType(true);
        ValidationException e = Assertions.assertThrows(ValidationException.class, () ->
            validator.validateMessage(receivedMessage, controlMessage, context, validationContext));
        Assertions.assertTrue(e.getMessage().contains("only whitespaces!"));
        validator.setIgnoreWhitespace(true);
        validator.validateMessage(receivedMessage, controlMessage, context, validationContext);
    }

    @Test
    public void testPlainTextValidationNormalizeNewLineTypeCRLF() {
        Message receivedMessage = new DefaultMessage("Hello\nWorld!\n");
        Message controlMessage = new DefaultMessage("Hello\r\nWorld!\r\n");

        ValidationException e = Assertions.assertThrows(ValidationException.class, () ->
            validator.validateMessage(receivedMessage, controlMessage, context, validationContext));
        Assertions.assertTrue(e.getMessage().contains("only whitespaces!"));
        validator.setIgnoreNewLineType(true);
        validator.validateMessage(receivedMessage, controlMessage, context, validationContext);
    }

    @Test
    public void testPlainTextValidationNormalizeNewLineTypeCR() {
        Message receivedMessage = new DefaultMessage("Hello\nWorld!\n");
        Message controlMessage = new DefaultMessage("Hello\rWorld!\r");

        ValidationException e = Assertions.assertThrows(ValidationException.class, () ->
            validator.validateMessage(receivedMessage, controlMessage, context, validationContext));
        Assertions.assertTrue(e.getMessage().contains("only whitespaces!"));
        validator.setIgnoreNewLineType(true);
        validator.validateMessage(receivedMessage, controlMessage, context, validationContext);
    }

    @Test
    public void shouldFindProperValidationContext() {
        List<ValidationContext> validationContexts = new ArrayList<>();

        Assertions.assertNull(validator.findValidationContext(validationContexts));

        validationContexts.add(new DefaultValidationContext());

        Assertions.assertNotNull(validator.findValidationContext(validationContexts));

        validationContexts.clear();
        validationContexts.add(new DefaultScriptValidationContext(MessageType.PLAINTEXT.name()));

        Assertions.assertNotNull(validator.findValidationContext(validationContexts));
    }
}
