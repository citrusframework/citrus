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

package org.citrusframework.testcontainers.actions;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import org.citrusframework.TestResource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.testcontainers.containers.ContainerState;

/**
 * A Testcontainers container started by a test action, exposed to the test report.
 * <p>
 * The state is read from the container on every call, so the report shows the state of the container when
 * the report is written and not when the container was started. The output is captured before the container
 * is stopped, because the output of a removed container cannot be read any more. No method ever throws.
 */
public class TestcontainersResource implements TestResource {

    /** Prefix of the test context variable that holds the resource of a started container. */
    public static final String CONTEXT_VARIABLE_PREFIX = "citrus:testcontainers-resource:";

    /** Logger */
    private static final Logger logger = LoggerFactory.getLogger(TestcontainersResource.class);

    private static final String RUNNING_STATUS = "running";
    private static final String STOPPED_BY_TEST_STATUS = "stopped by the test";
    private static final String STOPPED_STATUS = "stopped";
    private static final String UNKNOWN_STATUS = "unknown";

    private static final String CAUSED_BY_PREFIX = "Caused by:";

    private final Supplier<String> name;
    private final ContainerState container;

    private volatile boolean stoppedByTest;
    private volatile String capturedOutput;

    public TestcontainersResource(String name, ContainerState container) {
        this(container, () -> name);
    }

    TestcontainersResource(ContainerState container, Supplier<String> name) {
        this.name = name;
        this.container = container;
    }

    /**
     * Captures the output of the container before it is stopped, so the report can show the output of a
     * container that is removed when it is stopped. Stores nothing when the output cannot be read.
     */
    public void captureBeforeStop() {
        try {
            capturedOutput = container.getLogs();
        } catch (RuntimeException e) {
            logger.debug("Failed to capture the output of Testcontainers container '%s'".formatted(safeName()), e);
        }
    }

    /**
     * Marks the container as intentionally stopped by the test, so the report does not show an
     * intentionally stopped container as crashed.
     */
    public void markStoppedByTest() {
        stoppedByTest = true;
    }

    @Override
    public Kind getKind() {
        return Kind.CONTAINER;
    }

    @Override
    public String getName() {
        return read(() -> {
            String resourceName = name.get();
            if (resourceName != null && !resourceName.isBlank()) {
                return resourceName;
            }

            String containerId = container.getContainerId();
            return containerId != null && !containerId.isBlank() ? containerId : "container";
        }, "container");
    }

    @Override
    public String getId() {
        return read(() -> container.getContainerId(), null);
    }

    @Override
    public String getStatus() {
        return read(() -> {
            if (container.isRunning()) {
                return RUNNING_STATUS;
            }

            if (stoppedByTest) {
                return STOPPED_BY_TEST_STATUS;
            }

            Integer exitCode = exitCode();
            if (exitCode != null) {
                return "exited with code %d".formatted(exitCode);
            }

            return STOPPED_STATUS;
        }, UNKNOWN_STATUS);
    }

    @Override
    public String getError() {
        return read(() -> extractLastCausedBy(output()), null);
    }

    @Override
    public String getOutputTail(int lines) {
        return read(() -> String.join("\n", tail(output(), lines)), "");
    }

    @Override
    public String getOutput() {
        return read(this::output, "");
    }

    /**
     * Reads the output of the container. The output captured before the container was stopped is used when
     * present, because the output of a removed container cannot be read any more.
     */
    private String output() {
        String captured = capturedOutput;
        String output = captured != null ? captured : container.getLogs();
        return output != null ? output : "";
    }

    private Integer exitCode() {
        var containerInfo = container.getContainerInfo();
        var state = containerInfo != null ? containerInfo.getState() : null;
        return state != null ? state.getExitCode() : null;
    }

    /**
     * Extracts the text after the {@code Caused by: } prefix of the last such line in the output.
     * @param output the output of the container
     * @return the last caused by detail or {@code null} when the output has no such line
     */
    private static String extractLastCausedBy(String output) {
        if (output.isBlank()) {
            return null;
        }

        String lastCausedBy = null;
        for (String line : output.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.startsWith(CAUSED_BY_PREFIX)) {
                lastCausedBy = trimmed;
            }
        }

        if (lastCausedBy == null) {
            return null;
        }

        return lastCausedBy.substring(CAUSED_BY_PREFIX.length()).trim();
    }

    /**
     * Reduces the given output to its last lines.
     * @param output the output of the container
     * @param lines the maximum number of lines to keep
     * @return the last lines of the output, never {@code null}
     */
    private static List<String> tail(String output, int lines) {
        if (output.isBlank()) {
            return List.of();
        }

        String[] allLines = output.split("\\R");
        int tailStart = Math.max(0, allLines.length - Math.max(lines, 0));

        List<String> tail = new ArrayList<>();
        for (int i = tailStart; i < allLines.length; i++) {
            tail.add(allLines[i]);
        }
        return tail;
    }

    /**
     * Reads a value from the container. The report must be written even when the container cannot be read
     * any more, so a failing read falls back to the given value.
     */
    private <T> T read(Supplier<T> value, T fallback) {
        try {
            return value.get();
        } catch (RuntimeException e) {
            logger.debug("Failed to read the state of Testcontainers container '%s'".formatted(safeName()), e);
            return fallback;
        }
    }

    /** Fallback that never re-enters a guarded container read. */
    private String safeName() {
        try {
            String resourceName = name.get();
            return resourceName == null || resourceName.isBlank() ? "container" : resourceName;
        } catch (RuntimeException e) {
            return "container";
        }
    }
}
