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

package org.citrusframework.base.report;

import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import javax.xml.transform.Source;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamSource;

import org.citrusframework.message.Message;
import org.citrusframework.message.MessageHeaders;
import org.citrusframework.report.ReportMasker;

/**
 * A message and its masked form in the report. Shows whether a value that was read from the message is a secret, although
 * it has lost the name that identifies it.
 */
final class MaskedMessage {

    private final ReportMasker masker;
    /** Null when the message cannot be compared */
    private String content;
    private String maskedContent;
    private boolean nothingMasked;

    MaskedMessage(Message message, ReportMasker masker) {
        this.masker = masker;
        try {
            if (!canBeReadOnlyOnce(message)) {
                String payload = payloadOf(message);
                String maskedPayload = payload.isEmpty() ? "" : masker.payload(message, payload);
                maskedContent = text(maskedPayload, masker.headers(message), masker.headerData(message));
                content = text(payload, message.getHeaders(), message.getHeaderData());
                nothingMasked = content.equals(maskedContent);
            }
        } catch (RuntimeException | StackOverflowError e) {
            TestActionDetails.logFailure(e);
        }
    }

    /**
     * Tells if the given value is in the message, but not in the masked message. A value that is masked only in part is
     * not hidden, for example a whole payload with a password in it. When the message cannot be compared, each value can be
     * a secret of the message.
     */
    boolean hides(String name, String value) {
        if (value.isBlank() || nothingMasked) {
            return false;
        }

        return content == null
                || content.contains(value) && !maskedContent.contains(String.valueOf(masker.value(name, value)));
    }

    /** The test still needs such a payload. A source or a message that keeps its content gives a new stream each time. */
    private static boolean canBeReadOnlyOnce(Message message) {
        Object payload = message.getPayload();
        if (payload instanceof StreamSource source) {
            return source.getReader() == source.getReader() && source.getInputStream() == source.getInputStream();
        }

        return (payload instanceof InputStream || payload instanceof Reader || payload instanceof Source && !(payload instanceof DOMSource))
                && message.getPayload() == payload;
    }

    private static String payloadOf(Message message) {
        Object payload = message.getPayload();
        if (payload == null) {
            return "";
        }

        return payload instanceof InputStream || payload instanceof byte[]
                ? new String(message.getPayload(byte[].class), StandardCharsets.UTF_8)
                : String.valueOf(message.getPayload(String.class));
    }

    /** Leaves out the headers that Citrus generates, because their numbers can have the digits of a short secret. */
    private static String text(String payload, Map<String, Object> headers, List<String> headerData) {
        Stream<Object> values = headers.entrySet().stream()
                .filter(header -> !header.getKey().startsWith(MessageHeaders.MESSAGE_PREFIX))
                .map(Map.Entry::getValue);
        return Stream.concat(Stream.of(payload), Stream.concat(values, headerData.stream()))
                .map(String::valueOf)
                .collect(Collectors.joining("\n"));
    }
}
