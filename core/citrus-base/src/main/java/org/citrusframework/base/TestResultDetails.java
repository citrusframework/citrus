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

package org.citrusframework.base;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.citrusframework.TestResult;
import org.citrusframework.log.DefaultLogModifier;
import org.citrusframework.log.LogModifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Adds the failure details and the test parameters to a test result as text that is safe to report: secrets are masked
 * and the size is limited. Never throws, so it cannot hide the outcome of the test.
 */
final class TestResultDetails {

    private static final Logger logger = LoggerFactory.getLogger(TestResultDetails.class);

    static final int MAX_FAILURE_STACK_BYTES = 64 * 1024;
    static final int MAX_PARAMETER_LENGTH = 1024;

    private static final String STACK_TRUNCATED = "\n... (truncated) ...\n";
    private static final String PARAMETER_TRUNCATED = "... (truncated)";

    private final LogModifier logModifier;

    TestResultDetails(LogModifier logModifier) {
        this.logModifier = logModifier != null ? logModifier : new DefaultLogModifier();
    }

    /**
     * Adds type and stack trace of the failure cause. Keeps the values that the result already has.
     */
    void addFailureDetails(TestResult result) {
        Throwable cause = result.getCause();
        if (!result.isFailed() || cause == null) {
            return;
        }

        if (result.getFailureType() == null) {
            result.withFailureType(cause.getClass().getName());
        }

        if (result.getFailureStack() == null) {
            try {
                String stack = limitStack(maskStack(cause).stripTrailing());
                if (!stack.isEmpty()) {
                    result.withFailureStack(stack);
                }
            } catch (Exception | Error e) {
                logger.debug("Unable to add the stack trace to the test result", e);
            }
        }
    }

    /**
     * Adds the given test parameters. Keeps the parameters that the result already has.
     */
    void addParameters(TestResult result, Map<String, Object> parameters) {
        if (result.getParameters().isEmpty()) {
            Map<String, Object> values = new LinkedHashMap<>();
            parameters.forEach((name, value) -> values.put(name, toParameterText(name, value)));
            result.getParameters().putAll(values);
        }
    }

    /**
     * Masks each message as a whole, so the modifier recognizes structured content such as JSON, and then the stack trace
     * line by line. Masking all lines at once would remove the stack frames that follow a secret.
     */
    private String maskStack(Throwable cause) {
        StringWriter writer = new StringWriter();
        cause.printStackTrace(new PrintWriter(writer, true));
        String stack = writer.toString();

        for (String message : messagesOf(cause)) {
            String masked = logModifier.mask(message);
            if (!message.equals(masked)) {
                stack = stack.replace(message, String.valueOf(masked));
            }
        }

        return stack.lines().map(logModifier::mask).map(String::valueOf).collect(Collectors.joining("\n"));
    }

    /**
     * Messages of the given failure, its causes and its suppressed exceptions. The longest message comes first,
     * because a message often contains the message of its cause.
     */
    private static List<String> messagesOf(Throwable failure) {
        Set<Throwable> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        Deque<Throwable> open = new ArrayDeque<>(List.of(failure));
        while (!open.isEmpty()) {
            Throwable current = open.pop();
            if (seen.add(current)) {
                if (current.getCause() != null) {
                    open.push(current.getCause());
                }
                if (current.getSuppressed() != null) {
                    Arrays.stream(current.getSuppressed()).forEach(open::push);
                }
            }
        }

        return seen.stream()
                .map(Throwable::getLocalizedMessage)
                .filter(Objects::nonNull)
                .filter(message -> !message.isEmpty())
                .distinct()
                .sorted(Comparator.comparingInt(String::length).reversed())
                .toList();
    }

    /**
     * Removes the middle of a stack trace that is too long. The root cause is at the end, so the end is kept, too.
     */
    private static String limitStack(String stack) {
        byte[] bytes = stack.getBytes(StandardCharsets.UTF_8);
        if (bytes.length <= MAX_FAILURE_STACK_BYTES) {
            return stack;
        }

        int available = MAX_FAILURE_STACK_BYTES - STACK_TRUNCATED.length();
        int headEnd = available / 4 * 3;
        int tailStart = bytes.length - (available - headEnd);
        while (isInsideCharacter(bytes[headEnd])) {
            headEnd--;
        }
        while (isInsideCharacter(bytes[tailStart])) {
            tailStart++;
        }

        return new String(bytes, 0, headEnd, StandardCharsets.UTF_8) + STACK_TRUNCATED
                + new String(bytes, tailStart, bytes.length - tailStart, StandardCharsets.UTF_8);
    }

    private static boolean isInsideCharacter(byte utf8) {
        return (utf8 & 0xC0) == 0x80;
    }

    private String toParameterText(String name, Object value) {
        try {
            String text = maskParameter(name, Objects.toString(String.valueOf(value)));
            if (text.length() <= MAX_PARAMETER_LENGTH) {
                return text;
            }

            int end = MAX_PARAMETER_LENGTH - PARAMETER_TRUNCATED.length();
            return text.substring(0, Character.isHighSurrogate(text.charAt(end - 1)) ? end - 1 : end) + PARAMETER_TRUNCATED;
        } catch (Exception | Error e) {
            logger.debug("Unable to read the value of test parameter '{}'", name, e);
            return "<not available: %s>".formatted(e.getClass().getName());
        }
    }

    /**
     * Masks the whole value when the parameter name is a masked keyword, else the secrets within the value.
     */
    private String maskParameter(String name, String value) {
        String prefix = name + "=";
        String probe = prefix + "value";
        String maskedProbe = String.valueOf(logModifier.mask(probe));
        if (!probe.equals(maskedProbe)) {
            return withoutPrefix(maskedProbe, prefix);
        }

        // the value alone is recognized as JSON, XML or YAML, and together with its name as plain key and value text
        return withoutPrefix(String.valueOf(logModifier.mask(prefix + logModifier.mask(value))), prefix);
    }

    private static String withoutPrefix(String text, String prefix) {
        return text.startsWith(prefix) ? text.substring(prefix.length()) : text;
    }
}
