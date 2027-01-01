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

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.citrusframework.api.actions.camel.CamelCliCmdSendActionBuilder;
import org.citrusframework.camel.cli.CamelCliTransientException;
import org.citrusframework.context.TestContext;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.jbang.ProcessAndOutput;
import org.citrusframework.message.DefaultMessage;
import org.citrusframework.message.Message;
import org.citrusframework.spi.Resource;
import org.citrusframework.util.StringUtils;
import org.citrusframework.validation.ValidationProcessor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Camel CLI send command.
 */
public class CamelCmdSendAction extends AbstractCamelCliAction {

    /** Logger */
    private static final Logger logger = LoggerFactory.getLogger(CamelCmdSendAction.class);

    /** Camel integration name */
    private final String integrationName;

    /** Send timeout */
    private final String timeout;

    /** Message headers */
    private final List<String> headers;

    /** Body content */
    private final String body;

    /** Body content as file resource */
    private final Resource bodyResource;

    /** Infrastructure service to connect to */
    private final String infra;

    /** Endpoint to invoke */
    private final String endpoint;

    /** Endpoint URI to invoke */
    private final String endpointUri;

    /** Camel CLI command arguments */
    private final List<String> args;

    /** Wait for reply */
    private final boolean reply;

    /** Name of the test variable that stores the reply message body */
    private final String replyVar;

    /** Expected reply message body */
    private final String expectedReply;

    /** Expected reply message body as file resource */
    private final Resource expectedReplyResource;

    /** Custom reply message validation */
    private final ValidationProcessor replyValidationProcessor;

    /**
     * Default constructor.
     */
    public CamelCmdSendAction(CamelCmdSendAction.Builder builder) {
        super("cmd-send", builder);
        this.integrationName = builder.integrationName;
        this.timeout = builder.timeout;
        this.headers = builder.headers;
        this.body = builder.body;
        this.bodyResource = builder.bodyResource;
        this.infra = builder.infra;
        this.endpoint = builder.endpoint;
        this.endpointUri = builder.endpointUri;
        this.args = builder.args;
        this.replyVar = builder.replyVar;
        this.expectedReply = builder.expectedReply;
        this.expectedReplyResource = builder.expectedReplyResource;
        this.replyValidationProcessor = builder.replyValidationProcessor;
        this.reply = builder.reply || isReplyRequired();
    }

    @Override
    public void doExecute(TestContext context) {
        List<String> commandArgs = new ArrayList<>();

        if (StringUtils.hasText(integrationName)) {
            String resolvedName = CamelIntegrationName.resolveContextName(
                    context.replaceDynamicContentInString(integrationName), context);
            logger.info("Camel CLI cmd sending message to integration '%s'".formatted(resolvedName));
            commandArgs.add(resolvedName);
        } else {
            logger.info("Camel CLI cmd sending message to current Camel integration");
        }

        commandArgs.add("--timeout");
        commandArgs.add(context.replaceDynamicContentInString(timeout));

        for (String header : headers) {
            commandArgs.add("--header");
            commandArgs.add(context.replaceDynamicContentInString(header));
        }

        if (StringUtils.hasText(body)) {
            commandArgs.add("--body");
            commandArgs.add(context.replaceDynamicContentInString(body));
        } else if (bodyResource != null) {
            commandArgs.add("--body");
            commandArgs.add("file:" + bodyResource.location());
        }

        if (StringUtils.hasText(infra)) {
            commandArgs.add("--infra");
            commandArgs.add(infra);
        }

        if (StringUtils.hasText(endpoint)) {
            commandArgs.add("--endpoint");
            commandArgs.add(endpoint);
        }

        if (StringUtils.hasText(endpointUri)) {
            commandArgs.add("--uri");
            commandArgs.add(endpointUri);
        }

        if (reply) {
            commandArgs.add("--reply");
        }

        if (!args.isEmpty()) {
            commandArgs.addAll(context.resolveDynamicValuesInList(args));
        }

        if (isReplyRequired()) {
            handleReply(sendAndReadReply(commandArgs), context);
        } else {
            ProcessAndOutput pao = sendCommand(commandArgs);

            if (reply) {
                logger.info("Received reply from Camel CLI send command:%n%s".formatted(pao.getOutput()));
            }
        }

        logger.info("Successfully sent message to Camel integration via Camel CLI");
    }

    /**
     * Checks if the test needs access to the reply message body.
     */
    private boolean isReplyRequired() {
        return replyVar != null || expectedReply != null || expectedReplyResource != null || replyValidationProcessor != null;
    }

    /**
     * Runs the send command and reads the reply message body. The command output is meant to be read by humans,
     * so the Camel CLI saves the reply to a temporary file instead.
     */
    private String sendAndReadReply(List<String> commandArgs) {
        Path replyFile = null;
        try {
            replyFile = Files.createTempFile("citrus-camel-reply-", ".json");
            commandArgs.add("--reply-file");
            commandArgs.add(replyFile.toAbsolutePath().toString());

            ProcessAndOutput pao = sendCommand(commandArgs);

            String content = Files.readString(replyFile);
            if (content.isBlank()) {
                throw new CitrusRuntimeException("Missing reply for Camel CLI send command: '%s'".formatted(pao.getOutput()));
            }

            return CamelCliReply.readBody(content);
        } catch (IOException e) {
            throw new CitrusRuntimeException("Failed to read reply of Camel CLI send command", e);
        } finally {
            deleteReplyFile(replyFile);
        }
    }

    private static void deleteReplyFile(Path replyFile) {
        if (replyFile == null) {
            return;
        }

        try {
            Files.deleteIfExists(replyFile);
        } catch (IOException e) {
            logger.warn("Failed to delete temporary Camel CLI reply file '%s'".formatted(replyFile), e);
        }
    }

    /**
     * Saves and verifies the reply message body.
     */
    private void handleReply(String replyBody, TestContext context) {
        logger.info("Received reply from Camel CLI send command:%n%s".formatted(replyBody));

        if (replyVar != null) {
            context.setVariable(context.replaceDynamicContentInString(replyVar), replyBody);
        }

        Message replyMessage = new DefaultMessage(replyBody);
        if (replyValidationProcessor != null) {
            replyValidationProcessor.validate(replyMessage, context);
        }

        if (expectedReply != null) {
            CamelCliReply.validate(replyMessage, expectedReply, context);
        } else if (expectedReplyResource != null) {
            CamelCliReply.validate(replyMessage, expectedReplyResource, context);
        }
    }

    /**
     * Runs the Camel CLI send command. Restarts the command on transient Camel CLI failures, e.g. when the
     * Camel integration does not pick up the send action in time or when the status information of the running
     * integration cannot be read. Other failures are not retried.
     * <p>
     * Note: a send timeout may also be reported when the Camel integration processes the send action slower than
     * the timeout. In that case the restart delivers the message a second time.
     */
    private ProcessAndOutput sendCommand(List<String> commandArgs) {
        int maxRestarts = getCommandRestarts();
        int restarts = 0;
        while (true) {
            try {
                return camelCli().send(commandArgs.toArray(new String[0]));
            } catch (CamelCliTransientException e) {
                if (restarts >= maxRestarts) {
                    throw e;
                }

                restarts++;
                logger.warn("Failed to send message via Camel CLI command - restarting command (retry %d/%d):%n\t camel cmd send %s%n%s"
                        .formatted(restarts, maxRestarts, String.join(" ", commandArgs), e.getMessage()));
            }
        }
    }

    /**
     * Action builder.
     */
    public static final class Builder extends AbstractCamelCliAction.Builder<CamelCmdSendAction, Builder>
            implements CamelCliCmdSendActionBuilder<CamelCmdSendAction, Builder> {

        private String integrationName;
        private String timeout = "20000";
        private final List<String> headers = new ArrayList<>();
        private String body;
        private Resource bodyResource;
        private String infra;
        private String endpoint;
        private String endpointUri;
        private final List<String> args = new ArrayList<>();
        private boolean reply;
        private String replyVar;
        private String expectedReply;
        private Resource expectedReplyResource;
        private ValidationProcessor replyValidationProcessor;

        @Override
        public Builder integration(String name) {
            this.integrationName = name;
            return this;
        }

        @Override
        public Builder timeout(long timeout) {
            this.timeout = Long.toString(timeout);
            return this;
        }

        @Override
        public Builder timeout(String timeout) {
            this.timeout = timeout;
            return this;
        }

        @Override
        public Builder header(String name, String value) {
            this.headers.add("%s=%s".formatted(name, value));
            return this;
        }

        @Override
        public Builder headers(Map<String, String> values) {
            values.forEach((k, v) -> this.headers.add(String.format("%s=%s", k, v)));
            return this;
        }

        @Override
        public Builder body(String body) {
            this.body = body;
            return this;
        }

        @Override
        public Builder body(Resource body) {
            this.bodyResource = body;
            return this;
        }

        @Override
        public Builder infra(String service) {
            this.infra = service;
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
        public Builder reply(boolean reply) {
            this.reply = reply;
            return this;
        }

        @Override
        public Builder saveReply(String variable) {
            this.replyVar = variable;
            return this;
        }

        @Override
        public Builder verifyReply(String expected) {
            this.expectedReply = expected;
            return this;
        }

        @Override
        public Builder verifyReply(Resource expected) {
            this.expectedReplyResource = expected;
            return this;
        }

        @Override
        public Builder verifyReply(ValidationProcessor validationProcessor) {
            this.replyValidationProcessor = validationProcessor;
            return this;
        }

        @Override
        public CamelCmdSendAction doBuild() {
            return new CamelCmdSendAction(this);
        }
    }
}
