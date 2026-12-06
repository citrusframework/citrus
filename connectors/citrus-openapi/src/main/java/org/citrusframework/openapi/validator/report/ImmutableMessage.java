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
 * - replaced the jsr305 annotations javax.annotation.Nonnull and Nullable by jakarta.annotation
 */
package org.citrusframework.openapi.validator.report;

import org.citrusframework.openapi.validator.util.StringUtils;
import java.util.ArrayList;

import jakarta.annotation.Nonnull;
import jakarta.annotation.Nullable;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static java.util.Arrays.asList;
import static java.util.Collections.unmodifiableList;
import static java.util.Objects.requireNonNull;
import static java.util.stream.Collectors.joining;

class ImmutableMessage implements ValidationReport.Message {

    private final String key;
    private final ValidationReport.Level level;
    private final String message;
    private final List<String> additionalInfo;
    private final List<ValidationReport.Message> nestedMessages;

    @Nullable
    private final ValidationReport.MessageContext context;

    ImmutableMessage(@Nonnull final String key,
                     @Nonnull final ValidationReport.Level level,
                     @Nonnull final String message,
                     @Nonnull final String... additionalInfo) {
        this(key, level, message, asList(additionalInfo), null);
    }

    ImmutableMessage(@Nonnull final String key,
                     @Nonnull final ValidationReport.Level level,
                     @Nonnull final String message,
                     @Nonnull final List<String> additionalInfo,
                     @Nullable final ValidationReport.MessageContext context) {
        this(key, level, message, additionalInfo, Collections.emptyList(), context);
    }

    ImmutableMessage(@Nonnull final String key,
                     @Nonnull final ValidationReport.Level level,
                     @Nonnull final String message,
                     @Nonnull final List<String> additionalInfo,
                     @Nonnull final List<ValidationReport.Message> nestedMessages,
                     @Nullable final ValidationReport.MessageContext context) {

        this.key = requireNonNull(key, "A key is required");
        this.level = requireNonNull(level, "A level is required");
        this.message = requireNonNull(message, "A message is required");
        this.additionalInfo = unmodifiableList(requireNonNull(additionalInfo));
        this.nestedMessages = unmodifiableList(requireNonNull(nestedMessages));
        this.context = context;
    }

    @Override
    public ValidationReport.Message withLevel(final ValidationReport.Level level) {
        return new ImmutableMessage(key, level, message, additionalInfo.toArray(new String[additionalInfo.size()]));
    }

    @Override
    public ValidationReport.Message withAdditionalInfo(final String info) {
        return new ImmutableMessage(
                key, level, message,
                new ArrayList<>(additionalInfo) {{ add(info); }},
                nestedMessages,
                context
        );
    }

    @Override
    public ValidationReport.Message withNestedMessages(final Collection<ValidationReport.Message> messages) {
        final Collection<ValidationReport.Message> newMessages = messages != null ? messages : Collections.emptyList();
        return new ImmutableMessage(
                key, level, message,
                additionalInfo,
                new ArrayList<>(nestedMessages) {{ addAll(newMessages); }},
                context
        );
    }

    @Override
    public ValidationReport.Message withAdditionalContext(final ValidationReport.MessageContext context) {
        final ValidationReport.MessageContext newContext = this.context == null ? context : this.context.enhanceWith(context);
        return new ImmutableMessage(key, level, message, additionalInfo, nestedMessages, newContext);
    }

    @Override
    public String getKey() {
        return key;
    }

    @Override
    public ValidationReport.Level getLevel() {
        return level;
    }

    @Override
    public String getMessage() {
        return message;
    }

    @Override
    public String toString() {
        return level + " - "
                + message.replace("\n", "\n\t")
                + ": [" + additionalInfo.stream().collect(joining(", ")) + "]"
                + nestedMessages.stream().map(message -> "\n" + StringUtils.indentString(message.toString(), "\t")).collect(joining());
    }

    @Override
    public List<String> getAdditionalInfo() {
        return additionalInfo;
    }

    @Override
    public List<ValidationReport.Message> getNestedMessages() {
        return nestedMessages;
    }

    @Override
    public Optional<ValidationReport.MessageContext> getContext() {
        return Optional.ofNullable(context);
    }

}
