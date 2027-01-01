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

import java.lang.reflect.Array;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import jakarta.annotation.Nonnull;
import jakarta.annotation.Nullable;
import org.citrusframework.report.ReportMasker;
import org.citrusframework.util.json.JsonStringBuilder;
import org.citrusframework.util.yaml.YamlStringBuilder;

import static java.util.Objects.nonNull;
import static java.util.Optional.ofNullable;
import static java.util.stream.Collectors.joining;
import static org.citrusframework.TestActionResult.START_TIME_FORMAT;
import static org.citrusframework.TestResult.RESULT.FAILURE;
import static org.citrusframework.TestResult.RESULT.SKIP;
import static org.citrusframework.TestResult.RESULT.SUCCESS;

/**
 * Class representing test results (failed, successful, skipped)
 *
 */
public final class TestResult {

    /**
     * Actual result
     */
    private final RESULT result;

    /**
     * Name of the test
     */
    private final String testName;

    /**
     * Fully qualified class name of the test
     */
    private final String className;

    /**
     * Optional test parameters
     */
    private final Map<String, Object> parameters = new LinkedHashMap<>();

    /**
     * Failure cause
     */
    private @Nullable Throwable cause;

    /**
     * Error message
     */
    private @Nullable String errorMessage;

    /**
     * Failure stack trace
     */
    private @Nullable String failureStack;

    /**
     * Failure type information
     */
    private @Nullable String failureType;

    /**
     * Name of the failed test action
     */
    private @Nullable String failedActionName;

    /**
     * Path of the failed test action
     */
    private @Nullable String failedActionPath;

    private @Nullable TestSourceLocation sourceLocation;

    /**
     * Time when the test started
     */
    private @Nullable Instant startTime;

    /**
     * Execution duration
     */
    private @Nullable Duration duration;

    /**
     * Create new test result for successful execution.
     */
    public static TestResult success(String name, String className) {
        return new TestResult(SUCCESS, name, className);
    }

    /**
     * Create new test result with parameters for successful execution.
     */
    public static TestResult success(String name, String className, Map<String, Object> parameters) {
        return new TestResult(SUCCESS, name, className)
                .withParameters(parameters);
    }

    /**
     * Create new test result for skipped test.
     */
    public static TestResult skipped(String name, String className) {
        return new TestResult(SKIP, name, className);
    }

    /**
     * Create new test result with parameters for skipped test.
     */
    public static TestResult skipped(String name, String className, @Nonnull Map<String, Object> parameters) {
        return new TestResult(SKIP, name, className)
                .withParameters(parameters);
    }

    /**
     * Create new test result for failed execution.
     */
    public static TestResult failed(String name, String className, @Nullable Throwable cause) {
        return new TestResult(FAILURE, name, className)
                .withCause(cause)
                .withErrorMessage(ofNullable(cause).map(Throwable::getMessage).orElse(""));
    }

    /**
     * Create new test result for failed execution.
     */
    public static TestResult failed(String name, String className, @Nonnull String errorMessage) {
        return new TestResult(FAILURE, name, className)
                .withErrorMessage(errorMessage);
    }

    /**
     * Create new test result with parameters for failed execution.
     */
    public static TestResult failed(String name, String className, @Nullable Throwable cause, @Nonnull Map<String, Object> parameters) {
        return new TestResult(FAILURE, name, className)
                .withParameters(parameters)
                .withCause(cause)
                .withErrorMessage(ofNullable(cause).map(Throwable::getMessage).orElse(""));
    }

    /**
     * Constructor with only the required arguments.
     */
    TestResult(RESULT result, String testName, String className) {
        this.result = result;
        this.testName = testName;
        this.className = className;
    }

    public boolean isSuccess() {
        return SUCCESS.equals(result);
    }

    public boolean isFailed() {
        return FAILURE.equals(result);
    }

    public boolean isSkipped() {
        return SKIP.equals(result);
    }

    public String getResult() {
        return result.name();
    }

    public String getTestName() {
        return testName;
    }

    public String getClassName() {
        return className;
    }

    public Map<String, Object> getParameters() {
        return parameters;
    }

    @Nullable
    public Throwable getCause() {
        return cause;
    }

    @Nullable
    public String getErrorMessage() {
        return errorMessage;
    }

    @Nullable
    public String getFailureStack() {
        return failureStack;
    }

    public TestResult withFailureStack(String failureStack) {
        this.failureStack = failureStack;
        return this;
    }

    @Nullable
    public String getFailureType() {
        return failureType;
    }

    public TestResult withFailureType(String failureType) {
        this.failureType = failureType;
        return this;
    }

    @Nullable
    public String getFailedActionName() {
        return failedActionName;
    }

    @Nullable
    public String getFailedActionPath() {
        return failedActionPath;
    }

    public TestResult withFailedAction(String name, String path) {
        this.failedActionName = name;
        this.failedActionPath = path;
        return this;
    }

    public TestResult withFailedAction(String name, String path, TestSourceLocation sourceLocation) {
        this.failedActionName = name;
        this.failedActionPath = path;
        this.sourceLocation = sourceLocation;
        return this;
    }

    @Nullable
    public TestSourceLocation getSourceLocation() {
        return sourceLocation;
    }

    public TestResult withSourceLocation(TestSourceLocation sourceLocation) {
        this.sourceLocation = sourceLocation;
        return this;
    }

    /**
     * Creates an independent copy of this result, including its failure details and parameters.
     * Mutable metadata such as start time, duration and the failed action are copied to the new instance.
     * Parameter values that are maps, collections or arrays are copied one level deep, so mutating
     * the original value does not leak into the copy. Any other value is shared as-is and is expected
     * to be immutable.
     */
    public TestResult copy() {
        TestResult copy = new TestResult(result, testName, className);
        parameters.forEach((name, value) -> copy.parameters.put(name, copyParameterValue(value)));
        copy.cause = cause;
        copy.errorMessage = errorMessage;
        copy.failureStack = failureStack;
        copy.failureType = failureType;
        copy.failedActionName = failedActionName;
        copy.failedActionPath = failedActionPath;
        copy.sourceLocation = sourceLocation;
        copy.startTime = startTime;
        copy.duration = duration;
        return copy;
    }

    private static Object copyParameterValue(Object value) {
        if (value instanceof Map<?, ?> map) {
            return new HashMap<>(map);
        }
        if (value instanceof Collection<?> collection) {
            return new ArrayList<>(collection);
        }
        if (value != null && value.getClass().isArray()) {
            int length = Array.getLength(value);
            Object copy = Array.newInstance(value.getClass().getComponentType(), length);
            System.arraycopy(value, 0, copy, 0, length);
            return copy;
        }
        return value;
    }

    /**
     * Gets the time when the test started, or null when the test did not start or the time is not known.
     */
    @Nullable
    public Instant getStartTime() {
        return startTime;
    }

    /**
     * Sets the time when the test started, with a precision of milliseconds.
     */
    public TestResult withStartTime(Instant startTime) {
        this.startTime = startTime == null ? null : startTime.truncatedTo(ChronoUnit.MILLIS);
        return this;
    }

    @Nullable
    public Duration getDuration() {
        return duration;
    }

    public TestResult withDuration(Duration duration) {
        this.duration = duration;
        return this;
    }

    private TestResult withParameters(Map<String, Object> parameters) {
        this.parameters.putAll(parameters);
        return this;
    }

    private TestResult withCause(Throwable cause) {
        this.cause = cause;
        return this;
    }

    private TestResult withErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
        return this;
    }

    @Override
    public String toString() {
        var builder = new StringBuilder()
                .append(getClass().getSimpleName())
                .append("[")
                .append("testName=").append(testName);

        if (className != null) {
            builder.append(", className=").append(className);
        }

        if (!parameters.isEmpty()) {
            builder.append(", parameters=[")
                    .append(parameters.entrySet().stream()
                            .map(entry -> entry.getKey() + "=" + entry.getValue())
                            .collect(joining(", ")))
                    .append("]");
        }

        builder.append(", result=").append(result);

        if (cause != null) {
            builder.append(", cause=").append(cause);
        }

        if (errorMessage != null) {
            builder.append(", errorMessage=").append(errorMessage);
        }

        if (failureStack != null) {
            builder.append(", failureStack=").append(failureStack);
        }

        if (failureType != null) {
            builder.append(", failureType=").append(failureType);
        }

        if (sourceLocation != null) {
            builder.append(", sourceLocation=").append(sourceLocation);
        }

        if (nonNull(startTime)) {
            builder.append(", startTime=").append(START_TIME_FORMAT.format(startTime));
        }

        if (nonNull(duration)) {
            builder.append(", duration=").append(duration.toMillis()).append("ms");
        }

        return builder.append("]")
                .toString();
    }

    public String toJson() {
        return toJson(ReportMasker.NONE);
    }

    /**
     * Writes the result with values that the given masker has masked.
     */
    public String toJson(ReportMasker masker) {
        var builder = new JsonStringBuilder()
                .withObject()
                .withPropertyEscaped("name", masker.text(testName));

        if (className != null) {
            builder.withPropertyEscaped("className", className);
        }

        if (!parameters.isEmpty()) {
            builder.withProperty("parameters")
                   .withArray(masker.values(parameters));
        }

        builder.withProperty("result", result.name());

        if (cause != null) {
            builder.withPropertyEscaped("cause", masker.cause(cause));
        }

        if (errorMessage != null) {
            builder.withPropertyEscaped("errorMessage", masker.text(errorMessage));
        }

        if (failureStack != null) {
            builder.withPropertyEscaped("failureStack", masker.stack(failureStack, cause));
        }

        if (failureType != null) {
            builder.withPropertyEscaped("failureType", failureType);
        }

        if (failedActionName != null && failedActionPath != null) {
            builder.withProperty("failedAction")
                    .withObject()
                        .withPropertyEscaped("name", failedActionName)
                        .withPropertyEscaped("path", failedActionPath)
                    .closeObject();
        }

        if (sourceLocation != null) {
            builder.withPropertyEscaped("sourceLocation", sourceLocation.toString());
        }

        if (nonNull(startTime)) {
            builder.withProperty("startTime", START_TIME_FORMAT.format(startTime));
        }

        if (nonNull(duration)) {
            builder.withProperty("duration", duration.toMillis());
        }

        return builder.closeObject().toString();
    }

    public String toYaml() {
        return toYaml(ReportMasker.NONE);
    }

    /**
     * Writes the result with values that the given masker has masked.
     */
    public String toYaml(ReportMasker masker) {
        var builder = new YamlStringBuilder()
                .withPropertyEscaped("name", masker.text(testName));

        if (className != null) {
            builder.withProperty("className", className);
        }

        if (!parameters.isEmpty()) {
            builder.withObject("parameters").withProperties(masker.values(parameters)).closeObject();
        }

        builder.withProperty("result", result.name());

        if (cause != null) {
            builder.withPropertyBlockStyle("cause", masker.cause(cause));
        }

        if (errorMessage != null) {
            builder.withPropertyBlockStyle("errorMessage", masker.text(errorMessage));
        }

        if (failureStack != null) {
            builder.withProperty("failureStack", masker.stack(failureStack, cause));
        }

        if (failureType != null) {
            builder.withProperty("failureType", failureType);
        }

        if (failedActionName != null && failedActionPath != null) {
            builder.withObject("failedAction")
                    .withPropertyEscaped("name", failedActionName)
                    .withPropertyEscaped("path", failedActionPath)
                    .closeObject();
        }

        if (sourceLocation != null) {
            builder.withProperty("sourceLocation", sourceLocation.toString());
        }

        if (nonNull(startTime)) {
            builder.withProperty("startTime", START_TIME_FORMAT.format(startTime));
        }

        if (nonNull(duration)) {
            builder.withProperty("duration", duration.toMillis());
        }

        return builder.toString();
    }

    /**
     * Possible test results
     */
    public enum RESULT {SUCCESS, FAILURE, SKIP}
}
