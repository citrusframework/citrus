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

import java.util.Properties;

import org.aesh.command.CommandDefinition;
import org.aesh.command.option.Argument;
import org.aesh.command.option.ParentCommand;
import org.citrusframework.jbang.cli.CitrusJBangMain;
import org.citrusframework.jbang.cli.config.ConfigScope;

@CommandDefinition(name = "unset", description = "Remove a Citrus JBang CLI configuration value", generateHelp = true)
public class ConfigUnset extends ConfigCommand {

    @Argument(description = "Configuration key", paramLabel = "<key>", required = true)
    String key;

    @ParentCommand
    CitrusJBangMain parent;

    public ConfigUnset() {
        super(null);
    }

    public ConfigUnset(CitrusJBangMain main) {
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
        ConfigScope scope = writeScope();
        Properties properties = store().load(scope);
        if (!properties.containsKey(resolvedKey)) {
            throw new IllegalArgumentException("Configuration key '%s' is not set in %s configuration".formatted(
                    resolvedKey, scope.displayName()));
        }

        properties.remove(resolvedKey);
        store().store(scope, properties);
        printer().println("Removed %s from %s configuration (%s)".formatted(
                resolvedKey, scope.displayName(), store().file(scope)));
        return 0;
    }
}
