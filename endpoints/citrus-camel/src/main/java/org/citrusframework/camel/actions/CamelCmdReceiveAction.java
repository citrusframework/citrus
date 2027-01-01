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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import org.citrusframework.api.actions.camel.CamelCliCmdReceiveActionBuilder;
import org.citrusframework.camel.CamelSettings;
import org.citrusframework.camel.cli.CamelCliSettings;
import org.citrusframework.context.TestContext;
import org.citrusframework.exceptions.ActionTimeoutException;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.jbang.ProcessAndOutput;
import org.citrusframework.message.DefaultMessage;
import org.citrusframework.message.Message;
import org.citrusframework.util.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import static org.citrusframework.jbang.JBangSupport.OK_EXIT_CODE;

/**
 * Camel CLI receive command.
 */
public class CamelCmdReceiveAction extends AbstractCamelCliAction {

    /** Logger */
    private static final Logger logger = LoggerFactory.getLogger(CamelCmdReceiveAction.class);

    private static final Logger CAMEL_JBANG_LOG = LoggerFactory.getLogger("CAMEL_JBANG_CMD_RECEIVE_LOGS");

    /** Camel integration name */
    private final String integrationName;

    /** Endpoint to invoke */
    private final String endpoint;

    /** Endpoint URI to invoke */
    private final String endpointUri;

    /** Filter messages based on this expression */
    private final String grep;

    /** Return messages newer than a relative duration */
    private final String since;

    /** The number of messages from the end to show */
    private final int tail;

    /** Should use Json output and verify */
    private final boolean jsonOutput;

    /** Camel CLI command arguments */
    private final List<String> args;

    /** Polling configuration */
    private final int maxAttempts;
    private final long delayBetweenAttempts;

    private final boolean printLogs;
    private final boolean stopOnErrorStatus;

    /**
     * Default constructor.
     */
    public CamelCmdReceiveAction(CamelCmdReceiveAction.Builder builder) {
        super("cmd-receive", builder);
        this.integrationName = builder.integrationName;
        this.endpoint = builder.endpoint;
        this.endpointUri = builder.endpointUri;
        this.args = builder.args;
        this.grep = builder.grep;
        this.since = builder.since;
        this.tail = builder.tail;
        this.jsonOutput = builder.jsonOutput;
        this.maxAttempts = builder.maxAttempts;
        this.delayBetweenAttempts = builder.delayBetweenAttempts;
        this.printLogs = builder.printLogs;
        this.stopOnErrorStatus = builder.stopOnErrorStatus;
    }

    @Override
    public void doExecute(TestContext context) {
        List<String> commandArgs = new ArrayList<>();

        String resolvedName = integrationName;
        if (StringUtils.hasText(integrationName)) {
            resolvedName = CamelIntegrationName.resolveContextName(
                    context.replaceDynamicContentInString(integrationName), context);
            logger.info("Camel CLI cmd receiving message from integration '%s'".formatted(resolvedName));
            commandArgs.add(resolvedName);
        } else {
            logger.info("Camel CLI cmd receiving message from current Camel integration");
        }

        if (StringUtils.hasText(endpoint)) {
            commandArgs.add("--endpoint");
            commandArgs.add(endpoint);
        }

        if (StringUtils.hasText(endpointUri)) {
            commandArgs.add("--uri");
            commandArgs.add(endpointUri);
        }

        if (!StringUtils.hasText(endpoint) && !StringUtils.hasText(endpointUri)
                && args.stream().noneMatch(arg -> arg.equals("--endpoint") || arg.startsWith("--endpoint=")
                        || arg.equals("--uri") || arg.startsWith("--uri=")
                        || arg.equals("--action") || arg.startsWith("--action="))) {
            // Recent Camel CLI versions default to a status table instead of receiving messages
            commandArgs.add("--endpoint=*");
        }

        if (StringUtils.hasText(grep)) {
            commandArgs.add("--grep=" + grep);
        }

        if (StringUtils.hasText(since)) {
            commandArgs.add("--since");
            commandArgs.add(since);
        }

        commandArgs.add("--tail");
        commandArgs.add(String.valueOf(tail));

        if (args.stream().noneMatch(arg -> arg.equals("--follow") || arg.startsWith("--follow="))) {
            // Follow explicitly: recent Camel CLI versions only follow on an interactive terminal,
            // otherwise the command exits after dumping existing messages and misses later ones
            commandArgs.add("--follow");
        }

        if (jsonOutput) {
            commandArgs.add("--output=json");
            commandArgs.add("--compact=false");
            commandArgs.add("--pretty");
        }

        if (!args.contains("--logging-color") && args.stream().noneMatch(it -> it.startsWith("--logging-color"))) {
            // disable logging colors by default
            commandArgs.add("--logging-color=false");
        }

        if (!args.isEmpty()) {
            commandArgs.addAll(context.resolveDynamicValuesInList(args));
        }

        ProcessAndOutput pao = null;
        try {
            long startTime = System.currentTimeMillis();
            pao = camelCli().receive(commandArgs.toArray(new String[0]));
            logger.info("Receive messages from Camel CLI receive command ...");

            String log;
            int maxRestarts = getCommandRestarts();
            int restarts = 0;
            for (int i = 0; i < maxAttempts; ) {
                if (!pao.getProcess().isAlive()) {
                    int exitValue = pao.getProcess().exitValue();
                    if (exitValue != OK_EXIT_CODE) {
                        logger.warn("Failed to receive message via Camel CLI command:%n\t camel cmd receive %s%n%s"
                                .formatted(String.join(" ", commandArgs), pao.getOutput()));

                        if (restarts < maxRestarts) {
                            restarts++;
                            logger.warn("Restarting Camel CLI receive command (retry %d/%d) - hoping to recover from a transient CLI failure"
                                    .formatted(restarts, maxRestarts));

                            pao = camelCli().receive(restartArgs(commandArgs, startTime));
                            continue;
                        }

                        throw new CitrusRuntimeException("Error while receiving messages via Camel CLI: '%s' Exit code: %d"
                                .formatted(pao.getOutput(), exitValue));
                    }
                }

                log = pao.getOutput();

                if (printLogs) {
                    CAMEL_JBANG_LOG.info(log);
                }

                boolean verified = false;
                if (jsonOutput) {
                    if (log.contains("\"message\": {")) {
                        verified = true;
                        storeMessageFromLog(log, resolvedName, context);
                    }
                } else if (log.contains("Received Message:")) {
                    verified = true;
                }

                if (verified) {
                    logger.info("Verified Camel receive command - received at least one message matching the criteria - All values OK!");
                    return;
                }

                if (log.contains("STACK-TRACE") && stopOnErrorStatus) {
                    throw new CitrusRuntimeException("Error while receiving messages via Camel CLI - detected error state in Camel receive operation");
                }

                if (restarts < maxRestarts && isIntegrationNotFound(log)) {
                    restarts++;
                    logger.warn("Camel CLI receive command did not find running Camel integration '%s' - restarting command (retry %d/%d)"
                            .formatted(integrationName, restarts, maxRestarts));

                    pao.getProcess().destroy();
                    pao = camelCli().receive(commandArgs.toArray(new String[0]));
                    continue;
                }

                i++;

                logger.warn("Waiting for Camel message '{}' - retry in {} ms", integrationName, delayBetweenAttempts);

                try {
                    Thread.sleep(delayBetweenAttempts);
                } catch (InterruptedException e) {
                    logger.warn("Interrupted while waiting for Camel message", e);
                }
            }

            throw new ActionTimeoutException((maxAttempts * delayBetweenAttempts),
                    new CitrusRuntimeException(String.format("Failed to verify Camel receive command '%s' - " +
                            "has not received message with matching '%s' after %d attempts", integrationName, Optional.ofNullable(grep).orElse("any message"), maxAttempts)));
        } finally {
            if (pao != null && pao.getProcess().isAlive()) {
                pao.getProcess().destroy();
            }
        }
    }

    /**
     * Builds the command arguments for a restart of the Camel CLI receive command. When the command is configured to
     * receive only new messages (tail 0) the message that has been received in the meantime would be skipped by the
     * restarted command. In this case the restart reads all messages received since the action has been started.
     * The time window includes a grace period, because the Camel CLI computes the window on its own startup
     * (see {@link CamelCliSettings#getReceiveRestartGracePeriod()}).
     */
    private String[] restartArgs(List<String> commandArgs, long startTime) {
        List<String> restartArgs = new ArrayList<>(commandArgs);

        boolean hasSince = commandArgs.stream().anyMatch(it -> it.equals("--since") || it.startsWith("--since="));
        if (tail == 0 && !hasSince) {
            int tailIndex = restartArgs.indexOf("--tail");
            long sinceSeconds = (System.currentTimeMillis() - startTime + CamelCliSettings.getReceiveRestartGracePeriod() + 999) / 1000;

            restartArgs.set(tailIndex + 1, "-1");
            restartArgs.add(tailIndex + 2, "--since");
            restartArgs.add(tailIndex + 3, String.valueOf(sinceSeconds));
        }

        return restartArgs.toArray(new String[0]);
    }

    /**
     * Checks the Camel CLI receive command output for the situation where the command did not find the running
     * Camel integration on startup. The Camel CLI then never enables the message receiving on the integration and keeps
     * waiting for messages that never arrive.
     */
    private boolean isIntegrationNotFound(String log) {
        return StringUtils.hasText(integrationName)
                && log.contains("Waiting for messages")
                && !log.contains("Starting to receive messages from existing Camel");
    }

    private void storeMessageFromLog(String log, String name, TestContext context) {
        String[] messages = log.trim().split("^\\s+$");
        if (messages.length > 0) {
            // Store last message
            String message = messages[messages.length - 1];
            if (!message.startsWith("{") && message.contains("{")) {
                // Remove plain text content - usually something like 'Waiting for messages ...'
                message = message.substring(message.indexOf("{"));
            }

            String messageName = name + ".message";
            logger.info("Storing last message '{}' received from Camel integration '{}'", messageName, name);

            Message msg = new DefaultMessage(message);
            context.getMessageStore()
                    .storeMessage(messageName, msg);
            context.getMessageStore()
                    .storeMessage(name + "." + Optional.ofNullable(endpoint).orElse(endpointUri), msg);
        }
    }

    /**
     * Action builder.
     */
    public static final class Builder extends AbstractCamelCliAction.Builder<CamelCmdReceiveAction, Builder>
            implements CamelCliCmdReceiveActionBuilder<CamelCmdReceiveAction, Builder> {

        private String integrationName;
        private String endpoint;
        private String endpointUri;
        private String grep;
        private String since;
        private int tail = 0;
        private boolean jsonOutput;
        private final List<String> args = new ArrayList<>();

        private int maxAttempts = CamelSettings.getMaxAttempts();
        private long delayBetweenAttempts = CamelSettings.getDelayBetweenAttempts();

        private boolean printLogs = CamelSettings.isPrintLogs();
        private boolean stopOnErrorStatus = true;

        @Override
        public Builder integration(String name) {
            this.integrationName = name;
            return this;
        }

        @Override
        public Builder endpoint(String endpoint) {
            this.endpoint = endpoint;
            return this;
        }

        @Override
        public Builder endpointUri(String uri) {
            this.endpointUri = uri;
            return this;
        }

        @Override
        public Builder withArg(String arg) {
            this.args.add(arg);
            return this;
        }

        @Override
        public Builder withArg(String name, String value) {
            this.args.add(name);
            this.args.add(value);
            return this;
        }

        @Override
        public Builder withArgs(String... args) {
            this.args.addAll(Arrays.asList(args));
            return this;
        }

        @Override
        public Builder loggingColor(boolean enabled) {
            this.withArg("--logging-color=%s".formatted(enabled));
            return this;
        }

        @Override
        public Builder jsonOutput(boolean enabled) {
            this.jsonOutput = enabled;
            return this;
        }

        @Override
        public Builder grep(String filter) {
            this.grep = filter;
            return this;
        }

        @Override
        public Builder since(String duration) {
            this.since = duration;
            return this;
        }

        @Override
        public Builder tail(int numberOfMessages) {
            this.tail = numberOfMessages;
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
        public Builder printLogs(boolean printLogs) {
            this.printLogs = printLogs;
            return this;
        }

        @Override
        public Builder stopOnErrorStatus(boolean stopOnErrorStatus) {
            this.stopOnErrorStatus = stopOnErrorStatus;
            return this;
        }

        @Override
        public CamelCmdReceiveAction doBuild() {
            return new CamelCmdReceiveAction(this);
        }
    }
}
