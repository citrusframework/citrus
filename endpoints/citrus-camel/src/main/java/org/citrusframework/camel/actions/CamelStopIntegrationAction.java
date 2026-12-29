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

import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.citrusframework.api.actions.camel.CamelIntegrationStopActionBuilder;
import org.citrusframework.camel.cli.CamelCliSettings;
import org.citrusframework.context.TestContext;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.jbang.ProcessAndOutput;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Stops given Camel integration with Camel CLI tooling.
 */
public class CamelStopIntegrationAction extends AbstractCamelCliAction {

    /** Logger */
    private static final Logger logger = LoggerFactory.getLogger(CamelStopIntegrationAction.class);

    private static final long DEFAULT_STOP_TIMEOUT = 60000L;

    private final String integrationName;
    private final boolean waitForStoppedState;
    private final long stopTimeout;

    public CamelStopIntegrationAction(Builder builder) {
        super("stop", builder);

        this.integrationName = builder.integrationName;
        this.waitForStoppedState = builder.waitForStoppedState;
        this.stopTimeout = builder.stopTimeout;
    }

    @Override
    public void doExecute(TestContext context) {
        String name = context.replaceDynamicContentInString(integrationName);

        markStoppedByTest(context, name);

        if (context.getVariables().containsKey(CamelIntegrationExitWatcher.CONTEXT_VARIABLE)) {
            CamelIntegrationExitWatcher watcher = context.getVariable(
                    CamelIntegrationExitWatcher.CONTEXT_VARIABLE, CamelIntegrationExitWatcher.class);
            if (name.equals("*")) {
                watcher.unwatchAll();
            } else {
                watcher.unwatch(name);
            }
        }

        if (name.equals("*")) {
            logger.info("Stopping all Camel integrations ...");
            camelCli().stop();
            logger.info("Stopped all Camel integrations");
        } else {
            logger.info("Stopping Camel integration '%s' ...".formatted(name));

            Long pid;
            String pidKey = "%s:%s".formatted(name, CamelRunTestVariables.PID.suffix());
            String processKeyPrefix = "%s:%s".formatted(name, CamelRunTestVariables.PROCESS.suffix());
            if (context.getVariables().containsKey(pidKey)) {
                pid = context.getVariable(pidKey, Long.class);
            } else {
                pid = findIntegrationByName(name);
                if (pid == null) {
                    logger.info("Camel integration '{}' not found - may have already exited", name);
                    return;
                }
            }

            camelCli().stop(pid);

            String processKey = "%s:%d".formatted(processKeyPrefix, pid);
            if (context.getVariables().containsKey(processKey)) {
                ProcessAndOutput pao = context.getVariable(processKey, ProcessAndOutput.class);
                if (pao.getProcess().isAlive()) {
                    List<Long> descendants = pao.getDescendants();
                    for (Long descendantPid : descendants) {
                        camelCli().stop(descendantPid);
                        logger.info("Stopped Camel integration '%s' (%s - %s)".formatted(name, pid, descendantPid));
                    }
                }
            }

            if (waitForStoppedState) {
                waitForStoppedState(pid, name);
            }

            logger.info("Stopped Camel integration '%s' (%s)".formatted(name, pid));
        }
    }

    /**
     * Marks the resources of the stopped Camel integrations as stopped by the test, so the report does
     * not show an intentionally stopped integration as crashed. The resources are marked before the
     * integration is stopped, so they are marked even when stopping fails.
     * @param context the current test context
     * @param name the name of the integration to stop or {@code *} for all integrations
     */
    private static void markStoppedByTest(TestContext context, String name) {
        for (Entry<String, Object> variable : context.getVariables().entrySet()) {
            if (variable.getKey().endsWith(CamelIntegrationResource.CONTEXT_VARIABLE_SUFFIX)
                    && variable.getValue() instanceof CamelIntegrationResource resource
                    && ("*".equals(name) || name.equals(resource.getName()))) {
                resource.markStoppedByTest();
            }
        }
    }

    private void waitForStoppedState(Long pid, String name) {
        ProcessHandle.of(pid).ifPresent(handle -> {
            try {
                handle.onExit().get(stopTimeout, TimeUnit.MILLISECONDS);
            } catch (TimeoutException e) {
                throw new CitrusRuntimeException(
                        "Camel integration '%s' (pid %d) did not stop within %d ms".formatted(name, pid, stopTimeout));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new CitrusRuntimeException(
                        "Interrupted while waiting for Camel integration '%s' (pid %d) to stop".formatted(name, pid), e);
            } catch (ExecutionException e) {
                // process exited, which is what we wanted
            }
        });
    }

    private Long findIntegrationByName(String name) {
        List<Map<String, String>> running = camelCli().getAll();
        String normalizedName = CamelIntegrationName.normalize(name);

        return running.stream()
                .filter(props -> hasProcessId(props) && name.equals(props.get("name")))
                .map(props -> Long.valueOf(props.get("pid")))
                .findFirst()
                .or(() -> running.stream()
                        .filter(props -> hasProcessId(props)
                                && normalizedName.equals(CamelIntegrationName.normalize(props.get("name"))))
                        .map(props -> Long.valueOf(props.get("pid")))
                        .findFirst())
                .orElse(null);
    }

    private static boolean hasProcessId(Map<String, String> props) {
        String pid = props.get("pid");
        return pid != null && !pid.isBlank();
    }

    public String getIntegrationName() {
        return integrationName;
    }

    public boolean isWaitForStoppedState() {
        return waitForStoppedState;
    }

    public long getStopTimeout() {
        return stopTimeout;
    }

    /**
     * Action builder.
     */
    public static final class Builder extends AbstractCamelCliAction.Builder<CamelStopIntegrationAction, Builder>
            implements CamelIntegrationStopActionBuilder<CamelStopIntegrationAction, Builder> {

        private String integrationName = "*";
        private boolean waitForStoppedState = CamelCliSettings.isWaitForStoppedState();
        private long stopTimeout = DEFAULT_STOP_TIMEOUT;

        @Override
        public Builder integration(String name) {
            this.integrationName = name;
            return this;
        }

        @Override
        public Builder integrationName(String name) {
            this.integrationName = name;
            return this;
        }

        public Builder waitForStoppedState(boolean enabled) {
            this.waitForStoppedState = enabled;
            return this;
        }

        public Builder stopTimeout(long timeout) {
            this.stopTimeout = timeout;
            return this;
        }

        @Override
        public CamelStopIntegrationAction doBuild() {
            return new CamelStopIntegrationAction(this);
        }
    }
}
