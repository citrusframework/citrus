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
 * - replaced com.spotify:hamcrest-optional by util.OptionalMatchers
 */
package org.citrusframework.openapi.validator.report;

import org.citrusframework.openapi.validator.report.ValidationReport.Message;
import org.citrusframework.openapi.validator.report.ValidationReport.MessageContext;
import org.junit.jupiter.api.Test;

import static org.citrusframework.openapi.validator.report.ValidationReport.MessageContext.Location.REQUEST;
import static org.citrusframework.openapi.validator.util.ParameterGenerator.stringParam;
import static org.citrusframework.openapi.validator.util.OptionalMatchers.emptyOptional;
import static org.citrusframework.openapi.validator.util.OptionalMatchers.optionalWithValue;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.hasProperty;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;

public class MessageTest {

    @Test
    public void mergingContext_appliesAdditionalContextToNewMsg_whenContextExists() {

        final Message msg = Message
                .create("test.key", "test.msg")
                .withContext(MessageContext.create().in(REQUEST).build())
                .build();

        final Message enhancedMsg = msg.withAdditionalContext(
                MessageContext.create()
                        .withParameter(stringParam())
                        .build());

        assertThat(enhancedMsg, not(is(msg)));

        final MessageContext context = enhancedMsg.getContext().orElse(null);
        assertThat(context, is(notNullValue()));
        assertThat(context.getLocation(), optionalWithValue(is(REQUEST)));
        assertThat(context.getParameter(), optionalWithValue(hasProperty("name", is("Test Parameter"))));
    }

    @Test
    public void mergingContext_appliesContextToNewMsg_whenContextDoesNotExist() {

        final Message msg = Message
                .create("test.key", "test.msg")
                .build();

        final Message enhancedMsg = msg.withAdditionalContext(MessageContext.create().in(REQUEST).build());

        assertThat(enhancedMsg, not(is(msg)));

        final MessageContext context = enhancedMsg.getContext().orElse(null);
        assertThat(context, is(notNullValue()));
        assertThat(context.getLocation(), optionalWithValue(is(REQUEST)));
        assertThat(context.getParameter(), emptyOptional());
    }

}
