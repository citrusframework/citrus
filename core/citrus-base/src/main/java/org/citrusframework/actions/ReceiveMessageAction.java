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

package org.citrusframework.actions;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.citrusframework.CitrusSettings;
import org.citrusframework.ReceivedMessageAware;
import org.citrusframework.TestActionDetail;
import org.citrusframework.TestActionDetailsAware;
import org.citrusframework.api.actions.ReceiveActionBuilder;
import org.citrusframework.base.report.TestActionDetails;
import org.citrusframework.context.TestContext;
import org.citrusframework.endpoint.Endpoint;
import org.citrusframework.endpoint.EndpointUriBuilder;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.exceptions.ValidationException;
import org.citrusframework.message.Message;
import org.citrusframework.message.MessageAwareTestAction;
import org.citrusframework.message.MessageBuilder;
import org.citrusframework.message.MessageDirection;
import org.citrusframework.message.MessagePayload;
import org.citrusframework.message.MessagePayloadUtils;
import org.citrusframework.message.MessageProcessor;
import org.citrusframework.message.MessageSelectorBuilder;
import org.citrusframework.message.MessageType;
import org.citrusframework.message.WithPayloadBuilder;
import org.citrusframework.message.builder.DefaultPayloadBuilder;
import org.citrusframework.message.builder.FileResourcePayloadBuilder;
import org.citrusframework.base.message.builder.MessageBuilderSupport;
import org.citrusframework.base.message.builder.ReceiveMessageBuilderSupport;
import org.citrusframework.messaging.Consumer;
import org.citrusframework.messaging.SelectiveConsumer;
import org.citrusframework.spi.ReferenceResolverAware;
import org.citrusframework.util.FileUtils;
import org.citrusframework.util.TypeConverter;
import org.citrusframework.validation.DefaultMessageHeaderValidator;
import org.citrusframework.validation.HeaderValidator;
import org.citrusframework.validation.MessageValidator;
import org.citrusframework.validation.ValidationContextAdapter;
import org.citrusframework.validation.ValidationProcessor;
import org.citrusframework.validation.builder.StaticMessageBuilder;
import org.citrusframework.validation.context.DefaultMessageValidationContext;
import org.citrusframework.validation.context.HeaderValidationContext;
import org.citrusframework.validation.context.MessageValidationContext;
import org.citrusframework.validation.context.ValidationContext;
import org.citrusframework.validation.context.ValidationStatus;
import org.citrusframework.validation.context.json.JsonMessageValidationContext;
import org.citrusframework.validation.context.path.DynamicPathExpressionValidationContext;
import org.citrusframework.validation.context.xml.XmlMessageValidationContext;
import org.citrusframework.validation.context.yaml.YamlMessageValidationContext;
import org.citrusframework.variable.VariableExtractor;
import org.citrusframework.variable.dictionary.DataDictionary;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import static java.util.Objects.isNull;
import static java.util.Objects.nonNull;
import static java.util.stream.Collectors.joining;
import static org.citrusframework.CitrusSettings.getCustomValidatorStrategy;
import static org.citrusframework.message.MessageType.mapToMessageType;
import static org.citrusframework.util.StringUtils.hasText;
import static org.citrusframework.validation.CustomValidatorStrategy.EXCLUSIVE;

/**
 * This action receives messages from a service destination. Action uses a {@link org.citrusframework.endpoint.Endpoint}
 * to receive the message, this means that this action is independent of any message transport.
 * <p>
 * The received message is validated using a {@link MessageValidator} supporting expected
 * control message payload and header templates.
 *
 * @since 2008
 */
public class ReceiveMessageAction extends AbstractTestAction implements MessageAwareTestAction, ReceivedMessageAware, TestActionDetailsAware {

    /**
     * Build message selector with name value pairs
     */
    private final Map<String, Object> messageSelectorMap;

    /**
     * Select messages via message selector string
     */
    private final String messageSelector;

    private final Endpoint endpoint;

    /**
     * Message endpoint uri - either bean name or dynamic endpoint uri
     */
    private final String endpointUri;

    private final long receiveTimeout;

    /**
     * Builder constructing a control message
     */
    private final MessageBuilder messageBuilder;

    /**
     * MessageValidator responsible for message validation
     */
    private final List<MessageValidator<? extends ValidationContext>> validators;

    /**
     * Optional data dictionary that explicitly modifies message content before validation
     */
    private final DataDictionary<?> dataDictionary;

    /**
     * Callback able to additionally validate received message
     */
    private final ValidationProcessor validationProcessor;

    /**
     * List of validation contexts for this receive action
     */
    private final List<ValidationContext> validationContexts;

    /**
     * List of variable extractors responsible for creating variables from received message content
     */
    private final List<VariableExtractor> variableExtractors;

    /**
     * List of processors that handle the received message
     */
    private final List<MessageProcessor> messageProcessors;

    /**
     * List of processors that handle the control message builder
     */
    private final List<MessageProcessor> controlMessageProcessors;

    /**
     * The expected message type to arrive in this receive action.
     * This information is needed to find a proper message validator for this message
     */
    private String messageType;

    private final boolean isExplicitMessageType;

    /** Allows access to the received message for later reference */
    private volatile Message processedMessage;

    /** The message this action expects, kept for the test report */
    private volatile Message controlMessage;

    /** Class name of the validator that rejected the received message, kept for the test report */
    private volatile String failedValidator;

    private static final Logger logger = LoggerFactory.getLogger(ReceiveMessageAction.class);

    /** What the action did, kept for the test report */
    private final TestActionDetails details = new TestActionDetails();

    public ReceiveMessageAction(ReceiveMessageActionBuilder<?, ?, ?> builder) {
        super("receive", builder);

        this.endpoint = builder.getEndpoint();
        this.endpointUri = builder.getEndpointUri();
        this.receiveTimeout = builder.receiveTimeout;
        this.messageSelector = builder.messageSelector;
        this.messageSelectorMap = builder.messageSelectorMap;
        this.validators = builder.validators;
        this.validationProcessor = builder.validationProcessor;
        this.validationContexts = builder.getValidationContexts();
        this.variableExtractors = builder.getVariableExtractors();
        this.messageProcessors = builder.getMessageProcessors();

        this.messageBuilder = builder.getMessageBuilderSupport().getMessageBuilder();
        this.dataDictionary = builder.getMessageBuilderSupport().getDataDictionary();
        this.controlMessageProcessors = builder.getMessageBuilderSupport().getControlMessageProcessors();
        this.messageType = builder.getMessageBuilderSupport().getMessageType();
        this.isExplicitMessageType = builder.getMessageBuilderSupport().isExplicitMessageType();
    }

    /**
     * Method receives a message via {@link org.citrusframework.endpoint.Endpoint} instance
     * constructs a validation context and starts the message validation
     * via {@link MessageValidator}.
     */
    @Override
    public void doExecute(TestContext context) {
        details.start(context).endpoint("inbound", endpoint, endpointUri, context);

        // the messages and the validation result of a previous execution of this action must not show up in the report of this one
        processedMessage = null;
        controlMessage = null;
        failedValidator = null;

        Message receivedMessage;
        String selector = MessageSelectorBuilder.build(messageSelector, messageSelectorMap, context);

        //receive message either selected or plain with message receiver
        if (hasText(selector)) {
            receivedMessage = receiveSelected(context, selector);
        } else {
            receivedMessage = receive(context);
        }

        if (receivedMessage == null) {
            rememberControlMessage(context);

            CitrusRuntimeException messageNotAvailableException = new CitrusRuntimeException("Failed to receive message - message is not available");
            // preserve exceptions that have been raised while the receiving action was waiting for the message
            if (context.hasExceptions()) {
                CitrusRuntimeException existing = context.getExceptions().removeFirst();
                existing.addSuppressed(messageNotAvailableException);
                throw existing;
            }
            throw messageNotAvailableException;
        }

        //validate the message
        validateMessage(receivedMessage, context);
    }

    @Override
    public List<TestActionDetail> getTestActionDetails() {
        return details.get();
    }

    /**
     * Receives the message with respective message receiver implementation.
     */
    private Message receive(TestContext context) {
        Endpoint messageEndpoint = getOrCreateEndpoint(context);
        details.current().endpointName(messageEndpoint);
        long timeout = getReceiveTimeout(messageEndpoint);
        logWaiting(messageEndpoint, timeout);
        return messageEndpoint.createConsumer().receive(context, timeout);
    }

    private long getReceiveTimeout(Endpoint messageEndpoint) {
        return receiveTimeout > 0 ? receiveTimeout : messageEndpoint.getEndpointConfiguration().getTimeout();
    }

    private void logWaiting(Endpoint messageEndpoint, long timeout) {
        logger.info("Waiting to receive message on endpoint: '{}' (timeout: {}ms)", messageEndpoint.getName(), timeout);
    }

    /**
     * Receives the message with the respective message receiver implementation
     * also using a message selector.
     *
     * @param context        the test context.
     * @param selectorString the message selector string.
     */
    private Message receiveSelected(TestContext context, String selectorString) {
        logger.debug("Setting message selector: '{}'", selectorString);

        Endpoint messageEndpoint = getOrCreateEndpoint(context);
        details.current().endpointName(messageEndpoint);
        Consumer consumer = messageEndpoint.createConsumer();
        if (consumer instanceof SelectiveConsumer) {
            long timeout = getReceiveTimeout(messageEndpoint);
            logWaiting(messageEndpoint, timeout);
            return ((SelectiveConsumer) consumer).receive(
                    context.replaceDynamicContentInString(selectorString), context, timeout);
        } else {
            logger.warn("Unable to receive selective with consumer implementation: '{}'", consumer.getClass());
            return receive(context);
        }
    }

    /**
     * Override this message if you want to add additional message validation
     */
    protected void validateMessage(Message message, TestContext context) {
        // save message for later reference, before any processing that may fail
        rememberReceivedMessage(message);

        messageProcessors.forEach(processor -> processor.process(message, context));

        logger.debug("Received message:\n{}", message.print(context));

        // extract variables from received message content
        for (VariableExtractor variableExtractor : variableExtractors) {
            variableExtractor.extractVariables(message, context);
        }

        Message controlMessage = createControlMessage(context, messageType);
        this.controlMessage = controlMessage;
        if (hasText(controlMessage.getName())) {
            context.getMessageStore().storeMessage(controlMessage.getName(), message);
        } else {
            context.getMessageStore().storeMessage(context.getMessageStore().constructMessageName(this, getOrCreateEndpoint(context)), message);
        }

        if (nonNull(validationProcessor)) {
            validationProcessor.validate(message, context);

            if (EXCLUSIVE.equals(getCustomValidatorStrategy())) {
                if (!validationContexts.isEmpty()) {
                    logger.debug("Note that custom validator has been called exclusively! Other validators will be disregarded.");
                }

                validationContexts.clear();
            }
        }

        if (!validationContexts.isEmpty()) {
            logger.debug("Control message:\n{}", controlMessage.print(context));

            List<ValidationContext> activeValidationContexts = resolveDynamicValidationContexts(validationContexts, context);

            if (hasText(controlMessage.getPayload(String.class))) {
                assumeMessageType(controlMessage);
            } else {
                assumeMessageType(message);
            }

            if (nonNull(validators) && !validators.isEmpty()) {
                for (MessageValidator<? extends ValidationContext> messageValidator : validators) {
                    validateWith(messageValidator, message, controlMessage, context, activeValidationContexts);
                }

                if (validators.parallelStream()
                        .map(Object::getClass)
                        .noneMatch(DefaultMessageHeaderValidator.class::isAssignableFrom)) {
                    MessageValidator<? extends ValidationContext> defaultMessageHeaderValidator = context.getMessageValidatorRegistry().getDefaultMessageHeaderValidator();
                    if (defaultMessageHeaderValidator != null) {
                        validateWith(defaultMessageHeaderValidator, message, controlMessage, context, activeValidationContexts);
                    }
                }
            } else {
                boolean mustFindValidator = activeValidationContexts.stream()
                        .anyMatch(ValidationContext::requiresValidator);

                List<MessageValidator<? extends ValidationContext>> activeValidators =
                        context.getMessageValidatorRegistry().findMessageValidators(messageType, message, mustFindValidator);

                for (MessageValidator<? extends ValidationContext> messageValidator : activeValidators) {
                    validateWith(messageValidator, message, controlMessage, context, activeValidationContexts);
                }

                if (CitrusSettings.isPerformDefaultValidation() &&
                        activeValidationContexts.stream().anyMatch(validationContext -> validationContext.getStatus() == ValidationStatus.UNKNOWN)) {
                    var defaultValidator = context.getMessageValidatorRegistry().getDefaultMessageValidator();
                    if (activeValidators.stream().noneMatch(validator -> defaultValidator.getClass().isInstance(validator))) {
                        validateWith(defaultValidator, message, controlMessage, context, activeValidationContexts);
                    }
                }
            }

            List<ValidationContext> validationContextsWithUnknownValidationStatus = activeValidationContexts.stream()
                    .filter(validationContext -> validationContext.getStatus() == ValidationStatus.UNKNOWN)
                    .toList();
            if (!validationContextsWithUnknownValidationStatus.isEmpty()) {
                validationContextsWithUnknownValidationStatus.forEach(ReceiveMessageAction::logUnusedValidationContext);
                var unusedValidationContextString = validationContextsWithUnknownValidationStatus.stream().map(validationContext -> validationContext.getClass().getSimpleName()).collect(joining(", "));
                throw new ValidationException(
                        "Incomplete message validation of message with type '%s'! Conduct the log for more details.%nNo validation has been performed on the following contexts: %s".formatted(
                                messageType,
                                unusedValidationContextString
                        ));
            }
        }
    }

    /**
     * Runs the given validator and remembers the validator that rejected the received message for the test report.
     * Validators report a rejection with any runtime exception, not only with a {@link ValidationException}.
     */
    protected final void validateWith(MessageValidator<? extends ValidationContext> messageValidator, Message message,
            Message controlMessage, TestContext context, List<ValidationContext> validationContexts) {
        try {
            messageValidator.validateMessage(message, controlMessage, context, validationContexts);
        } catch (RuntimeException | Error e) {
            failedValidator = messageValidator.getClass().getName();
            throw e;
        }
    }

    /** Keeps the received message before subclass-specific validation can fail. */
    protected final void rememberReceivedMessage(Message message) {
        this.processedMessage = message;
    }

    /** Remembers a subclass-specific validator that rejected the received message. */
    protected final void recordFailedValidator(Class<?> validatorType) {
        this.failedValidator = validatorType.getName();
    }

    /**
     * Keeps the control message of a receive that got no message, so the test report can show what was expected.
     * A control message that cannot be created must not replace the error of the failed receive.
     */
    private void rememberControlMessage(TestContext context) {
        try {
            this.controlMessage = createControlMessage(context, messageType);
        } catch (RuntimeException | Error e) {
            logger.debug("Unable to create the control message of the failed receive action", e);
        }
    }

    /**
     * Resolves path expressions that reference dynamic variables. The type of such a path
     * expression (JSONPath or XPath) is unknown when the test is constructed, because the
     * variable is only resolved at runtime. This method replaces the dynamic validation
     * context with the matching JSONPath or XPath validation contexts.
     * @param validationContexts the validation contexts of the action
     * @param context the test context
     * @return the validation contexts with resolved dynamic path expressions
     */
    private static List<ValidationContext> resolveDynamicValidationContexts(List<ValidationContext> validationContexts, TestContext context) {
        if (validationContexts.stream().noneMatch(DynamicPathExpressionValidationContext.class::isInstance)) {
            return validationContexts;
        }

        List<ValidationContext> resolvedValidationContexts = new ArrayList<>();
        for (ValidationContext validationContext : validationContexts) {
            if (validationContext instanceof DynamicPathExpressionValidationContext dynamicValidationContext) {
                resolvedValidationContexts.addAll(dynamicValidationContext.resolve(context));
            } else {
                resolvedValidationContexts.add(validationContext);
            }
        }

        return resolvedValidationContexts;
    }

    private static void logUnusedValidationContext(ValidationContext validationContext) {
        if (validationContext.getCorrespondingValidationModule().isEmpty()) {
            logger.warn("Found validation context that has not been processed: {}", validationContext.getClass().getName());
        } else {
            logger.warn(
                    "Found validation context that has not been processed: {} - you most likely forgot to include '{}' in your dependencies!",
                    validationContext.getClass().getName(),
                    validationContext.getCorrespondingValidationModule()
                            .orElseThrow(IllegalStateException::new)
            );
        }
    }

    private void assumeMessageType(Message message) {
        if (isExplicitMessageType) {
            logger.debug("Message type '{}' explicitly set by user - skipping payload-based type detection", getMessageType());
            return;
        }

        Object contentType = message.getHeaders().get("Content-Type");
        if (contentType instanceof String contentTypeString) {
            Object encoding = message.getHeaders().get("Content-Transfer-Encoding");
            MessageType messageType = mapToMessageType(
                    contentTypeString,
                    encoding != null ? encoding.toString() : null
            );

            if (nonNull(messageType)) {
                logger.debug("Assumed message type '{}' for content-type: {}", messageType, contentTypeString);
                setMessageType(messageType);
                return;
            }
        }

        if (MessageType.isBinary(getMessageType()) ||
                MessageType.FORM_URL_ENCODED.equalsIgnoreCase(getMessageType())) {
            return;
        }

        if (isEffectivelyNullishPayload(message)) {
            // A plain message validator is always present (at least), thus we assign the PLAINTEXT message type on nullish payloads
            setMessageType(MessageType.PLAINTEXT);
            return;
        }

        var payload = message.getPayload(String.class).trim();

        if (MessagePayloadUtils.isXml(payload)
                && (isNull(getMessageType()) || !MessageType.isXml(getMessageType()))) {
            logger.warn("Detected XML message payload type, but non-XML message type '{}' configured! Assuming message type {}",
                    getMessageType(), MessageType.XML);

            setMessageType(MessageType.XML);
        } else if (MessagePayloadUtils.isJson(payload)
                && (isNull(getMessageType()) || !getMessageType().equalsIgnoreCase(MessageType.JSON.name()))) {
            logger.warn("Detected JSON message payload type, but non-JSON message type '{}' configured! Assuming message type {}",
                    getMessageType(), MessageType.JSON);

            setMessageType(MessageType.JSON);
        } else if (MessagePayloadUtils.isYaml(payload)
                && (isNull(getMessageType()) || !getMessageType().equalsIgnoreCase(MessageType.YAML.name()))) {
            logger.warn("Detected YAML message payload type, but non-YAML message type '{}' configured! Assuming message type {}",
                    getMessageType(), MessageType.YAML);

            setMessageType(MessageType.YAML);
        }
    }

    /**
     * The check `isNull(message.getPayload())` is not sufficient for empty payloads.
     * E.g. an empty JSON object passes `isNull(message.getPayload())`, but not `!hasText(message.getPayload(String.class))`, because an empty JSON object is equal to `{}`.
     * Thus, an "effective nullish payload" has both `null` and "null" as `Object` and `String` representation.
     */
    private static boolean isEffectivelyNullishPayload(Message message) {
        var payload = isNull(message.getPayload()) && "null".equals(message.getPayload(String.class)) ? null : message.getPayload(String.class);
        return !hasText(payload);
    }

    /**
     * Create control message that is expected. Apply global and local message processors and data dictionaries.
     */
    protected Message createControlMessage(TestContext context, String messageType) {
        Message message = messageBuilder.build(context, messageType);

        if (message.getPayload() != null) {
            context.getMessageProcessors(MessageDirection.INBOUND)
                    .forEach(processor -> processor.process(message, context));

            if (dataDictionary != null) {
                dataDictionary.process(message, context);
            }

            controlMessageProcessors.forEach(processor -> processor.process(message, context));
        }

        return message;
    }

    @Override
    public boolean isDisabled(TestContext context) {
        Endpoint messageEndpoint = getOrCreateEndpoint(context);
        if (getActor() == null && messageEndpoint.getActor() != null) {
            return messageEndpoint.getActor().isDisabled();
        }

        return super.isDisabled(context);
    }

    /**
     * Creates or gets the endpoint instance.
     */
    public Endpoint getOrCreateEndpoint(TestContext context) {
        if (endpoint != null) {
            return endpoint;
        } else if (hasText(endpointUri)) {
            return context.getEndpointFactory().create(endpointUri, context);
        } else {
            throw new CitrusRuntimeException("Neither endpoint nor endpoint uri is set properly!");
        }
    }

    /**
     * Get message sent by this test action. Reads message from message store with saved message id.
     */
    public Optional<Message> getMessage() {
        return Optional.ofNullable(processedMessage);
    }

    @Override
    public Optional<Message> getControlMessage() {
        return Optional.ofNullable(controlMessage);
    }

    @Override
    public Optional<Message> getReceivedMessage() {
        return Optional.ofNullable(processedMessage);
    }

    @Override
    public Optional<String> getFailedValidator() {
        return Optional.ofNullable(failedValidator);
    }

    public Endpoint getEndpoint() {
        return endpoint;
    }

    public String getEndpointUri() {
        return endpointUri;
    }

    public List<VariableExtractor> getVariableExtractors() {
        return variableExtractors;
    }

    public List<MessageProcessor> getMessageProcessors() {
        return messageProcessors;
    }

    public List<MessageProcessor> getControlMessageProcessors() {
        return controlMessageProcessors;
    }

    public String getMessageType() {
        return messageType;
    }

    private void setMessageType(MessageType messageType) {
        this.messageType = messageType.name();
    }

    public Map<String, Object> getMessageSelectorMap() {
        return messageSelectorMap;
    }

    public String getMessageSelector() {
        return messageSelector;
    }

    public long getReceiveTimeout() {
        return receiveTimeout;
    }

    public List<MessageValidator<? extends ValidationContext>> getValidators() {
        return Collections.unmodifiableList(validators);
    }

    public List<ValidationContext> getValidationContexts() {
        return validationContexts;
    }

    public ValidationProcessor getValidationProcessor() {
        return validationProcessor;
    }

    public DataDictionary<?> getDataDictionary() {
        return dataDictionary;
    }

    public MessageBuilder getMessageBuilder() {
        return messageBuilder;
    }

    /**
     * Action builder.
     */
    public static class Builder extends ReceiveMessageActionBuilder<ReceiveMessageAction, ReceiveMessageActionBuilderSupport, Builder> {

        /**
         * Fluent API action building entry method used in Java DSL.
         */
        public static Builder receive() {
            return new Builder();
        }

        /**
         * Fluent API action building entry method used in Java DSL.
         */
        public static Builder receive(Endpoint messageEndpoint) {
            Builder builder = new Builder();
            builder.endpoint(messageEndpoint);
            return builder;
        }

        /**
         * Fluent API action building entry method used in Java DSL.
         */
        public static Builder receive(EndpointUriBuilder endpointUriBuilder) {
            Builder builder = new Builder();
            builder.endpoint(endpointUriBuilder);
            return builder;
        }

        /**
         * Fluent API action building entry method used in Java DSL.
         */
        public static Builder receive(String messageEndpointUri) {
            Builder builder = new Builder();
            builder.endpoint(messageEndpointUri);
            return builder;
        }

        @Override
        public ReceiveMessageActionBuilderSupport getMessageBuilderSupport() {
            if (messageBuilderSupport == null) {
                messageBuilderSupport = new ReceiveMessageActionBuilderSupport(self);
            }
            return super.getMessageBuilderSupport();
        }

        @Override
        public ReceiveMessageAction doBuild() {
            return new ReceiveMessageAction(this);
        }
    }

    public static class ReceiveMessageActionBuilderSupport extends ReceiveMessageBuilderSupport<ReceiveMessageAction, Builder, ReceiveMessageActionBuilderSupport> {

        public ReceiveMessageActionBuilderSupport(Builder delegate) {
            super(delegate);
        }
    }

    public abstract static class ReceiveMessageActionBuilder<T extends ReceiveMessageAction, M extends ReceiveMessageBuilderSupport<T, B, M>, B extends ReceiveMessageActionBuilder<T, M, B>>
            extends MessageBuilderSupport.MessageActionBuilder<T, M, B> implements ReceiveActionBuilder<T, M, B> {

        private long receiveTimeout = 0L;

        private final Map<String, Object> messageSelectorMap = new HashMap<>();
        private String messageSelector;

        private final List<MessageValidator<? extends ValidationContext>> validators = new ArrayList<>();
        private ValidationProcessor validationProcessor;
        private final List<ValidationContext.Builder<?, ?>> validationContexts = new ArrayList<>();

        /**
         * Validation context used in this action builder
         */
        private HeaderValidationContext.Builder headerValidationContext;

        private final List<String> validatorNames = new ArrayList<>();

        @Override
        public B timeout(final long receiveTimeout) {
            this.receiveTimeout = receiveTimeout;
            return self;
        }

        @Override
        public B validate(final ValidationContext.Builder<?, ?> validationContext) {
            this.validationContexts.add(validationContext);
            return self;
        }

        @Override
        public B validate(final ValidationContext validationContext) {
            return validate((ValidationContext.Builder) () -> validationContext);
        }

        @Override
        public B validate(final ValidationContextAdapter adapter) {
            return validate(adapter.asValidationContext());
        }

        @Override
        public B validate(final List<ValidationContext.Builder<?, ?>> validationContexts) {
            this.validationContexts.addAll(validationContexts);
            return self;
        }

        @Override
        public B validate(ValidationContext.Builder<?, ?>... validationContexts) {
            return validate(Arrays.asList(validationContexts));
        }

        @Override
        public B selector(final String messageSelector) {
            this.messageSelector = messageSelector;
            return self;
        }

        @Override
        public B selector(final Map<String, String> messageSelector) {
            this.messageSelectorMap.putAll(messageSelector);
            return self;
        }

        @Override
        public B validator(final MessageValidator<? extends ValidationContext> validator) {
            this.validators.add(validator);
            return self;
        }

        @Override
        public final B validators(final String... validators) {
            Arrays.stream(validators).forEach(this::validator);
            return self;
        }

        @Override
        @SafeVarargs
        public final B validators(final MessageValidator<? extends ValidationContext>... validators) {
            return validators(Arrays.asList(validators));
        }

        @Override
        public B validators(final List<MessageValidator<? extends ValidationContext>> validators) {
            this.validators.addAll(validators);
            return self;
        }

        @Override
        public final B validators(final HeaderValidator... validators) {
            Stream.of(validators).forEach(this::validator);
            return self;
        }

        @Override
        public B validator(final String validatorName) {
            this.validatorNames.add(validatorName);
            return self;
        }

        @Override
        public B validator(final HeaderValidator validators) {
            Stream.of(validators).forEach(getHeaderValidationContext()::validator);
            return self;
        }

        @Override
        public B validate(final ValidationProcessor processor) {
            this.validationProcessor = processor;
            return self;
        }

        @Override
        public B process(MessageProcessor processor) {
            if (processor instanceof VariableExtractor variableExtractor) {
                this.variableExtractors.add(variableExtractor);
            } else if (processor instanceof ValidationProcessor validationProcessor) {
                validate(validationProcessor);
            } else {
                this.messageProcessors.add(processor);
            }

            return self;
        }

        @Override
        public B process(MessageProcessor.Builder<?, ?> builder) {
            this.messageProcessorBuilders.add(builder);
            return self;
        }

        @Override
        public final T build() {
            if (messageBuilderSupport == null) {
                messageBuilderSupport = getMessageBuilderSupport();
            }

            reconcileValidationContexts();

            validationContexts.stream()
                    .filter(HeaderValidationContext.Builder.class::isInstance)
                    .forEach(c -> ((HeaderValidationContext.Builder) c).ignoreCase(messageBuilderSupport.isHeaderNameIgnoreCase()));

            if (referenceResolver != null) {
                if (validationProcessor instanceof ReferenceResolverAware referenceResolverAware) {
                    referenceResolverAware.setReferenceResolver(referenceResolver);
                }

                while (!validatorNames.isEmpty()) {
                    final String validatorName = validatorNames.remove(0);

                    Object validator = referenceResolver.resolve(validatorName);
                    if (validator instanceof HeaderValidator) {
                        getHeaderValidationContext().validator((HeaderValidator) validator);
                    } else {
                        this.validators.add((MessageValidator<? extends ValidationContext>) validator);
                    }
                }

                if (messageBuilderSupport.getDataDictionaryName() != null) {
                    messageBuilderSupport.dictionary(
                            referenceResolver.resolve(messageBuilderSupport.getDataDictionaryName(), DataDictionary.class));
                }

                for (String messageProcessor : getMessageProcessorRefs()) {
                    if (referenceResolver.isResolvable(messageProcessor, MessageProcessor.class)) {
                        process(referenceResolver.resolve(messageProcessor, MessageProcessor.class));
                    }
                }

                for (MessageProcessor.Builder<?, ?> builder : messageProcessorBuilders) {
                    if (builder instanceof ReferenceResolverAware referenceResolverAware) {
                        referenceResolverAware.setReferenceResolver(referenceResolver);
                    }
                }

                for (MessageProcessor processor : getMessageBuilderSupport().getControlMessageProcessors()) {
                    if (processor instanceof ReferenceResolverAware referenceResolverAware) {
                        referenceResolverAware.setReferenceResolver(referenceResolver);
                    }
                }

                for (MessageProcessor.Builder<?, ?> builder : getMessageBuilderSupport().getControlMessageProcessorBuilders()) {
                    if (builder instanceof ReferenceResolverAware referenceResolverAware) {
                        referenceResolverAware.setReferenceResolver(referenceResolver);
                    }
                }
            }

            for (MessageProcessor.Builder<?, ?> builder : messageProcessorBuilders) {
                process(builder.build());
            }

            for (MessageProcessor.Builder<?, ?> builder : getMessageBuilderSupport().getControlMessageProcessorBuilders()) {
                getMessageBuilderSupport().process(builder.build());
            }

            return doBuild();
        }

        /**
         * Creates new header validation context if not done before and gets the header validation context.
         */
        public HeaderValidationContext.Builder getHeaderValidationContext() {
            if (headerValidationContext == null) {
                headerValidationContext = new HeaderValidationContext.Builder();

                validate(headerValidationContext);
            }

            return headerValidationContext;
        }

        /**
         * Revisit configured validation context list and automatically add context based on message payload and path
         * expression contexts if any.
         * <p>
         * This method makes sure that validation contexts are configured. If no validation context has been set yet the method
         * automatically adds proper validation contexts for Json and XML message payloads.
         * <p>
         * In case a path expression (JsonPath, XPath) context is set but no proper message validation context (Json, Xml) the
         * method automatically adds the proper message validation context.
         * <p>
         * Only when validation contexts are set properly according to the message type and content the message validation
         * steps will execute later on.
         */
        protected void reconcileValidationContexts() {
            List<ValidationContext> validationContexts = getValidationContexts();
            if (validationContexts.stream().noneMatch(HeaderValidationContext.class::isInstance)) {
                getHeaderValidationContext();
            }

            if (validationContexts.stream().noneMatch(MessageValidationContext.class::isInstance)
                    && validationContexts.stream().noneMatch(DynamicPathExpressionValidationContext.class::isInstance)) {
                // A dynamic path expression context is resolved to a proper JSONPath or XPath validation
                // context at runtime. So we must not add a generic message validation context here as this
                // would result in an incomplete message validation.
                injectMessageValidationContext();
            }
        }

        private void injectMessageValidationContext() {
            // When the user explicitly set a message type, create a validation context matching that type
            // instead of sniffing the payload content.
            if (messageBuilderSupport != null && messageBuilderSupport.isExplicitMessageType()) {
                MessageType type = getMessageType(messageBuilderSupport);
                if (type != null) {
                    validate(createValidationContextForType(type));
                    return;
                }
            }

            // If we have a non-empty payload (in control message), we need a respective context for validating it.
            ValidationContext validationContext = null;
            Optional<String> payload = getMessagePayload();
            if (payload.isPresent() && hasText(payload.get())) {
                if (MessagePayloadUtils.isXml(payload.get())) {
                    validationContext = new XmlMessageValidationContext();
                } else if (MessagePayloadUtils.isJson(payload.get())) {
                    validationContext = new JsonMessageValidationContext();
                } else {
                    validationContext = new DefaultMessageValidationContext();
                }
            }

            if (validationContext == null) {
                Optional<String> resource = getMessageResource();
                if (resource.isPresent()) {
                    String fileExt = FileUtils.getFileExtension(resource.get());
                    if ("xml".equalsIgnoreCase(fileExt)) {
                        validationContext = new XmlMessageValidationContext();
                    } else if ("json".equalsIgnoreCase(fileExt)) {
                        validationContext = new JsonMessageValidationContext();
                    } else if ("yaml".equals(fileExt) || "yml".equalsIgnoreCase(fileExt)) {
                        validationContext = new YamlMessageValidationContext();
                    } else {
                        validationContext = new DefaultMessageValidationContext();
                    }
                }
            }

            // If we have not yet added a context, we might have a typed builder capable to create a
            // message. In that case add a context for the respective type.
            if (validationContext == null && messageBuilderSupport != null) {
                MessageType type = getMessageType(messageBuilderSupport);
                if (type != null) {
                    validationContext = createValidationContextForType(type);
                }
            }

            if (validationContext != null) {
                validate(validationContext);
            }
        }

        private static ValidationContext createValidationContextForType(MessageType type) {
            if (type == MessageType.XML || type == MessageType.XHTML) {
                return new XmlMessageValidationContext();
            } else if (type == MessageType.JSON) {
                return new JsonMessageValidationContext();
            } else if (type == MessageType.YAML) {
                return new YamlMessageValidationContext();
            } else {
                return new DefaultMessageValidationContext();
            }
        }

        /**
         * Determine the message type for relevant messageBuilderSupports. The type is relevant, as
         * the context should match with the validator, which might later be chosen for validation.
         */
        private MessageType getMessageType(M messageBuilderSupport) {
            if (messageBuilderSupport.getMessageBuilder().getClass()
                    .isAnnotationPresent(MessagePayload.class)) {
                return messageBuilderSupport.getMessageBuilder().getClass()
                        .getAnnotation(MessagePayload.class).value();
            } else if (messageBuilderSupport.getMessageBuilder() instanceof StaticMessageBuilder
                    || (
                    messageBuilderSupport.getMessageBuilder() instanceof WithPayloadBuilder payloadBuilder
                            && payloadBuilder.getPayloadBuilder() != null)) {
                MessageType messageType = MessageType.PLAINTEXT;
                try {
                    // Determine the message type from builder support if it has EXPLICITLY been set.
                    // If it has not been set explicitly, we rely on validation context reconciliation
                    // on validation, based on the received message type.
                    messageType = hasText(messageBuilderSupport.getMessageType()) && messageBuilderSupport.isExplicitMessageType()
                            ? MessageType.valueOf(messageBuilderSupport.getMessageType().toUpperCase())
                            : messageType;
                } catch (IllegalArgumentException e) {
                    // Unknown message type
                    return null;
                }
                return messageType;
            }

            return null;
        }

        /**
         * Gets message payload String representation from configured message builder.
         */
        protected Optional<String> getMessagePayload() {
            if (messageBuilderSupport == null) {
                return Optional.empty();
            }

            if (messageBuilderSupport.getMessageBuilder() instanceof StaticMessageBuilder staticMessageBuilder) {
                Message message = staticMessageBuilder.getMessage();
                if (message.getPayload() instanceof String) {
                    return Optional.of(message.getPayload(String.class));
                }
            } else if (messageBuilderSupport.getMessageBuilder() instanceof WithPayloadBuilder withPayloadBuilder) {
                if (withPayloadBuilder.getPayloadBuilder() instanceof DefaultPayloadBuilder defaultPayloadBuilder) {
                    return Optional.ofNullable(defaultPayloadBuilder.getPayload())
                            .map(object -> TypeConverter.lookupDefault().convertIfNecessary(object, String.class));
                }
            }

            return Optional.empty();
        }

        /**
         * Gets message resource file path from configured message builder.
         */
        protected Optional<String> getMessageResource() {
            if (messageBuilderSupport == null) {
                return Optional.empty();
            }

            if (messageBuilderSupport.getMessageBuilder() instanceof WithPayloadBuilder withPayloadBuilder) {
                if (withPayloadBuilder.getPayloadBuilder() instanceof FileResourcePayloadBuilder filePayloadBuilder) {
                    return Optional.ofNullable(filePayloadBuilder.getResourcePath());
                }
            }

            return Optional.empty();
        }

        public List<ValidationContext> getValidationContexts() {
            return validationContexts.stream()
                    .map(ValidationContext.Builder::build)
                    .collect(Collectors.toList());
        }

        public List<ValidationContext.Builder<?, ?>> getValidationContextBuilders() {
            return validationContexts;
        }
    }
}
