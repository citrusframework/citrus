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

package org.citrusframework.report;

import java.net.URLDecoder;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.citrusframework.log.CitrusLogSettings;
import org.citrusframework.log.DefaultLogModifier;
import org.citrusframework.log.LogMessageModifier;
import org.citrusframework.log.LogModifier;
import org.citrusframework.message.Message;
import org.citrusframework.util.IsJsonPredicate;
import org.citrusframework.util.IsXmlPredicate;
import org.citrusframework.util.IsYamlPredicate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Masks the secrets in the values of a report with a {@link LogModifier}. It masks single values and not the finished
 * report, so the report stays valid, and never changes the messages and exceptions the values come from.
 * <p>
 * A log modifier recognizes a secret by its name, so a value that has a name is masked together with that name.
 * A value that cannot be masked is replaced as a whole. Never throws.
 */
public final class ReportMasker {

    private static final Logger logger = LoggerFactory.getLogger(ReportMasker.class);

    /** Writes all values as they are */
    public static final ReportMasker NONE = new ReportMasker(null, false);

    /** Put before a line that must not be mistaken for the start of a JSON, XML or YAML document */
    private static final String TEXT_PREFIX = "> ";

    /** Put after a value that has been cut before it is masked again */
    private static final String TRUNCATED = "... (truncated)";

    /** User info after two slashes, also with a password that should have been encoded. Never a port with a path behind it. */
    private static final Pattern URI_USER_INFO = Pattern.compile("//(?:[^/?#:]*:(?!\\d+(?:[/?#]|$))[^?#&]*|[^/?#]*)@");

    /** User info in a URI without slashes, such as camel:ftp:user:password@host */
    private static final Pattern OPAQUE_URI_USER_INFO = Pattern.compile("^([^:/?#]+:)(?!//)[^/?#]*@");

    /** Name and value of a URI parameter. A Camel RAW() value can hold the separator. */
    private static final Pattern URI_PARAMETER = Pattern.compile(
            "(?<=[?&#])([^?&#=]+)=(RAW\\(.*?\\)(?=&|$)|RAW\\{.*?}(?=&|$)|[^&]*)");

    private final LogModifier logModifier;
    private final boolean enabled;
    private boolean failureLogged;

    /**
     * Creates a masker that uses the given log modifier, or the default log modifier when there is none.
     */
    public ReportMasker(LogModifier logModifier) {
        this(logModifier != null ? logModifier : new DefaultLogModifier(), true);
    }

    private ReportMasker(LogModifier logModifier, boolean enabled) {
        this.logModifier = logModifier;
        this.enabled = enabled;
    }

    /**
     * Masks free text such as an error message.
     */
    public String text(String text) {
        return masked(text, () -> maskText(text));
    }

    /**
     * Masks the output of a process. In contrast to {@link #text(String)} a secret in one line does not remove the
     * lines that follow, unless the output is a JSON, XML or YAML document.
     */
    public String output(String output) {
        return masked(output, () -> maskLines(isDocument(output) ? mask(output) : output));
    }

    /**
     * Masks the text of a message payload.
     */
    public String payload(String payload) {
        return masked(payload, () -> maskPayload(payload));
    }

    /**
     * Masks a value that has a name. The whole value is masked when the name identifies a secret, else the secrets
     * within the value.
     * @return the masked text, or the given value when there is nothing to mask
     */
    public Object value(String name, Object value) {
        return masked(value, () -> {
            String prefix = name + "=";
            String probe = prefix + "value";
            String maskedProbe = mask(probe);
            if (!probe.equals(maskedProbe)) {
                return withoutPrefix(maskedProbe, prefix);
            }

            String text = String.valueOf(value);
            // a secret that has been cut has no end, so the modifier would remove the marker with it
            String masked = text.endsWith(TRUNCATED)
                    ? maskText(text.substring(0, text.length() - TRUNCATED.length())) + TRUNCATED
                    : maskText(text);
            return text.equals(masked) ? value : masked;
        });
    }

    /**
     * Masks the user info and the parameters of the given URI, the parameters by their name.
     */
    public String uri(String uri) {
        return masked(uri, () -> {
            if (!CitrusLogSettings.isLogModifierEnabled()) {
                return uri;
            }

            String mask = Matcher.quoteReplacement(CitrusLogSettings.getLogMaskValue());
            String masked = URI_USER_INFO.matcher(uri).replaceAll("//" + mask + "@");
            masked = OPAQUE_URI_USER_INFO.matcher(masked).replaceAll("$1" + mask + "@");
            return URI_PARAMETER.matcher(masked).replaceAll(parameter -> Matcher.quoteReplacement(
                    parameter.group(1) + "=" + value(decode(parameter.group(1)), parameter.group(2))));
        });
    }

    private static String decode(String parameterName) {
        try {
            return URLDecoder.decode(parameterName, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return parameterName;
        }
    }

    /**
     * Masks all values by their name.
     */
    public Map<String, Object> values(Map<String, Object> values) {
        if (!enabled) {
            return values;
        }

        Map<String, Object> masked = new LinkedHashMap<>();
        values.forEach((name, value) -> masked.put(name, value(name, value)));
        return masked;
    }

    /**
     * Description of the given failure with masked secrets.
     */
    public String cause(Throwable cause) {
        if (!enabled) {
            return cause.toString();
        }

        return masked("", () -> maskText(maskMessage(cause.toString(), cause)));
    }

    /**
     * Masks the stack trace of the given failure and keeps the stack frames that follow a secret.
     */
    public String stack(String stack, Throwable cause) {
        return masked(stack, () -> maskLines(maskMessage(stack, cause)));
    }

    /**
     * Masks the message headers. Uses the header masking of the log modifier when it has one.
     */
    public Map<String, Object> headers(Message message) {
        Map<String, Object> headers = message.getHeaders();
        if (!enabled || !(logModifier instanceof LogMessageModifier messageModifier)) {
            return values(headers);
        }

        Map<String, Object> modified;
        try {
            modified = messageModifier.maskHeaders(message);
        } catch (Exception | StackOverflowError e) {
            logFailure(e);
            modified = null;
        }

        Map<String, Object> masked = new LinkedHashMap<>();
        for (Map.Entry<String, Object> header : headers.entrySet()) {
            String name = header.getKey();
            if (modified == null) {
                masked.put(name, header.getValue() == null ? null : CitrusLogSettings.getLogMaskValue());
            } else if (header.getValue() == null) {
                masked.put(name, null);
            } else if (modified.containsKey(name)) {
                Object value = modified.get(name);
                masked.put(name, Objects.equals(value, header.getValue()) ? value(name, value) : value);
            }
        }
        return masked;
    }

    /**
     * Masks the header data of the given message.
     */
    public List<String> headerData(Message message) {
        return message.getHeaderData().stream().map(this::payload).toList();
    }

    /**
     * Masks the payload of the given message, unless it is binary.
     * @param content the payload of the message as text
     */
    public String payload(Message message, String content) {
        return isBinary(message, content) ? content : payload(content);
    }

    /**
     * Masks the payload of the given message, unless it is binary.
     * @param content the payload of the message as bytes
     */
    public byte[] payload(Message message, byte[] content) {
        if (!enabled) {
            return content;
        }

        Charset charset = StandardCharsets.UTF_8;
        String text;
        try {
            text = charset.newDecoder().decode(ByteBuffer.wrap(content)).toString();
        } catch (CharacterCodingException e) {
            // maps each byte to one character, so all other bytes stay as they are
            charset = StandardCharsets.ISO_8859_1;
            text = new String(content, charset);
        }

        String masked = payload(message, text);
        return text.equals(masked) ? content : masked.getBytes(charset);
    }

    private static boolean isBinary(Message message, String content) {
        return content != null && !(message.getPayload() instanceof String)
                && content.chars().anyMatch(c -> c < ' ' && c != '\n' && c != '\r' && c != '\t' && c != '\f');
    }

    /**
     * The message is masked on its own first, so the modifier recognizes a message in JSON, XML or YAML.
     */
    private String maskMessage(String text, Throwable cause) {
        String message = cause == null ? null : cause.getLocalizedMessage();
        return message == null || message.isEmpty() ? text : text.replace(message, maskText(message));
    }

    private String maskPayload(String payload) {
        String start = payload.stripLeading();
        if (start.startsWith("{") || start.startsWith("[") || start.startsWith("<")) {
            return mask(payload);
        }

        return maskText(payload);
    }

    /**
     * Masks the text as a whole and then each line, because the first line decides which format the modifier assumes.
     */
    private String maskText(String text) {
        return maskLines(mask(text));
    }

    private String maskLines(String text) {
        return Arrays.stream(text.split("\n", -1))
                .map(line -> line.isBlank() ? line : withoutPrefix(mask(TEXT_PREFIX + mask(line)), TEXT_PREFIX))
                .collect(Collectors.joining("\n"));
    }

    private String mask(String text) {
        return text.isEmpty() ? text : Objects.requireNonNull(logModifier.mask(text), "Log modifier returned no text");
    }

    private static boolean isDocument(String text) {
        return IsXmlPredicate.getInstance().test(text)
                || IsJsonPredicate.getInstance().test(text)
                || IsYamlPredicate.getInstance().test(text);
    }

    private static String withoutPrefix(String text, String prefix) {
        return text.startsWith(prefix) ? text.substring(prefix.length()) : text;
    }

    @SuppressWarnings("unchecked")
    private <T> T masked(T value, Supplier<T> masking) {
        if (!enabled || value == null) {
            return value;
        }

        try {
            return masking.get();
        } catch (Exception | StackOverflowError e) {
            logFailure(e);
            return (T) CitrusLogSettings.getLogMaskValue();
        }
    }

    /** Logs the first failure only, and without its message, which can contain the value */
    private void logFailure(Throwable failure) {
        if (!failureLogged) {
            failureLogged = true;
            logger.warn("Unable to mask all values of the report, so these values are left out: {}", failure.getClass().getName());
        }
    }
}
