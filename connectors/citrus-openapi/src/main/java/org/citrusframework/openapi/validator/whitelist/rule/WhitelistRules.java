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
package org.citrusframework.openapi.validator.whitelist.rule;

import org.citrusframework.openapi.validator.model.ApiOperation;
import org.citrusframework.openapi.validator.model.Request;
import org.citrusframework.openapi.validator.model.Response;
import org.citrusframework.openapi.validator.report.ValidationReport;
import org.citrusframework.openapi.validator.whitelist.StatusType;
import io.swagger.v3.oas.models.PathItem;

import java.util.Arrays;
import java.util.Collections;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Static factory methods for creating {@link WhitelistRule} instances.
 */
// CHECKSTYLE:OFF indentation
public final class WhitelistRules {

    private WhitelistRules() {
    }

    /**
     * Creates a rule that matches if all given rules match.
     */
    public static WhitelistRule allOf(final WhitelistRule... rules) {
        return new AndWhitelistRule(Arrays.asList(rules));
    }

    /**
     * Creates a rule that matches if any of the given rules match.
     */
    public static WhitelistRule anyOf(final WhitelistRule... rules) {
        return new OrWhitelistRule(Arrays.asList(rules));
    }

    /**
     * Matches if the given entity (identified by name) is sent in the request or returned in the response,
     * as specified in the spec (actual json payload are not inspected).
     */
    public static WhitelistRule entityIs(final String entityName) {
        return new IsEntityWhitelistRule(entityName);
    }

    /**
     * Matches all error messages with the given key.
     */
    public static WhitelistRule messageHasKey(final String key) {
        return new PrintableWhitelistRule(
                "Message with key: '" + key + "'",
                (message, operation, request, response) -> key.equalsIgnoreCase(message.getKey()));
    }

    /**
     * Matches messages that contain the given regular expression in their text.
     *
     * @deprecated Use {@link #messageContainsRegexp} instead
     */
    @Deprecated
    public static WhitelistRule messageContains(final String regexp) {
        return messageContainsRegexp(regexp);
    }

    /**
     * Matches validation messages that contain a substring that matches the given regular expression.
     *
     * @param regexp The regex to use to match within the validation message
     */
    public static WhitelistRule messageContainsRegexp(final String regexp) {
        return new PrintableWhitelistRule(
                "Message contains match: '" + regexp + "'",
                (message, operation, request, response) -> regexpContain(message.getMessage(), regexp));
    }

    /**
     * Matches validation messages that contain a substring that matches the given regular expression.
     *
     * @param substring The substring to search for
     */
    public static WhitelistRule messageContainsSubstring(final String substring) {
        return new PrintableWhitelistRule(
                "Message contains substring: '" + substring + "'",
                (message, operation, request, response) -> stringContains(message.getMessage(), substring));
    }

    /**
     * Matches operations that contain the given regular expression in their API path.
     * <p>
     * The tested path does not have parameters materialized, but is taken from the API
     * definition, e.g. "/store/order/{orderId}".
     *
     * @deprecated Use {@link #pathContainsRegexp(String)} or {@link #pathContainsSubstring(String)} instead
     */
    @Deprecated
    public static WhitelistRule pathContains(final String regexp) {
        return pathContainsRegexp(regexp);
    }

    /**
     * Matches operations whose API path contains a substring that matches the given regular expression.
     * <p>
     * The tested path does not have parameters materialized, but is taken from the API
     * definition, e.g. "/store/order/{orderId}".
     *
     * @param regexp The regex to use to match within the API path
     */
    public static WhitelistRule pathContainsRegexp(final String regexp) {
        return new PrintableWhitelistRule(
                "Api path contains match: '" + regexp + "'",
                (message, operation, request, response) -> operation != null &&
                        regexpContain(operation.getApiPath().normalised(), regexp));
    }

    /**
     * Matches operations whose API path contains a the given substring.
     * <p>
     * The tested path does not have parameters materialized, but is taken from the API
     * definition, e.g. "/store/order/{orderId}".
     *
     * @param substring The substring to search for
     */
    public static WhitelistRule pathContainsSubstring(final String substring) {
        return new PrintableWhitelistRule(
                "Api path contains substring: '" + substring + "'",
                (message, operation, request, response) -> operation != null &&
                        stringContains(operation.getApiPath().normalised(), substring));
    }

    /**
     * Matches all request errors.
     */
    public static WhitelistRule isRequest() {
        return new PrintableWhitelistRule(
                "Is request",
                (message, operation, request, response) -> request != null);
    }

    /**
     * Matches all response errors.
     */
    public static WhitelistRule isResponse() {
        return new PrintableWhitelistRule(
                "Is response",
                (message, operation, request, response) -> response != null);
    }

    /**
     * Matches all responses with the given status.
     */
    public static WhitelistRule responseStatusIs(final int status) {
        return new PrintableWhitelistRule(
                "Response status is " + status,
                (message, operation, request, response) -> response != null && response.getStatus() == status);
    }

    /**
     * Matches all responses with the given status type.
     */
    public static WhitelistRule responseStatusTypeIs(final StatusType statusType) {
        return new PrintableWhitelistRule(
                "Response status is " + statusType,
                (message, operation, request, response) -> response != null && statusType.matches(response.getStatus()));
    }

    /**
     * Matches all operations with the given method. Both request and response errors can be matched with this.
     */
    public static WhitelistRule methodIs(final PathItem.HttpMethod method) {
        return new PrintableWhitelistRule(
                "Method is " + method,
                (message, operation, request, response) -> operation != null && operation.getMethod() == method);
    }

    /**
     * Matches requests or responses whose at least one of the given header's values contain the given regular expression.
     * Each header value is inspected separately, and the rule will match if any value matches the expression.
     *
     * @deprecated Use {@link #headerContainsRegexp(String, String)} instead
     */
    @Deprecated
    public static WhitelistRule headerContains(final String header, final String regexp) {
        return headerContainsRegexp(header, regexp);
    }

    /**
     * Matches requests or responses where the given regex matches a subsequence within <em>at least one</em> of the given header's values.
     * <p>
     * Each header value is inspected separately, and the rule will match if <em>any</em> value matches on the expression.
     *
     * @param header The name of the header to match on
     * @param regexp The regex to use to search within the header value
     */
    public static WhitelistRule headerContainsRegexp(final String header, final String regexp) {
        return new PrintableWhitelistRule(
                "Header '" + header + "' contains match '" + regexp + "'",
                new RequestOrResponseWhitelistRule() {
                    @Override
                    public boolean matches(final ValidationReport.Message message, final ApiOperation operation, final Request request) {
                        return request.getHeaders()
                                .getOrDefault(header, Collections.emptyList())
                                .stream()
                                .anyMatch(value -> regexpContain(value, regexp));
                    }

                    @Override
                    public boolean matches(final ValidationReport.Message message, final ApiOperation operation, final Response response) {
                        return response.getHeaderValues(header)
                                .stream()
                                .anyMatch(value -> regexpContain(value, regexp));
                    }
                });
    }

    /**
     * Matches requests or responses where <em>at least one</em> of the given header's values contains the given substring.
     * <p>
     * Each header value is inspected separately, and the rule will match if <em>any</em> value matches on the expression.
     *
     * @param header The name of the header to match on
     * @param substring The substring to search for
     */
    public static WhitelistRule headerContainsSubstring(final String header, final String substring) {
        return new PrintableWhitelistRule(
                "Header '" + header + "' contains substring '" + substring + "'",
                new RequestOrResponseWhitelistRule() {
                    @Override
                    public boolean matches(final ValidationReport.Message message, final ApiOperation operation, final Request request) {
                        return request.getHeaders()
                                .getOrDefault(header, Collections.emptyList())
                                .stream()
                                .anyMatch(value -> stringContains(value, substring));
                    }

                    @Override
                    public boolean matches(final ValidationReport.Message message, final ApiOperation operation, final Response response) {
                        return response.getHeaderValues(header)
                                .stream()
                                .anyMatch(value -> stringContains(value, substring));
                    }
                });
    }

    /**
     * Before v3, requests with missing content types would not fail validation, this was fixed in v3. This whitelist
     * rule maintains the pre-v3 logic.
     */
    public static WhitelistRule missingRequestContentType() {
        return allOf(
                messageHasKey("validation.request.contentType.notAllowed"),
                new PrintableWhitelistRule(
                        "Missing request Content-Type",
                        (message, operation, request, response) -> Optional.ofNullable(request)
                                .flatMap(Request::getContentType)
                                .isEmpty()
                )
        );
    }

    private static boolean regexpContain(final String value, final String regexp) {
        return Pattern.compile(regexp, Pattern.CASE_INSENSITIVE).matcher(value).find();
    }

    private static boolean stringContains(final String value, final String substring) {
        return value.contains(substring);
    }
}
// CHECKSTYLE:ON indentation
