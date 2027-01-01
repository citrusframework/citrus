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

import java.nio.file.Path;
import java.util.List;

import org.aesh.command.CommandDefinition;
import org.aesh.command.CommandResult;
import org.aesh.command.invocation.CommandInvocation;
import org.aesh.command.option.Arguments;
import org.aesh.command.option.Option;
import org.aesh.command.option.OptionList;
import org.aesh.command.option.ParentCommand;
import org.citrusframework.jbang.cli.CitrusJBangMain;
import org.citrusframework.lint.LintRequest;
import org.citrusframework.lint.LintRunner;
import org.citrusframework.lint.report.TextReport;

@CommandDefinition(name = "lint", description = "Validate Citrus YAML and XML without running tests", generateHelp = true)
public class Lint extends CitrusCommand {

    @Arguments(description = "Files or directories to lint (default: src/test/resources)", paramLabel = "paths")
    List<String> paths = List.of();

    @OptionList(name = "resource-root", description = "Additional local template directory (repeatable)")
    List<String> roots = List.of();

    @OptionList(name = "external-variable", description = "External variable name (repeatable)")
    List<String> variables = List.of();

    @OptionList(name = "external-endpoint", description = "External endpoint pattern (repeatable)")
    List<String> endpoints = List.of();

    @Option(name = "fail-on-error", defaultValue = "true", allowedValues = {"true", "false"}, description = "Fail on errors (true or false, default true)")
    String failOnError;

    @Option(name = "fail-on-warning", defaultValue = "false", allowedValues = {"true", "false"}, description = "Fail on warnings (true or false, default false)")
    String failOnWarning;

    @ParentCommand
    CitrusJBangMain parent;

    public Lint() {
    }

    public Lint(CitrusJBangMain main) {
        super(main);
    }

    @Override
    public CitrusJBangMain getMain() {
        return super.getMain() == null ? parent : super.getMain();
    }

    @Override
    public CommandResult execute(CommandInvocation invocation) {
        var request = new LintRequest(Path.of(""), paths.stream().map(Path::of).toList(),
                roots.stream().map(Path::of).toList(), variables, endpoints,
                Boolean.parseBoolean(failOnError), Boolean.parseBoolean(failOnWarning));
        var result = new LintRunner().run(request);
        TextReport.lines(result).forEach(line -> printer().println(line.text()));
        return switch (result.outcome()) {
            case PASS -> CommandResult.SUCCESS;
            case FINDINGS -> CommandResult.FAILURE;
            case INCOMPLETE -> CommandResult.USAGE_ERROR;
        };
    }
}
