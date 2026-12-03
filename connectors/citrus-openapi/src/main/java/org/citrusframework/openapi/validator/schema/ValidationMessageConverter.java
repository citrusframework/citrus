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
 */
package org.citrusframework.openapi.validator.schema;

import org.citrusframework.openapi.validator.report.MessageResolver;
import org.citrusframework.openapi.validator.report.ValidationReport;
import com.networknt.schema.Error;

import java.util.Collection;
import java.util.List;

import static java.util.stream.Collectors.toList;

/**
 * Convert a {@link com.networknt.schema.Error} into a
 * {@link org.citrusframework.openapi.validator.report.ValidationReport}
 */
public class ValidationMessageConverter {

    private final MessageResolver messages;

    public ValidationMessageConverter(final MessageResolver messages) {
        this.messages = messages;
    }

    ValidationReport toValidationReport(final Collection<Error> validationMessages,
                                        final String keyPrefix) {
        final List<ValidationReport.Message> messages = validationMessages.stream()
                .map(m -> toMessage(m, keyPrefix))
                .collect(toList());

        return ValidationReport.from(messages);
    }

    ValidationReport.Message toMessage(final Error validationMessage,
                                       final String keyPrefix) {
        final String keyword = validationMessage.getMessageKey();

        return messages.create(
                "validation." + keyPrefix + ".schema." + keyword,
                validationMessage.getMessage()
        ).withAdditionalContext(
                ValidationReport.MessageContext.create()
                        .withPointers(
                                validationMessage.getInstanceLocation().toString(),
                                validationMessage.getSchemaLocation().toString()
                        )
                        .build()
        );
    }
}
