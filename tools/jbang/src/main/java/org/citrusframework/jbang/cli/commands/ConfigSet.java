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
import org.citrusframework.jbang.cli.config.ConfigKeys;
import org.citrusframework.jbang.cli.config.ConfigScope;
import org.citrusframework.util.StringUtils;

@CommandDefinition(name = "set", description = "Set a Citrus JBang CLI configuration value", generateHelp = true)
public class ConfigSet extends ConfigCommand {

    @Argument(description = "Configuration entry in key=value format", paramLabel = "<key>=<value>", required = true)
    String assignment;

    @ParentCommand
    CitrusJBangMain parent;

    public ConfigSet() {
        super(null);
    }

    public ConfigSet(CitrusJBangMain main) {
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
        if (assignment == null || assignment.indexOf('=') < 0) {
            throw new IllegalArgumentException("Configuration assignment must use <key>=<value>");
        }

        int separator = assignment.indexOf('=');
        String key = assignment.substring(0, separator).trim();
        String value = assignment.substring(separator + 1).trim();
        if (!StringUtils.hasText(key)) {
            throw new IllegalArgumentException("Configuration assignment must use <key>=<value>");
        }

        boolean known = ConfigKeys.isKnown(key);
        if (known) {
            value = ConfigKeys.normalize(key, value);
        }

        ConfigScope scope = writeScope();
        Properties properties = store().load(scope);
        properties.setProperty(key, value);
        store().store(scope, properties);

        if (!known) {
            printer().printWarn("Unknown configuration key '%s'".formatted(key));
        }
        printer().println("Set %s=%s in %s configuration (%s)".formatted(
                key, value, scope.displayName(), store().file(scope)));
        return 0;
    }
}
