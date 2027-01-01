/*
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
 */
package org.citrusframework.jbang.cli.commands;

import java.util.Optional;

import org.aesh.command.CommandResult;
import org.aesh.command.invocation.CommandInvocation;
import org.aesh.command.option.Option;
import org.citrusframework.jbang.cli.CitrusJBangMain;
import org.citrusframework.jbang.cli.config.ConfigException;
import org.citrusframework.jbang.cli.config.ConfigScope;
import org.citrusframework.jbang.cli.config.ConfigStore;
import org.citrusframework.util.StringUtils;

public abstract class ConfigCommand extends CitrusCommand {

    @Option(name = "global", description = "Use the global configuration file", hasValue = false)
    boolean global;

    @Option(name = "local", description = "Use the local configuration file", hasValue = false)
    boolean local;

    protected ConfigCommand() {
        super(null);
    }

    protected ConfigCommand(CitrusJBangMain main) {
        super(main);
    }

    protected ConfigStore store() {
        return getMain().getConfigStore();
    }

    protected ConfigScope writeScope() {
        validateScopeFlags();
        return local ? ConfigScope.LOCAL : ConfigScope.GLOBAL;
    }

    protected Optional<ConfigScope> readScope() {
        validateScopeFlags();
        if (global) {
            return Optional.of(ConfigScope.GLOBAL);
        }
        if (local) {
            return Optional.of(ConfigScope.LOCAL);
        }
        return Optional.empty();
    }

    protected String requireKey(String key) {
        if (!StringUtils.hasText(key)) {
            throw new IllegalArgumentException("Configuration key must not be blank");
        }
        return key.trim();
    }

    protected void validateScopeFlags() {
        if (global && local) {
            throw new IllegalArgumentException("Cannot use both --global and --local");
        }
    }

    @Override
    public CommandResult execute(CommandInvocation invocation) {
        try {
            validateScopeFlags();
            return result(call());
        } catch (ConfigException | IllegalArgumentException e) {
            printer().printErr(e.getMessage());
            return CommandResult.FAILURE;
        }
    }

    abstract int call();
}
