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
package org.citrusframework.openapi.validator.report;

import static org.citrusframework.openapi.validator.report.ValidationReport.Level.IGNORE;

public final class LevelResolverFactory {

    private LevelResolverFactory() {

    }

    /**
     * Construct a new {@link LevelResolver} that disables the additional properties validation.
     * <p>
     * This is needed if your spec uses composition via {@code allOf}, {@code anyOf} or {@code oneOf}.
     *
     * @return a new {@link LevelResolver} that disables the additional properties validation.
     */
    public static LevelResolver withAdditionalPropertiesIgnored() {
        return LevelResolver.create().withLevel("validation.schema.additionalProperties", IGNORE).build();
    }

}
