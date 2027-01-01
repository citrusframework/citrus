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

import java.util.List;
import java.util.Optional;
import java.util.Properties;

import org.aesh.command.CommandDefinition;
import org.aesh.command.option.ParentCommand;
import org.citrusframework.jbang.cli.CitrusJBangMain;
import org.citrusframework.jbang.cli.config.ConfigScope;

@CommandDefinition(name = "list", description = "List Citrus JBang CLI configuration values", generateHelp = true)
public class ConfigList extends ConfigCommand {

    @ParentCommand
    CitrusJBangMain parent;

    public ConfigList() {
        super(null);
    }

    public ConfigList(CitrusJBangMain main) {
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
        Optional<ConfigScope> scope = readScope();
        Properties properties = scope.map(store()::load).orElseGet(store()::loadEffective);
        List<String> keys = properties.stringPropertyNames().stream().sorted().toList();
        if (keys.isEmpty()) {
            printer().println("No configuration set");
            return 0;
        }

        keys.forEach(key -> printer().println("%s=%s".formatted(key, properties.getProperty(key))));
        return 0;
    }
}
