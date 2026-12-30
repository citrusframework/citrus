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

package org.citrusframework;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import org.citrusframework.TestResult.RESULT;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.util.json.JsonStringBuilder;
import org.citrusframework.message.Message;
import org.citrusframework.report.ReportMasker;
import org.citrusframework.util.yaml.YamlStringBuilder;

import static java.util.Objects.nonNull;

public class TestActionResult {

    /** ISO-8601 in UTC, always with milliseconds */
    static final DateTimeFormatter START_TIME_FORMAT = new DateTimeFormatterBuilder().appendInstant(3).toFormatter();

    private final String name;
    private final String path;

    private RESULT status;
    private Instant startTime;
    private Duration duration;

    private List<TestActionDetail> details = List.of();

    private String error;

    private String expected;
    private String actual;
    private String validator;

    private final List<TestActionResult> actions = new ArrayList<>();
    private final List<TestActionResult> iterations = new ArrayList<>();

    private Message message;

    public TestActionResult(String name, String path) {
        this.name = name;
        this.path = path;
    }

    public String getName() {
        return name;
    }

    public String getPath() {
        return path;
    }

    /**
     * Sets the status of the action, or null when it is not known.
     */
    public void setStatus(RESULT status) {
        this.status = status;
    }

    /**
     * Gets the status of the action, or null when it is not known.
     */
    public RESULT getStatus() {
        return status;
    }

    /**
     * Sets the time when the action started, with a precision of milliseconds. An action that did not run has none.
     */
    public void setStartTime(Instant startTime) {
        this.startTime = startTime == null ? null : startTime.truncatedTo(ChronoUnit.MILLIS);
    }

    public Instant getStartTime() {
        return startTime;
    }

    /**
     * Sets how long the action ran. An action that did not run, or that still runs, has no duration.
     */
    public void setDuration(Duration duration) {
        this.duration = duration;
    }

    public Duration getDuration() {
        return duration;
    }

    /**
     * Sets the facts about what the action did, in the order to show them.
     */
    public void setDetails(List<TestActionDetail> details) {
        this.details = List.copyOf(details);
    }

    public List<TestActionDetail> getDetails() {
        return details;
    }

    public void setError(String error) {
        this.error = error;
    }

    public String getError() {
        return error;
    }

    public boolean isSuccess() {
        return !isFailed() && !isSkipped();
    }

    public boolean isFailed() {
        return error != null || status == RESULT.FAILURE;
    }

    public boolean isSkipped() {
        return status == RESULT.SKIP;
    }

    public void setExpected(String expected) {
        this.expected = expected;
    }

    public String getExpected() {
        return expected;
    }

    public void setActual(String actual) {
        this.actual = actual;
    }

    public String getActual() {
        return actual;
    }

    public void setValidator(String validator) {
        this.validator = validator;
    }

    public String getValidator() {
        return validator;
    }

    public void addAction(TestActionResult result) {
        this.actions.add(result);
    }

    public void setActions(List<TestActionResult> actions) {
        this.actions.addAll(actions);
    }

    public List<TestActionResult> getActions() {
        return actions;
    }

    public String toJson() {
        return toJson(ReportMasker.NONE);
    }

    /**
     * Writes the action with values that the given masker has masked.
     */
    public String toJson(ReportMasker masker) {
        var builder = new JsonStringBuilder()
                .withObject()
                .withPropertyEscaped("name", name)
                .withPropertyEscaped("path", path);

        if (nonNull(status)) {
            builder.withProperty("status", status.name());
        }

        if (nonNull(startTime)) {
            builder.withProperty("startTime", START_TIME_FORMAT.format(startTime));
        }

        if (nonNull(duration)) {
            builder.withProperty("duration", duration.toMillis());
        }

        if (nonNull(error)) {
            builder.withPropertyEscaped("error", masker.text(error));
        }

        if (!details.isEmpty()) {
            builder.withProperty("details")
                    .withArray()
                    .append(details.stream()
                                .map(detail -> new JsonStringBuilder()
                                        .withObject()
                                        .withPropertyEscaped("name", detail.getName())
                                        .withPropertyEscaped("value", maskedValue(detail, masker))
                                        .closeObject().toString())
                                .collect(Collectors.joining(",")))
                    .closeArray();
        }

        if (nonNull(message)) {
            builder.withProperty("message")
                    .withObject()
                        .withProperty("headers")
                        .withArray(masker.headers(message))
                        .withProperty("headerData")
                        .withArray(masker.headerData(message)
                                .stream()
                                .map(String::getBytes)
                                .map(Base64.getEncoder()::encodeToString)
                                .toList())
                        .withProperty("payload", getPayloadBase64(message, masker))
                    .closeObject();
        }

        if (!actions.isEmpty()) {
            builder.withProperty("actions")
                    .withArray()
                    .append(actions.stream()
                                .map(action -> action.toJson(masker))
                                .collect(Collectors.joining(",")))
                    .closeArray();
        }

        if (!iterations.isEmpty()) {
            builder.withProperty("iterations")
                    .withArray()
                    .append(iterations.stream()
                                .map(action -> action.toJson(masker))
                                .collect(Collectors.joining(",")))
                    .closeArray();
        }

        if (nonNull(expected)) {
            builder.withPropertyEscaped("expected", masker.payload(expected));
        }

        if (nonNull(actual)) {
            builder.withPropertyEscaped("actual", masker.payload(actual));
        }

        if (nonNull(validator)) {
            builder.withPropertyEscaped("validator", masker.text(validator));
        }

        return builder.closeObject().toString();
    }

    public String toYaml() {
        return toYaml(ReportMasker.NONE);
    }

    /**
     * Writes the action with values that the given masker has masked.
     */
    public String toYaml(ReportMasker masker) {
        var builder = new YamlStringBuilder()
                .withPropertyEscaped("name", name)
                .withPropertyEscaped("path", path);

        if (nonNull(status)) {
            builder.withProperty("status", status.name());
        }

        if (nonNull(startTime)) {
            builder.withProperty("startTime", START_TIME_FORMAT.format(startTime));
        }

        if (nonNull(duration)) {
            builder.withProperty("duration", duration.toMillis());
        }

        if (nonNull(error)) {
            builder.withPropertyBlockStyle("error", masker.text(error));
        }

        if (!details.isEmpty()) {
            builder.withObject("details")
                    .withArray()
                    .append(details.stream()
                                .map(detail -> new YamlStringBuilder()
                                        .withPropertyEscaped("name", detail.getName())
                                        .withPropertyEscaped("value", maskedValue(detail, masker))
                                        .toString())
                                .toList())
                    .closeArray()
                .closeObject();
        }

        if (nonNull(message)) {
            builder.withObject("message")
                    .withObject("headers")
                        .withArray()
                            .withProperties(masker.headers(message))
                        .closeArray()
                    .closeObject()
                    .withArray("headerData", masker.headerData(message)
                            .stream()
                            .map(String::getBytes)
                            .map(Base64.getEncoder()::encodeToString)
                            .toList())
                    .withPropertyBlockStyle("payload", masker.payload(message, message.getPayload(String.class)))
                    .closeObject();
        }

        if (!actions.isEmpty()) {
            builder.withObject("actions")
                    .withArray()
                    .append(actions.stream().map(action -> action.toYaml(masker)).toList())
                    .closeArray()
                .closeObject();
        }

        if (!iterations.isEmpty()) {
            builder.withObject("iterations")
                    .withArray()
                    .append(iterations.stream().map(action -> action.toYaml(masker)).toList())
                    .closeArray()
                .closeObject();
        }

        if (nonNull(expected)) {
            builder.withPropertyBlockStyle("expected", masker.payload(expected));
        }

        if (nonNull(actual)) {
            builder.withPropertyBlockStyle("actual", masker.payload(actual));
        }

        if (nonNull(validator)) {
            builder.withPropertyBlockStyle("validator", masker.text(validator));
        }

        return builder.toString();
    }

    private static String maskedValue(TestActionDetail detail, ReportMasker masker) {
        return String.valueOf(masker.detail(detail.getName(), detail.getValue()));
    }

    private static String getPayloadBase64(Message message, ReportMasker masker) {
        try {
            return Optional.ofNullable(message.getPayload(byte[].class))
                    .map(payload -> masker.payload(message, payload))
                    .map(Base64.getEncoder()::encodeToString)
                    .orElse("");
        } catch (CitrusRuntimeException e) {
            return Optional.ofNullable(message.getPayload(String.class))
                    .map(s -> masker.payload(message, s))
                    .map(s -> s.getBytes(StandardCharsets.UTF_8))
                    .map(Base64.getEncoder()::encodeToString)
                    .orElse("");
        }
    }

    public void addIteration(TestActionResult iteration) {
        iterations.add(iteration);
    }

    public List<TestActionResult> getIterations() {
        return iterations;
    }

    public void setIterations(List<TestActionResult> iterations) {
        this.iterations.addAll(iterations);
    }

    public void setMessage(Message message) {
        this.message = message;
    }

    public Message getMessage() {
        return message;
    }
}
