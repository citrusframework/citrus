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

import org.citrusframework.openapi.validator.whitelist.rule.WhitelistRule;
import com.fasterxml.jackson.annotation.JsonIgnore;

import java.util.Objects;

public class NamedWhitelistRule {
    private final String name;
    private final WhitelistRule rule;

    @Override
    public String toString() {
        return name + " (" + rule + ")";
    }

    NamedWhitelistRule(final String name, final WhitelistRule rule) {
        this.name = Objects.requireNonNull(name);
        this.rule = Objects.requireNonNull(rule);
    }

    public String getName() {
        return name;
    }

    @JsonIgnore
    public WhitelistRule getRule() {
        return rule;
    }

    @Override
    public boolean equals(final Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }

        final NamedWhitelistRule that = (NamedWhitelistRule) o;

        return Objects.equals(getName(), that.getName()) &&
                Objects.equals(getRule(), that.getRule());
    }

    @Override
    public int hashCode() {
        return Objects.hash(getName(), getRule());
    }
}
