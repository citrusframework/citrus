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

package org.citrusframework.mail.message;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Properties;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;

import org.citrusframework.CitrusSettings;
import org.citrusframework.mail.model.BodyPart;
import org.junit.jupiter.api.Test;

import static org.citrusframework.mail.message.MailMessageConverter.parseCharsetFromContentType;
import static org.citrusframework.mail.message.MailMessageConverter.parseContentType;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * @since 2.7.3
 */
public class MailMessageConverterTest {
    @Test
    public void testParseCharsetFromContentType() {
        assertEquals(StandardCharsets.UTF_8.name(), parseCharsetFromContentType("text/plain; charset=UTF-8"));
        assertEquals(StandardCharsets.UTF_8.name(), parseCharsetFromContentType("text/plain;charset=UTF-8"));
        assertEquals(StandardCharsets.ISO_8859_1.name(), parseCharsetFromContentType("text/*; charset=ISO-8859-1"));
        assertEquals(StandardCharsets.ISO_8859_1.name(), parseCharsetFromContentType("*/*;     charset=ISO-8859-1"));
        assertEquals(CitrusSettings.getFileEncoding(), parseCharsetFromContentType("text/plain"));
        assertEquals(CitrusSettings.getFileEncoding(), parseCharsetFromContentType("text/plain   ;    "));
    }

    @Test
    public void testParseCharsetFromContentTypeQuotedValues() {
        assertEquals(StandardCharsets.UTF_8.name(), parseCharsetFromContentType("text/plain; charset=\"UTF-8\""));
        assertEquals(StandardCharsets.UTF_8.name(), parseCharsetFromContentType("text/plain;charset=\"UTF-8\""));
        assertEquals(StandardCharsets.ISO_8859_1.name(), parseCharsetFromContentType("text/*; charset=\"ISO-8859-1\""));
        assertEquals(StandardCharsets.ISO_8859_1.name(), parseCharsetFromContentType("*/*;     charset=\"ISO-8859-1\""));
        assertEquals(StandardCharsets.UTF_8.name(), parseCharsetFromContentType("text/plain; charset=\" UTF-8 \""));
    }

    @Test
    public void testParseCharsetFromContentTypePaddedValues() {
        assertEquals(StandardCharsets.UTF_8.name(), parseCharsetFromContentType("text/plain; charset= UTF-8 "));
        assertEquals(StandardCharsets.UTF_8.name(), parseCharsetFromContentType("text/plain; charset=UTF-8 ;"));
        assertEquals(StandardCharsets.UTF_8.name(), parseCharsetFromContentType("text/plain; charset=UTF-8 ; level=1"));
        assertEquals(CitrusSettings.getFileEncoding(), parseCharsetFromContentType("text/plain; charset=\"\""));
    }

    private MimeMessage mimeMessage(String rawMessage) throws Exception {
        Session session = Session.getInstance(new Properties());
        return new MimeMessage(session, new ByteArrayInputStream(rawMessage.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    public void testBinaryPartWithoutFileNameAndContentId() throws Exception {
        String rawMessage = String.join("\r\n",
                "From: foo@mail.com",
                "To: bar@mail.com",
                "Subject: Binary body",
                "MIME-Version: 1.0",
                "Content-Type: multipart/mixed; boundary=xyz",
                "",
                "--xyz",
                "Content-Type: application/octet-stream",
                "",
                "abc123",
                "--xyz--",
                "");

        MailMessageConverter converter = new MailMessageConverter();
        BodyPart bodyPart = converter.handlePart(mimeMessage(rawMessage));

        assertEquals("", bodyPart.getContent());
    }

    @Test
    public void testBinaryPartWithContentIdOnly() throws Exception {
        String rawMessage = String.join("\r\n",
                "From: foo@mail.com",
                "To: bar@mail.com",
                "Subject: Binary body",
                "MIME-Version: 1.0",
                "Content-Type: multipart/mixed; boundary=xyz",
                "",
                "--xyz",
                "Content-Type: application/octet-stream",
                "Content-ID: <part1@mail.com>",
                "",
                "abc123",
                "--xyz--",
                "");

        MailMessageConverter converter = new MailMessageConverter();
        BodyPart bodyPart = converter.handlePart(mimeMessage(rawMessage));

        assertEquals("(<part1@mail.com>)", bodyPart.getContent());
    }

    @Test
    public void testBinaryPartWithFileName() throws Exception {
        String rawMessage = String.join("\r\n",
                "From: foo@mail.com",
                "To: bar@mail.com",
                "Subject: Binary body",
                "MIME-Version: 1.0",
                "Content-Type: multipart/mixed; boundary=xyz",
                "",
                "--xyz",
                "Content-Type: application/octet-stream; name=data.bin",
                "Content-Disposition: attachment; filename=data.bin",
                "",
                "abc123",
                "--xyz--",
                "");

        MailMessageConverter converter = new MailMessageConverter();
        BodyPart bodyPart = converter.handlePart(mimeMessage(rawMessage));

        assertEquals("data.bin", bodyPart.getContent());
    }

    @Test
    public void testParseContentTypeFoldedLines() throws IOException {
        String ls = System.lineSeparator();
        assertEquals("multipart/mixed", parseContentType("multipart/mixed;" + ls + " boundary=\"X\""));
    }

    @Test
    public void testParseContentTypeFoldedLinesWithTrailingWhitespace() throws IOException {
        String ls = System.lineSeparator();
        assertEquals("multipart/mixed", parseContentType("multipart/mixed; " + ls + " boundary=\"X\""));
    }

    @Test
    public void testParseContentTypeFoldedLinesWithMultipleTrailingSpaces() throws IOException {
        String ls = System.lineSeparator();
        assertEquals("multipart/mixed", parseContentType("multipart/mixed;  " + ls + " boundary=\"X\""));
    }
}
