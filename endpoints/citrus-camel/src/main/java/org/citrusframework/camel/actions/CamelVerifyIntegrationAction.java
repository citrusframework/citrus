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

import org.citrusframework.api.actions.camel.CamelIntegrationVerifyActionBuilder;
import org.citrusframework.camel.CamelSettings;
import org.citrusframework.context.TestContext;
import org.citrusframework.exceptions.ActionTimeoutException;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.jbang.ProcessAndOutput;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Verifies Camel integration via Camel CLI. Checks route for running/stopped state and optionally waits for a log message to be present.
 * Raises errors when either the Camel integration is not in expected state or the log message is not available.
 * Both operations are automatically retried for a given amount of attempts.
 */
public class CamelVerifyIntegrationAction extends AbstractCamelCliAction {

    private static final Logger INTEGRATION_STATUS_LOG = LoggerFactory.getLogger("INTEGRATION_STATUS");
    private static final Logger INTEGRATION_LOG = LoggerFactory.getLogger("INTEGRATION_LOGS");

    /** Logger */
    private static final Logger logger = LoggerFactory.getLogger(CamelVerifyIntegrationAction.class);

    private final String integrationName;

    private final String logMessage;
    private final int maxAttempts;
    private final long delayBetweenAttempts;

    private final String phase;
    private final boolean printLogs;

    private final boolean stopOnErrorStatus;

    /**
     * Default constructor.
     */
    public CamelVerifyIntegrationAction(Builder builder) {
        super("verify", builder);

        this.integrationName = builder.integrationName;
        this.phase = builder.phase;
        this.logMessage = builder.logMessage;
        this.maxAttempts = builder.maxAttempts;
        this.delayBetweenAttempts = builder.delayBetweenAttempts;
        this.printLogs = builder.printLogs;
        this.stopOnErrorStatus = builder.stopOnErrorStatus;
    }

    @Override
    public void doExecute(TestContext context) {
        String name = context.replaceDynamicContentInString(integrationName);

        logger.info("Verify Camel integration '%s' ...".formatted(name));

        Long pid = verifyRouteStatus(name, context.replaceDynamicContentInString(phase), context);

        if (logMessage != null) {
            verifyRouteLogs(pid, name, context.replaceDynamicContentInString(logMessage.trim()), context);
        }

        logger.info("Successfully verified Camel integration '%s'".formatted(name));
    }

    private void verifyRouteLogs(Long pid, String name, String message, TestContext context) {
        if (printLogs) {
            INTEGRATION_LOG.info("Waiting for Camel integration '{}' to log message", name);
        }

        String log;
        int offset = 0;

        ProcessAndOutput pao;
        String processKey = "%s:%s:%d".formatted(name, CamelRunTestVariables.PROCESS.suffix(), pid);
        if (context.getVariables().containsKey(processKey)) {
            pao = context.getVariable(processKey, ProcessAndOutput.class);
        } else {
            pao = camelCli().log(name);
        }

        for (int i = 0; i < maxAttempts; i++) {
            log = pao.getOutput();

            if (printLogs && (offset < log.length())) {
                INTEGRATION_LOG.info(log.substring(offset));
                offset = log.length();
            }

            if (log.contains(message)) {
                logger.info("Verified Camel integration logs - All values OK!");
                return;
            }

            if (!printLogs) {
                logger.warn("Waiting for Camel integration '{}' to log message - retry in {} ms", name, delayBetweenAttempts);
            }

            try {
                Thread.sleep(delayBetweenAttempts);
            } catch (InterruptedException e) {
                logger.warn("Interrupted while waiting for Camel integration logs", e);
            }
        }

        throw new ActionTimeoutException((maxAttempts * delayBetweenAttempts),
                new CitrusRuntimeException(String.format("Failed to verify Camel integration '%s' - " +
                        "has not printed message '%s' after %d attempts", name, message, maxAttempts)));
    }

    private Long verifyRouteStatus(String name, String phase, TestContext context) {
        INTEGRATION_STATUS_LOG.info("Waiting for Camel integration '{}' to be in state '{}'", name, phase);

        for (int i = 0; i < maxAttempts; i++) {
            Long pid;
            String pidKey = "%s:%s".formatted(name, CamelRunTestVariables.PID.suffix());
            String processKeyPrefix = "%s:%s".formatted(name, CamelRunTestVariables.PROCESS.suffix());
            if (context.getVariables().containsKey(pidKey)) {
                pid = context.getVariable(pidKey, Long.class);
            } else {
                pid = findIntegrationByName(name);
                context.setVariable(pidKey, pid);
            }

            if (findProcessAndVerifyStatus(pid, name, phase)) {
                return pid;
            }

            String processKey = "%s:%d".formatted(processKeyPrefix, pid);
            if (context.getVariables().containsKey(processKey)) {
                // check if process is still alive
                ProcessAndOutput pao = context.getVariable(processKey, ProcessAndOutput.class);
                if (!pao.getProcess().isAlive()) {
                    logger.info("Failed to verify Camel integration '%s' - exit code %s".formatted(name, pao.getProcess().exitValue()));
                    logger.info(pao.getOutput());

                    throw new CitrusRuntimeException(String.format("Failed to verify Camel integration '%s' - exit code %s", name, pao.getProcess().exitValue()));
                }

                // Check if there is a descendant process for the process saved in test context
                List<Long> descendants = pao.getDescendants();
                for (Long descendantPid : descendants) {
                    // seems like there is descendant pid that should be verified
                    if (findProcessAndVerifyStatus(descendantPid, name, phase)) {
                        // Update pid in test context so upcoming checks can use the descendant pid
                        context.setVariable("%s:%d".formatted(processKeyPrefix, descendantPid), pao);
                        return descendantPid;
                    }
                }
            } else {
                logger.warn("Missing process and output for '{}:process:{}'", name, pid);
            }

            logger.info("{}{}", System.lineSeparator(), camelCli().ps());
            logger.info("Waiting for Camel integration '{}' to be in state '{}'- retry in {} ms", name, phase, delayBetweenAttempts);
            try {
                Thread.sleep(delayBetweenAttempts);
            } catch (InterruptedException e) {
                logger.warn("Interrupted while waiting for Camel integration state", e);
            }
        }

        throw new ActionTimeoutException((maxAttempts * delayBetweenAttempts),
                new CitrusRuntimeException(String.format("Failed to verify Camel integration '%s' - " +
                        "is not in state '%s' after %d attempts", name, phase, maxAttempts)));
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
                .orElseThrow(() -> new CitrusRuntimeException(CamelIntegrationName.notFoundMessage(name, running)));
    }

    private static boolean hasProcessId(Map<String, String> props) {
        String pid = props.get("pid");
        return pid != null && !pid.isBlank();
    }

    private boolean findProcessAndVerifyStatus(Long pid, String name, String phase) {
        // 1st try to get Camel integration status identify by the process PID
        if (verifyStatus(pid, name, phase, camelCli().get(pid))) {
            return true;
        }

        // 2nd try to get Camel integration status identify by the process name
        if (verifyStatus(pid, name, phase, camelCli().get(CamelIntegrationName.normalize(name)))) {
            return true;
        }

        if (logger.isDebugEnabled()) {
            logger.debug("Camel integration '{}' (pid:{}) not in state '{}'", name, pid, phase);
        }

        return false;
    }

    private boolean verifyStatus(Long pid, String name, String phase, Map<String, String> properties) {
        if ((phase.equalsIgnoreCase("Stopped") && properties.isEmpty()) || (!properties.isEmpty() && properties.getOrDefault("status", "").equals(phase))) {
            logger.info("Verified Camel integration '{}' (pid:{}) state '{}' - All values OK!", name, pid, phase);
            return true;
        } else if (properties.getOrDefault("status", "").equals("Error")) {
            logger.info("Camel integration '{}' (pid:{}) is in state 'Error'", name, pid);
            if (stopOnErrorStatus) {
                throw new CitrusRuntimeException(String.format("Failed to verify Camel integration '%s' (pid:%d) - is in state 'Error'", name, pid));
            }
        }

        return false;
    }

    public String getIntegrationName() {
        return integrationName;
    }

    /**
     * Action builder.
     */
    public static final class Builder extends AbstractCamelCliAction.Builder<CamelVerifyIntegrationAction, Builder>
            implements CamelIntegrationVerifyActionBuilder<CamelVerifyIntegrationAction, Builder> {

        private String integrationName = "route";

        private String logMessage;

        private int maxAttempts = CamelSettings.getMaxAttempts();
        private long delayBetweenAttempts = CamelSettings.getDelayBetweenAttempts();

        private String phase = "Running";
        private boolean printLogs = CamelSettings.isPrintLogs();

        private boolean stopOnErrorStatus = true;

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

        @Override
        public Builder isRunning() {
            this.phase = "Running";
            return this;
        }

        @Override
        public Builder isStopped() {
            this.phase = "Stopped";
            return this;
        }

        @Override
        public Builder isInPhase(String phase) {
            this.phase = phase;
            return this;
        }

        @Override
        public Builder printLogs(boolean printLogs) {
            this.printLogs = printLogs;
            return this;
        }

        @Override
        public Builder waitForLogMessage(String logMessage) {
            this.logMessage = logMessage;
            return this;
        }

        @Override
        public Builder maxAttempts(int maxAttempts) {
            this.maxAttempts = maxAttempts;
            return this;
        }

        @Override
        public Builder delayBetweenAttempts(long delayBetweenAttempts) {
            this.delayBetweenAttempts = delayBetweenAttempts;
            return this;
        }

        @Override
        public Builder stopOnErrorStatus(boolean stopOnErrorStatus) {
            this.stopOnErrorStatus = stopOnErrorStatus;
            return this;
        }

        @Override
        public CamelVerifyIntegrationAction doBuild() {
            return new CamelVerifyIntegrationAction(this);
        }
    }
}
