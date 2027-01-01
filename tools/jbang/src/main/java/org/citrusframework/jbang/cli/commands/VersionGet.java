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

import org.aesh.command.CommandDefinition;
import org.aesh.command.CommandResult;
import org.aesh.command.invocation.CommandInvocation;
import org.aesh.command.option.ParentCommand;
import org.citrusframework.CitrusVersion;
import org.citrusframework.jbang.cli.CitrusJBangMain;
import org.citrusframework.jbang.cli.version.JBangVersion;

@CommandDefinition(name = "get", description = "Show the currently active Citrus version", generateHelp = true)
public class VersionGet extends CitrusCommand {

    @ParentCommand
    CitrusJBangMain parent;

    public VersionGet() {
        super(null);
    }

    public VersionGet(CitrusJBangMain main) {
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
    public CommandResult execute(CommandInvocation invocation) throws org.aesh.command.CommandException, InterruptedException {
        try {
            return result(call());
        } catch (Exception e) {
            printer().printErr("Failed to get Citrus version: " + e.getMessage());
            return CommandResult.FAILURE;
        }
    }

    int call() {
        printer().println("Citrus version: " + CitrusVersion.version());
        printer().println("Java version: " + System.getProperty("java.version", "unknown"));
        printer().println("JBang version: " + JBangVersion.detect());
        return 0;
    }
}
