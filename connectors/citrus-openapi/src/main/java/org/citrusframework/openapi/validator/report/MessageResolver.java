/*
 * Copyright 2016 Atlassian Pty Ltd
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
 *
 * Derived from com.atlassian.oai:openapi-request-validator-core 3.0.0
 * (https://github.com/atlassian/openapi-request-validator).
 * Modified by the Citrus project:
 * - moved from package com.atlassian.oai.validator to org.citrusframework.openapi.validator
 * - moved message bundle to org/citrusframework/openapi/validator/messages.properties
 * - replaced the jsr305 annotations javax.annotation.Nonnull and Nullable by jakarta.annotation
 */
package org.citrusframework.openapi.validator.report;

import org.slf4j.Logger;

import jakarta.annotation.Nonnull;
import jakarta.annotation.Nullable;
import java.util.ResourceBundle;

import static java.lang.String.format;
import static java.util.Objects.requireNonNull;
import static org.slf4j.LoggerFactory.getLogger;

/**
 * Resolves a message key to a {@link ValidationReport.Message} object.
 * <p>
 * Message Strings are resolved from the <code>messages</code> resource bundle.
 * <p>
 * Message levels are resolved using a configured {@link LevelResolver}.
 *
 * @see LevelResolver
 */
public class MessageResolver {

    private static final Logger log = getLogger(MessageResolver.class);

    private final ResourceBundle messages = ResourceBundle.getBundle("org/citrusframework/openapi/validator/messages");
    private final LevelResolver levelResolver;

    /**
     * Create a new instance with the default {@link LevelResolver} (all messages will be emitted at the ERROR level).
     *
     * @see LevelResolver#defaultResolver()
     */
    public MessageResolver() {
        this(LevelResolver.defaultResolver());
    }

    /**
     * Create a new instance with the provided {{@link LevelResolver}}.
     */
    public MessageResolver(final LevelResolver levelResolver) {
        this.levelResolver = levelResolver == null ? LevelResolver.defaultResolver() : levelResolver;
    }

    /**
     * Get the message with the given key.
     * <p>
     * If no message is found for the key will return <code>null</code>.
     *
     * @param key The key of the message to retrieve.
     * @param args Arguments to use when resolving the message String.
     *
     * @return The message for the given key, or <code>null</code> if no message is found
     */
    @Nullable
    public ValidationReport.Message get(@Nonnull final String key, final Object... args) {
        requireNonNull(key, "A message key is required.");
        final ValidationReport.Level level = levelResolver.getLevel(key);
        if (!messages.containsKey(key)) {
            log.warn("No message key found for '{}'", key);
            return null;
        }
        return new ImmutableMessage(key, level, format(messages.getString(key), args));
    }

    /**
     * Create a message with the given key and message.
     * <p>
     * Used when translating validation messages from other sources (e.g. JSON schema validation)
     * where a message has already been generated.
     * <p>
     * Uses the configured {@link LevelResolver} to resolve the message level.
     *
     * @param key The key to include in the message.
     * @param message The message to include.
     * @param additionalInfo Additional information to include in the message (if any).
     *
     * @return A message that contains the given key and message string.
     * The level will be set by the configured {@link LevelResolver}.
     */
    public ValidationReport.Message create(@Nonnull final String key, final String message, final String... additionalInfo) {
        requireNonNull(key, "A message key is required.");
        final ValidationReport.Level level = levelResolver.getLevel(key);
        return new ImmutableMessage(key, level, message, additionalInfo);
    }

    /**
     * Get the level that the given message key would be resolved at when using the {@link #get} or
     * {@link #create} methods.
     * <p>
     * Used in a small number of places where optimisations can be made if a validation will be ignored.
     *
     * @param key The message key to test
     *
     * @return The level the given message key will be resolved at, as determined by the configured {@link LevelResolver}.
     */
    public ValidationReport.Level getLevel(@Nonnull final String key) {
        return levelResolver.getLevel(key);
    }

    /**
     * Determine if the message with the given key would be resolved with a level of {@link ValidationReport.Level#IGNORE}.
     * <p>
     * Used in a small number of places where optimisations can be made if a validation will be ignored.
     *
     * @param key The message key to test
     *
     * @return <code>true</code> if the given message key will be ignored; <code>false</code> otherwise.
     */
    public boolean isIgnored(@Nonnull final String key) {
        return getLevel(key) == ValidationReport.Level.IGNORE;
    }

}
