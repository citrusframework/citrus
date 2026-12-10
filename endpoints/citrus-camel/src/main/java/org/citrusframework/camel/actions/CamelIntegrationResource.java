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

import java.util.function.Supplier;

import org.citrusframework.TestResource;
import org.citrusframework.jbang.ProcessAndOutput;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A Camel integration started by a test action, exposed to the test report.
 * <p>
 * The state is read from the process on every call, so the report shows the state of the integration
 * when the report is written and not when the integration was started. No method ever throws.
 */
public class CamelIntegrationResource implements TestResource {

    /** Suffix of the test context variable that holds the resource of a started Camel integration. */
    public static final String CONTEXT_VARIABLE_SUFFIX = ":citrus-resource";

    /** Logger */
    private static final Logger logger = LoggerFactory.getLogger(CamelIntegrationResource.class);

    private static final String RUNNING_STATUS = "running";
    private static final String STOPPED_BY_TEST_STATUS = "stopped by the test";
    private static final String UNKNOWN_STATUS = "unknown";

    /** Exit code of a process that has been stopped with SIGTERM. */
    private static final int SIGTERM_EXIT_CODE = 143;

    private final String name;
    private final ProcessAndOutput process;

    private volatile boolean stoppedByTest;

    public CamelIntegrationResource(String name, ProcessAndOutput process) {
        this.name = name;
        this.process = process;
    }

    /**
     * Marks the integration as intentionally stopped by the test, so the report does not show a
     * terminated integration as crashed.
     */
    public void markStoppedByTest() {
        stoppedByTest = true;
    }

    @Override
    public Kind getKind() {
        return read(() -> Kind.INTEGRATION, null);
    }

    @Override
    public String getName() {
        return read(() -> name, null);
    }

    @Override
    public String getId() {
        return read(() -> {
            Long pid = process.getProcessId();
            return pid != null ? String.valueOf(pid) : null;
        }, null);
    }

    @Override
    public String getStatus() {
        return read(() -> {
            Process integration = process.getProcess();
            if (integration.isAlive()) {
                return RUNNING_STATUS;
            }

            int exitCode = integration.exitValue();
            if (stoppedByTest && (exitCode == 0 || exitCode == SIGTERM_EXIT_CODE)) {
                return STOPPED_BY_TEST_STATUS;
            }

            return "exited with code %d".formatted(exitCode);
        }, UNKNOWN_STATUS);
    }

    @Override
    public String getError() {
        return read(() -> CamelIntegrationExitWatcher.extractLastCausedBy(process), null);
    }

    @Override
    public String getOutputTail(int lines) {
        return read(() -> String.join("\n", CamelIntegrationExitWatcher.tail(process.getOutput(), lines)), "");
    }

    @Override
    public String getOutput() {
        return read(() -> process.getOutput(), "");
    }

    /**
     * Reads a value from the integration process. The report must be written even when the process
     * cannot be read any more, so a failing read falls back to the given value.
     */
    private <T> T read(Supplier<T> value, T fallback) {
        try {
            return value.get();
        } catch (RuntimeException e) {
            logger.debug("Failed to read the state of Camel integration '%s'".formatted(name), e);
            return fallback;
        }
    }
}
