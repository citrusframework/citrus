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
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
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
 * A name that comes from the test, such as the name of a header or a variable, only has to contain a keyword of the
 * log modifier: {@code DB_SECRET_KEY} is a secret, too. A value that cannot be masked is replaced as a whole. Never throws.
 */
public final class ReportMasker {

    private static final Logger logger = LoggerFactory.getLogger(ReportMasker.class);

    /** Writes all values as they are */
    public static final ReportMasker NONE = new ReportMasker(null, Set.of(), List.of(), false);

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

    /** Text that is one URI and nothing else. Starts with at least two letters, so the drive of a file path is no scheme. */
    private static final Pattern SINGLE_URI = Pattern.compile("[A-Za-z][A-Za-z0-9+.-]+:\\S+");

    /** The URI patterns are slow on long text. The user info is at the start of a URI, so the rest is masked like text. */
    private static final int MAX_URI_LENGTH = 8192;

    private static final Pattern SEPARATORS = Pattern.compile("[^\\p{L}\\p{N}]+");

    /** Prefix of the details that show a test variable */
    private static final String VARIABLE_DETAIL_PREFIX = "variables.";

    private final LogModifier logModifier;
    private final Set<String> secrets;
    private final List<String> keywords;
    private final boolean enabled;
    private boolean failureLogged;

    /**
     * Creates a masker that uses the given log modifier, or the default log modifier when there is none.
     */
    public ReportMasker(LogModifier logModifier) {
        this(logModifier, Set.of());
    }

    /**
     * Creates a masker that also replaces secrets that are already known, wherever they are in a value that has a name.
     * @param secrets the known secrets. Secrets that are added later on are replaced, too.
     */
    public ReportMasker(LogModifier logModifier, Set<String> secrets) {
        this(logModifier != null ? logModifier : new DefaultLogModifier(), secrets, keywords(), true);
    }

    private ReportMasker(LogModifier logModifier, Set<String> secrets, List<String> keywords, boolean enabled) {
        this.logModifier = logModifier;
        this.secrets = secrets;
        this.keywords = keywords;
        this.enabled = enabled;
    }

    private static List<String> keywords() {
        return CitrusLogSettings.getLogMaskKeywords().stream()
                .map(ReportMasker::normalize)
                .filter(keyword -> !keyword.isEmpty())
                .toList();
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
     * Masks a value whose name comes from the test. The whole value is masked when the name contains a keyword, ignoring
     * case and separators, else the secrets within the value. A value that is one URI is masked like {@link #uri(String)}.
     * @return the masked text, or the given value when there is nothing to mask
     */
    public Object value(String name, Object value) {
        return masked(value, () -> maskValue(name, value, true));
    }

    /**
     * Masks a detail of a test action. The whole value is masked when the name ends with a keyword, else the secrets
     * within the value. The name of a test variable follows the rules of {@link #value(String, Object)}.
     * @param name the name of the detail, {@code variables.<name>} for a test variable
     * @return the masked text, or the given value when there is nothing to mask
     */
    public Object detail(String name, Object value) {
        if (name != null && name.startsWith(VARIABLE_DETAIL_PREFIX)) {
            return value(name.substring(VARIABLE_DETAIL_PREFIX.length()), value);
        }

        return masked(value, () -> maskValue(name, value, false));
    }

    private Object maskValue(String name, Object value, boolean nameOfTest) {
        String prefix = name + "=";
        String probe = prefix + "value";
        String maskedProbe = mask(probe);
        if (!probe.equals(maskedProbe)) {
            return withoutPrefix(maskedProbe, prefix);
        }
        if (nameOfTest && containsKeyword(name)) {
            return CitrusLogSettings.getLogMaskValue();
        }

        String text = String.valueOf(value);
        // a secret that has been cut has no end, so the modifier would remove the marker with it
        String marker = text.endsWith(TRUNCATED) ? TRUNCATED : "";
        // known secrets first, because the modifier can cut a secret in two
        String masked = replaceSecrets(text.substring(0, text.length() - marker.length()));
        if (nameOfTest && SINGLE_URI.matcher(masked).matches()) {
            int end = Math.min(masked.length(), MAX_URI_LENGTH);
            masked = maskUri(masked.substring(0, end)) + masked.substring(end);
        }
        masked = maskText(masked) + marker;
        return text.equals(masked) ? value : masked;
    }

    private boolean containsKeyword(String name) {
        if (name == null || !CitrusLogSettings.isLogModifierEnabled()) {
            return false;
        }

        String normalized = normalize(name);
        return keywords.stream().anyMatch(normalized::contains);
    }

    private static String normalize(String name) {
        return SEPARATORS.matcher(name).replaceAll("").toLowerCase(Locale.ROOT);
    }

    private String replaceSecrets(String text) {
        if (secrets.isEmpty()) {
            return text;
        }

        // a secret can be a part of another one, so the longest comes first
        List<String> longestFirst = secrets.stream()
                .sorted(Comparator.comparingInt(String::length).reversed())
                .toList();
        String replaced = text;
        for (String secret : longestFirst) {
            replaced = replaced.replace(secret, CitrusLogSettings.getLogMaskValue());
        }
        return replaced;
    }

    /**
     * Masks the user info and the parameters of the given URI, the parameters by their name.
     */
    public String uri(String uri) {
        return masked(uri, () -> maskUri(uri));
    }

    private String maskUri(String uri) {
        if (!CitrusLogSettings.isLogModifierEnabled()) {
            return uri;
        }

        String mask = Matcher.quoteReplacement(CitrusLogSettings.getLogMaskValue());
        String masked = URI_USER_INFO.matcher(uri).replaceAll("//" + mask + "@");
        masked = OPAQUE_URI_USER_INFO.matcher(masked).replaceAll("$1" + mask + "@");
        return URI_PARAMETER.matcher(masked).replaceAll(parameter -> Matcher.quoteReplacement(
                parameter.group(1) + "=" + value(decode(parameter.group(1)), parameter.group(2))));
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
