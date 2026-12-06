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

import jakarta.annotation.Nonnull;

import java.util.Collections;
import java.util.List;
import java.util.Objects;

import static java.util.Arrays.stream;
import static java.util.stream.Collectors.toList;

/**
 * A {@link ValidationReport} containing a single {@link ValidationReport.Message}.
 * <p>
 * This {@link ImmutableValidationReport} is immutable.
 */
public class ImmutableValidationReport implements ValidationReport {

    private final List<ValidationReport.Message> messages;

    ImmutableValidationReport(final ValidationReport.Message message) {
        if (message == null) {
            messages = Collections.emptyList();
            return;
        }
        messages = List.of(message);
    }

    ImmutableValidationReport(final ValidationReport.Message... messages) {
        if (messages == null || messages.length == 0) {
            this.messages = Collections.emptyList();
            return;
        }
        this.messages = List.copyOf(stream(messages).filter(Objects::nonNull).collect(toList()));
    }

    ImmutableValidationReport(final List<ValidationReport.Message> messages) {
        if (messages == null || messages.size() == 0) {
            this.messages = Collections.emptyList();
            return;
        }
        this.messages = List.copyOf(messages.stream().filter(Objects::nonNull).collect(toList()));
    }

    @Nonnull
    @Override
    public List<Message> getMessages() {
        return messages;
    }

    @Override
    public String toString() {
        return getMessages().toString();
    }

    @Override
    public ValidationReport withAdditionalContext(final MessageContext context) {
        return new ImmutableValidationReport(
                messages.stream().map(m -> m.withAdditionalContext(context))
                        .collect(toList())
        );
    }
}
