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
package org.citrusframework.openapi.validator.whitelist;

import org.citrusframework.openapi.validator.OpenApiInteractionValidator;
import org.citrusframework.openapi.validator.model.Request;
import org.citrusframework.openapi.validator.model.SimpleRequest;
import org.citrusframework.openapi.validator.model.SimpleResponse;
import org.citrusframework.openapi.validator.report.ValidationReport;
import org.citrusframework.openapi.validator.whitelist.rule.WhitelistRules;
import org.hamcrest.Description;
import org.hamcrest.Matcher;
import org.hamcrest.TypeSafeMatcher;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.citrusframework.openapi.validator.report.ValidationReport.Level.IGNORE;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.hasItem;

public class ValidationErrorWhitelistingTest {

    private static Locale originalLocale;

    @BeforeAll
    static void forceEnglishLocale() {
        originalLocale = Locale.getDefault();
        Locale.setDefault(Locale.ENGLISH);
    }

    @AfterAll
    static void restoreLocale() {
        Locale.setDefault(originalLocale);
    }

    @Test
    public void whitelistedRequestFailuresShouldBeIgnored() {
        final OpenApiInteractionValidator classUnderTest = OpenApiInteractionValidator
                .createForSpecificationUrl("/org/citrusframework/openapi/validator/oai/v2/api-users.json")
                // The "entityIs" rule uses the ref - make sure we don't resolve them away
                .withResolveRefs(false)
                .withWhitelist(ValidationErrorsWhitelist.create()
                        .withRule("Ignore paths", WhitelistRules.messageContains("No API path"))
                        .withRule("Ignore NewUser entity errors", WhitelistRules.entityIs("NewUser")))
                .build();

        final ValidationReport report = classUnderTest.validateRequest(SimpleRequest.Builder.get("/non-existent-path").build());
        assertThat(report.getMessages(), hasItem(whitelisted("No API path found that matches request", "Ignore paths")));

        final SimpleRequest usersRequest = SimpleRequest.Builder
                .post("/users")
                .withBody("{}")
                .withAuthorization("Basic foo")
                .withContentType("application/json")
                .build();
        final ValidationReport report2 = classUnderTest.validateRequest(usersRequest);
        assertThat(report2.getMessages(), hasItem(whitelisted("required property 'email' not found", "Ignore NewUser entity errors")));
        assertThat(report2.getMessages(), hasItem(whitelisted("required property 'name' not found", "Ignore NewUser entity errors")));
    }

    @Test
    public void whitelistedResponseFailuresShouldBeIgnored() {
        final OpenApiInteractionValidator classUnderTest = OpenApiInteractionValidator
                .createForSpecificationUrl("/org/citrusframework/openapi/validator/oai/v2/api-users.json")
                .withWhitelist(ValidationErrorsWhitelist.create()
                        .withRule("Ignore PATCH operation missing", WhitelistRules.messageContains("PATCH operation not allowed"))
                        .withRule("Ignore schema type", WhitelistRules.messageHasKey("validation.response.body.schema.type")))
                .build();

        final ValidationReport report = classUnderTest.validateResponse("/users", Request.Method.PATCH, SimpleResponse.Builder.serverError().build());
        assertThat(report.getMessages(), hasItem(whitelisted("PATCH operation not allowed on path '/users'", "Ignore PATCH operation missing")));

        final ValidationReport report2 = classUnderTest.validateResponse(
                "/users",
                Request.Method.GET,
                SimpleResponse.Builder.ok().withHeader("Content-Type", "application/json").withBody("{}").build()
        );
        assertThat(report2.getMessages(), hasItem(
                whitelisted("object found, array expected", "Ignore schema type"))
        );
    }

    private Matcher<ValidationReport.Message> whitelisted(final String messageText, final String whitelistRule) {
        return new TypeSafeMatcher<ValidationReport.Message>() {
            @Override
            protected boolean matchesSafely(final ValidationReport.Message message) {
                return message.getMessage().contains(messageText) &&
                        message.getLevel() == IGNORE &&
                        message.getContext().isPresent() &&
                        message.getContext().get().getAppliedWhitelistRule().isPresent() &&
                        message.getContext().get().getAppliedWhitelistRule().get().getName().equalsIgnoreCase(whitelistRule);
            }

            @Override
            public void describeTo(final Description description) {
                description.appendText("a message whitelisted by '" + whitelistRule + "'");
            }
        };
    }
}
