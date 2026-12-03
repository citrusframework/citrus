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

import org.citrusframework.openapi.validator.report.ValidationReport.Message;
import org.citrusframework.openapi.validator.whitelist.rule.WhitelistRule;
import org.citrusframework.openapi.validator.whitelist.rule.WhitelistRules;

import org.hamcrest.Description;
import org.hamcrest.Matcher;
import org.hamcrest.TypeSafeMatcher;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.citrusframework.openapi.validator.whitelist.OperationForWhitelisting.request;
import static org.citrusframework.openapi.validator.whitelist.OperationForWhitelisting.response;
import static org.citrusframework.openapi.validator.whitelist.rule.WhitelistRules.allOf;
import static org.citrusframework.openapi.validator.whitelist.rule.WhitelistRules.anyOf;
import static org.citrusframework.openapi.validator.whitelist.rule.WhitelistRules.entityIs;
import static org.citrusframework.openapi.validator.whitelist.rule.WhitelistRules.headerContains;
import static org.citrusframework.openapi.validator.whitelist.rule.WhitelistRules.headerContainsRegexp;
import static org.citrusframework.openapi.validator.whitelist.rule.WhitelistRules.headerContainsSubstring;
import static org.citrusframework.openapi.validator.whitelist.rule.WhitelistRules.isRequest;
import static org.citrusframework.openapi.validator.whitelist.rule.WhitelistRules.isResponse;
import static org.citrusframework.openapi.validator.whitelist.rule.WhitelistRules.messageContains;
import static org.citrusframework.openapi.validator.whitelist.rule.WhitelistRules.messageContainsRegexp;
import static org.citrusframework.openapi.validator.whitelist.rule.WhitelistRules.messageContainsSubstring;
import static org.citrusframework.openapi.validator.whitelist.rule.WhitelistRules.messageHasKey;
import static org.citrusframework.openapi.validator.whitelist.rule.WhitelistRules.methodIs;
import static org.citrusframework.openapi.validator.whitelist.rule.WhitelistRules.missingRequestContentType;
import static org.citrusframework.openapi.validator.whitelist.rule.WhitelistRules.pathContains;
import static org.citrusframework.openapi.validator.whitelist.rule.WhitelistRules.pathContainsRegexp;
import static org.citrusframework.openapi.validator.whitelist.rule.WhitelistRules.pathContainsSubstring;
import static org.citrusframework.openapi.validator.whitelist.rule.WhitelistRules.responseStatusIs;
import static org.citrusframework.openapi.validator.whitelist.rule.WhitelistRules.responseStatusTypeIs;
import static io.swagger.v3.oas.models.PathItem.HttpMethod.DELETE;
import static io.swagger.v3.oas.models.PathItem.HttpMethod.PUT;
import static java.util.Collections.singletonList;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.not;

public class WhitelistRulesTest {

    @Test
    public void testAllOf() {
        final WhitelistRule andRule = allOf(entityIs("MyEntity"),
                messageHasKey("my.key"),
                messageContains("\"value\""));

        assertThat(andRule, matches(response()
                .withDocumentedResponse(200, "MyEntity")
                .withMessage(Message.create("my.key", "Object instance has properties which are not allowed by the schema: [\"value\"]").build())));

        assertThat(andRule, matches(request()
                .withDocumentedRequestBodyParameter("MyEntity")
                .withMessage(Message.create("my.key", "Object instance has properties which are not allowed by the schema: [\"value\"]").build())));

        assertThat(andRule, not(matches(request()
                .withDocumentedRequestBodyParameter("AnotherEntity")
                .withMessage(Message.create("my.key", "Object instance has properties which are not allowed by the schema: [\"value\"]").build()))));

        assertThat(andRule, not(matches(request()
                .withDocumentedRequestBodyParameter("MyEntity")
                .withMessage(Message.create("my.key", "Another message").build()))));
    }

    @Test
    public void testAnyOf() {
        final WhitelistRule orRule = anyOf(entityIs("MyEntity"), entityIs("AnotherEntity"));
        assertThat(orRule, matches(request().withDocumentedRequestBodyParameter("MyEntity")));
        assertThat(orRule, matches(request().withDocumentedRequestBodyParameter("AnotherEntity")));

    }

    @Test
    public void testIsEntity() {
        final WhitelistRule rule = WhitelistRules.entityIs("MyEntity");
        assertThat(rule, matches(response().withStatus(200).withDocumentedResponse(200, "MyEntity")));
        assertThat(rule, not(matches(response()
                .withStatus(201)
                .withDocumentedResponse(201, "AnotherEntity")
                .withDocumentedResponse(200, "MyEntity"))));
        assertThat(rule, matches(response()
                .withStatus(201)
                .withDocumentedResponse(201, "MyEntity")
                .withDocumentedResponse(200, "AnotherEntity")));
        assertThat(rule, not(matches(response().withDocumentedResponse(200, "NotMyEntity"))));
        assertThat(rule, matches(request().withDocumentedRequestBodyParameter("MyEntity")));
        assertThat(rule, not(matches(request().withDocumentedRequestBodyParameter("NotMyEntity"))));
    }

    @Test
    public void testMessageHasKey() {
        final WhitelistRule rule = WhitelistRules.messageHasKey("my.key");
        assertThat(rule, matches(response().withMessage(Message.create("my.key", "key: my.key").build())));
        assertThat(rule, matches(response().withMessage(Message.create("MY.KEY", "key: MY.KEY").build())));
        assertThat(rule, not(matches(response().withMessage(Message.create("not.my.key", "key: not.my.key").build()))));
    }

    @Test
    public void testMessageContains() {
        assertThat(messageContains("not allowed.*\"value\""), matches(
                response().withMessage(Message.create("my.key", "Object instance has properties which are not allowed by the schema: [\"value\"]").build())));
        assertThat(messageContains("not allowed.*\"value\""), not(matches(
                response().withMessage(Message.create("my.key", "not allowed").build()))));
    }

    @Test
    public void testMessageContainsRegexp() {
        assertThat(messageContainsRegexp("not allowed.*\"value\""), matches(
                response().withMessage(Message.create("my.key", "Object instance has properties which are not allowed by the schema: [\"value\"]").build())));
        assertThat(messageContainsRegexp("not allowed.*\"value\""), not(matches(
                response().withMessage(Message.create("my.key", "not allowed").build()))));
    }

    @Test
    public void testMessageContainsSubstring() {
        assertThat(messageContainsSubstring("\"value\""), matches(
                response().withMessage(Message.create("my.key", "Object instance has properties which are not allowed by the schema: [\"value\"]").build())));
        assertThat(messageContainsSubstring("\"value\""), not(matches(
                response().withMessage(Message.create("my.key", "not allowed").build()))));
    }

    @Test
    public void testPathContains() {
        assertThat(pathContains("/path/to/my/api"), matches(request().withPath("jira/rest/api/2/path/to/my/api")));
        assertThat(pathContains("/path/to/my/api.*"), matches(request().withPath("jira/rest/api/2/path/to/my/api/subapi")));
        assertThat(pathContains("/path/to/my/api"), matches(response().withPath("jira/rest/api/2/path/to/my/api")));
        assertThat(pathContains("/path/to/my/api$"), not(matches(request().withPath("jira/rest/api/2/path/to/my/api/subapi"))));
        assertThat(pathContains("/path/to/my/api/?$"), matches(request().withPath("jira/rest/api/2/path/to/my/api")));
        assertThat(pathContains("/path/to/my/api/?$"), matches(request().withPath("jira/rest/api/2/path/to/my/api/")));
        assertThat(pathContains("/path/to/my/api"), not(matches(request().withPath("jira/rest/api/2/path/to/another/api"))));
    }

    @Test
    public void testPathContainsRegexp() {
        assertThat(pathContainsRegexp("/path/to/my/api"), matches(request().withPath("jira/rest/api/2/path/to/my/api")));
        assertThat(pathContainsRegexp("/path/to/my/api.*"), matches(request().withPath("jira/rest/api/2/path/to/my/api/subapi")));
        assertThat(pathContainsRegexp("/path/to/my/api"), matches(response().withPath("jira/rest/api/2/path/to/my/api")));
        assertThat(pathContainsRegexp("/path/to/my/api$"), not(matches(request().withPath("jira/rest/api/2/path/to/my/api/subapi"))));
        assertThat(pathContainsRegexp("/path/to/my/api/?$"), matches(request().withPath("jira/rest/api/2/path/to/my/api")));
        assertThat(pathContainsRegexp("/path/to/my/api/?$"), matches(request().withPath("jira/rest/api/2/path/to/my/api/")));
        assertThat(pathContainsRegexp("/path/to/my/api"), not(matches(request().withPath("jira/rest/api/2/path/to/another/api"))));
    }

    @Test
    public void testPathContainsSubstring() {
        assertThat(pathContainsSubstring("/path/to/my/api"), matches(request().withPath("jira/rest/api/2/path/to/my/api")));
        assertThat(pathContainsSubstring("/path/to/my/api"), matches(request().withPath("jira/rest/api/2/path/to/my/api/subapi")));
        assertThat(pathContainsSubstring("/path/to/my/apis"), not(matches(request().withPath("jira/rest/api/2/path/to/my/api/subapi"))));
    }

    @Test
    public void testIsRequest() {
        assertThat(isRequest(), matches(request()));
        assertThat(isRequest(), not(matches(response())));
    }

    @Test
    public void testIsResponse() {
        assertThat(isResponse(), matches(response()));
        assertThat(isResponse(), not(matches(request())));
    }

    @Test
    public void testResponseStatusIs() {
        assertThat(responseStatusIs(201), matches(response().withStatus(201)));
        assertThat(responseStatusIs(201), not(matches(response().withStatus(200))));
        assertThat(responseStatusIs(200), not(matches(request())));
    }

    @Test
    public void testResponseStatusTypeIs() {
        assertThat(responseStatusTypeIs(StatusType.SUCCESS), matches(response().withStatus(231)));
        assertThat(responseStatusTypeIs(StatusType.SUCCESS), not(matches(response().withStatus(300))));
        assertThat(responseStatusTypeIs(StatusType.SUCCESS), not(matches(request())));
    }

    @Test
    public void testMethodIs() {
        assertThat(methodIs(PUT), matches(request().withMethod(PUT)));
        assertThat(methodIs(PUT), matches(response().withMethod(PUT)));
        assertThat(methodIs(PUT), not(matches(response().withMethod(DELETE))));
    }

    @Test
    public void testHeaderContains() {
        final WhitelistRule notJson = headerContains("Content-Type", "application/json").not();
        assertThat(notJson, matches(request().withRequestHeaders(Map.of())));
        assertThat(notJson, matches(request().withRequestHeaders(Map.of("content-type", singletonList("multipart/form-data")))));
        assertThat(notJson, not(matches(request().withRequestHeaders(Map.of("content-type", singletonList("application/json"))))));

        assertThat(notJson, matches(response().withResponseHeaders(Map.of())));
        assertThat(notJson, matches(response().withResponseHeaders(Map.of("content-type", singletonList("multipart/form-data")))));
        assertThat(notJson, not(matches(response().withResponseHeaders(Map.of("content-type", singletonList("application/json"))))));
    }

    @Test
    public void testHeaderContainsRegexp() {
        final WhitelistRule notJson = headerContainsRegexp("Content-Type", "/json").not();
        assertThat(notJson, matches(request()));
        assertThat(notJson, matches(request().withRequestHeader("content-type", singletonList("multipart/form-data"))));
        assertThat(notJson, not(matches(request().withRequestHeader("content-type", singletonList("application/json")))));
        assertThat(notJson, not(matches(request().withRequestHeader("content-type", singletonList("text/json")))));

        assertThat(notJson, matches(response()));
        assertThat(notJson, matches(response().withResponseHeader("content-type", singletonList("multipart/form-data"))));
        assertThat(notJson, not(matches(response().withResponseHeader("content-type", singletonList("application/json")))));
    }

    @Test
    public void testHeaderContainsSubstring() {
        final WhitelistRule notJson = headerContainsSubstring("Content-Type", "/json").not();
        assertThat(notJson, matches(request()));
        assertThat(notJson, matches(request().withRequestHeader("content-type", singletonList("multipart/form-data"))));
        assertThat(notJson, not(matches(request().withRequestHeader("content-type", singletonList("application/json")))));
        assertThat(notJson, not(matches(request().withRequestHeader("content-type", singletonList("text/json")))));

        assertThat(notJson, matches(response()));
        assertThat(notJson, matches(response().withResponseHeader("content-type", singletonList("multipart/form-data"))));
        assertThat(notJson, not(matches(response().withResponseHeader("content-type", singletonList("application/json")))));
    }

    @Test
    public void testMissingRequestContentType() {
        final WhitelistRule missingContentType = missingRequestContentType();
        final Message notAllowedContentType = Message.create("validation.request.contentType.notAllowed", "Not allowed").build();

        assertThat(missingContentType, matches(request().withMessage(notAllowedContentType)));
        assertThat(missingContentType, not(matches(request())));
        assertThat(missingContentType, not(matches(request().withMessage(notAllowedContentType).withRequestHeader("Content-Type", singletonList("application/json")))));
    }

    private Matcher<WhitelistRule> matches(final OperationForWhitelisting operation) {
        return new TypeSafeMatcher<WhitelistRule>() {
            @Override
            protected boolean matchesSafely(final WhitelistRule whitelistRule) {
                return operation.isMatchedBy(whitelistRule);
            }

            @Override
            public void describeTo(final Description description) {
                description.appendText("A rule that matches: " + operation);
            }
        };
    }
}