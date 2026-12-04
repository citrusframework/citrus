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
package org.citrusframework.openapi.validator.interaction;

import org.citrusframework.openapi.validator.model.ApiOperation;
import org.citrusframework.openapi.validator.model.ApiPath;
import org.citrusframework.openapi.validator.model.ApiPathImpl;
import org.citrusframework.openapi.validator.model.NormalisedPath;
import org.citrusframework.openapi.validator.model.Request;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;

import jakarta.annotation.Nonnull;
import jakarta.annotation.Nullable;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

/**
 * Resolves OAS 3.1 top-level {@code webhooks} entries by name.
 *
 * <p>Unlike {@code paths}, webhooks are addressed by name (e.g. {@code newOrder})
 * rather than URL path. They define operations the server <em>sends</em> to a
 * client. This resolver maps each webhook name + HTTP method to its
 * {@link ApiOperation} for downstream validation by the existing
 * {@code RequestValidator}/{@code ResponseValidator} pipelines.
 *
 * <p>Webhook resolution is exact-match by name; no path templating, no base-path
 * prefix, no specificity scoring (those concepts don't apply to webhooks).
 */
public class WebhookResolver {

    /**
     * Prefix used when constructing synthetic {@link ApiPath} instances for
     * webhooks. Webhooks are addressed by name, not URL, but downstream
     * validators expect an {@code ApiPath} for context. Prefixing with
     * {@code /webhook/} namespaces these synthetic paths so they cannot
     * collide with real URL paths declared under {@code paths}.
     */
    private static final String WEBHOOK_PATH_PREFIX = "/webhook/";

    private final Map<String, Map<PathItem.HttpMethod, Operation>> operationsByWebhook;
    private final Map<String, ApiPath> apiPathByWebhook;

    public WebhookResolver(@Nonnull final OpenAPI api) {
        final Map<String, PathItem> webhooks = api.getWebhooks() != null
                ? api.getWebhooks()
                : Collections.emptyMap();

        this.operationsByWebhook = new HashMap<>();
        this.apiPathByWebhook = new HashMap<>();

        for (final Map.Entry<String, PathItem> e : webhooks.entrySet()) {
            final String name = e.getKey();
            final PathItem pathItem = e.getValue();
            if (pathItem == null) {
                continue;
            }
            final Map<PathItem.HttpMethod, Operation> ops = new EnumMap<>(PathItem.HttpMethod.class);
            pathItem.readOperationsMap().forEach(ops::put);
            if (!ops.isEmpty()) {
                operationsByWebhook.put(name, ops);
                // We construct a synthetic ApiPath using the webhook name as
                // the path. Downstream validators only use this for context;
                // matching has already been done by name. The /webhook/
                // prefix namespaces these so they cannot collide with real
                // URL paths declared under `paths`.
                apiPathByWebhook.put(name, new ApiPathImpl(WEBHOOK_PATH_PREFIX + name, "/", false));
            }
        }
    }

    /**
     * Returns true if the spec declares the named webhook.
     */
    public boolean hasWebhook(@Nonnull final String webhookName) {
        return operationsByWebhook.containsKey(webhookName);
    }

    /**
     * Resolves the {@link ApiOperation} for a given webhook name + HTTP method.
     * Returns {@code null} if the webhook is unknown or the method is not
     * declared on it.
     */
    @Nullable
    public ApiOperation findOperation(@Nonnull final String webhookName,
                                      @Nonnull final Request.Method method) {
        final Map<PathItem.HttpMethod, Operation> ops = operationsByWebhook.get(webhookName);
        if (ops == null) {
            return null;
        }
        final PathItem.HttpMethod httpMethod;
        try {
            httpMethod = PathItem.HttpMethod.valueOf(method.name());
        } catch (final IllegalArgumentException ex) {
            return null;
        }
        final Operation operation = ops.get(httpMethod);
        if (operation == null) {
            return null;
        }
        final ApiPath apiPath = apiPathByWebhook.get(webhookName);
        // Use the same ApiPath as the request path for context purposes.
        // The webhook name acts as the path identifier.
        final NormalisedPath requestPath = apiPath;
        return new ApiOperation(apiPath, requestPath, httpMethod, operation);
    }

    /**
     * Returns true if the spec declares any webhooks at all.
     */
    public boolean hasAnyWebhooks() {
        return !operationsByWebhook.isEmpty();
    }
}
