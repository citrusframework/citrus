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

import org.aesh.command.CommandDefinition;
import org.aesh.command.option.Argument;
import org.aesh.command.option.ParentCommand;
import org.citrusframework.jbang.cli.CitrusJBangMain;
import org.citrusframework.jbang.cli.config.ConfigScope;

@CommandDefinition(name = "get", description = "Get a Citrus JBang CLI configuration value", generateHelp = true)
public class ConfigGet extends ConfigCommand {

    @Argument(description = "Configuration key", paramLabel = "<key>", required = true)
    String key;

    @ParentCommand
    CitrusJBangMain parent;

    public ConfigGet() {
        super(null);
    }

    public ConfigGet(CitrusJBangMain main) {
        super(main);
    }

    @Override
    public CitrusJBangMain getMain() {
        if (super.getMain() == null) {
            setMain(parent);
        }
        return super.getMain();
    }

    @Override
    int call() {
        String resolvedKey = requireKey(key);
        Optional<ConfigScope> scope = readScope();
        String value = scope.map(configScope -> store().load(configScope).getProperty(resolvedKey))
                .orElseGet(() -> store().loadEffective().getProperty(resolvedKey));
        if (value == null) {
            throw new IllegalArgumentException("Configuration key '%s' is not set".formatted(resolvedKey));
        }

        printer().println(value);
        return 0;
    }
}
