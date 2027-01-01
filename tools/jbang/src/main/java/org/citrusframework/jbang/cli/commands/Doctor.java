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

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import com.github.freva.asciitable.AsciiTable;
import com.github.freva.asciitable.Column;
import com.github.freva.asciitable.HorizontalAlign;
import org.aesh.command.CommandDefinition;
import org.aesh.command.CommandException;
import org.aesh.command.CommandResult;
import org.aesh.command.invocation.CommandInvocation;
import org.aesh.command.option.Option;
import org.aesh.command.option.ParentCommand;
import org.citrusframework.jbang.cli.CitrusJBangMain;
import org.citrusframework.jbang.cli.JsonSupport;
import org.citrusframework.jbang.cli.LoggingSupport;
import org.citrusframework.jbang.cli.doctor.CheckResult;
import org.citrusframework.jbang.cli.doctor.CheckStatus;
import org.citrusframework.jbang.cli.doctor.DoctorChecks;

@CommandDefinition(name = "doctor", description = "Run environment health checks", generateHelp = true)
public class Doctor extends CitrusCommand {

    @Option(name = "json", description = "Output as JSON", hasValue = false)
    boolean json;

    @ParentCommand
    CitrusJBangMain parent;

    private final Supplier<List<CheckResult>> checkRunner;

    public Doctor() {
        this(null, null);
    }

    public Doctor(CitrusJBangMain main) {
        this(main, null);
    }

    Doctor(CitrusJBangMain main, Supplier<List<CheckResult>> checkRunner) {
        super(main);
        this.checkRunner = checkRunner;
    }

    @Override
    public CitrusJBangMain getMain() {
        if (super.getMain() == null) {
            setMain(parent);
        }
        return super.getMain();
    }

    @Override
    public CommandResult execute(CommandInvocation invocation)
            throws CommandException, InterruptedException {
        return result(call());
    }

    int call() {
        // Doctor prints its own report; keep stdout clean for --json and the table.
        LoggingSupport.configureLog("off", false, null);
        try {
            List<CheckResult> results = checkRunner().get();
            boolean passed = results.stream().noneMatch(result -> result.status() == CheckStatus.FAIL);
            if (json) {
                printJson(results, passed);
            } else {
                printTable(results, passed);
            }
            return passed ? 0 : 1;
        } catch (Exception e) {
            if (json) {
                printJsonError(message(e));
            } else {
                System.err.println("Failed to run health checks: " + message(e));
            }
            return 1;
        }
    }

    private Supplier<List<CheckResult>> checkRunner() {
        return checkRunner != null ? checkRunner : DoctorChecks.defaults()::runAll;
    }

    private void printTable(List<CheckResult> results, boolean passed) {
        printer().println("Citrus Doctor - Environment Health Check");
        printer().println();
        printer().println(AsciiTable.getTable(AsciiTable.NO_BORDERS, results, Arrays.asList(
                new Column().header("CHECK").headerAlign(HorizontalAlign.CENTER).dataAlign(HorizontalAlign.LEFT)
                        .with(CheckResult::check),
                new Column().header("STATUS").headerAlign(HorizontalAlign.CENTER).dataAlign(HorizontalAlign.LEFT)
                        .with(result -> result.status().label()),
                new Column().header("DETAILS").headerAlign(HorizontalAlign.CENTER).dataAlign(HorizontalAlign.LEFT)
                        .with(CheckResult::details))));
        printer().println();
        printer().println(summary(results, passed));
    }

    private void printJson(List<CheckResult> results, boolean passed) throws Exception {
        Map<String, Object> output = new LinkedHashMap<>();
        output.put("checks", results);
        output.put("passed", passed);
        printer().println(JsonSupport.json().writeValueAsString(output));
    }

    private void printJsonError(String error) {
        Map<String, Object> output = new LinkedHashMap<>();
        output.put("checks", List.of());
        output.put("passed", false);
        output.put("error", error);
        try {
            printer().println(JsonSupport.json().writeValueAsString(output));
        } catch (Exception e) {
            System.err.println("Failed to run health checks: " + error);
        }
    }

    private static String summary(List<CheckResult> results, boolean passed) {
        if (!passed) {
            return "One or more critical checks failed.";
        }
        if (results.stream().anyMatch(result -> result.status() == CheckStatus.WARN)) {
            return "All critical checks passed with warnings.";
        }
        return "All checks passed.";
    }

    private static String message(Throwable throwable) {
        String message = throwable.getMessage();
        return message == null || message.isBlank() ? throwable.getClass().getSimpleName() : message;
    }
}
