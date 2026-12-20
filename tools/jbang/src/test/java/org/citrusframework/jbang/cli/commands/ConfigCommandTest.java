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

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import org.citrusframework.jbang.cli.StringPrinter;
import org.citrusframework.jbang.cli.config.ConfigScope;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class ConfigCommandTest extends CommandTest {

    @Test
    public void shouldSetGetListAndUnsetGlobalConfig() throws Exception {
        String path = configStore.file(ConfigScope.GLOBAL).toString();

        String setOutput = run("config", "set", "dsl=yaml");
        assertTrue(setOutput.contains("Set dsl=yaml in global configuration (" + path + ")"), setOutput);
        assertTrue(Files.exists(configStore.file(ConfigScope.GLOBAL)));

        assertEquals("yaml", run("config", "get", "dsl"));
        assertTrue(run("config", "list").contains("dsl=yaml"));

        String unsetOutput = run("config", "unset", "dsl");
        assertTrue(unsetOutput.contains("Removed dsl from global configuration (" + path + ")"), unsetOutput);
        assertEquals("No configuration set", run("config", "list"));
    }

    @Test
    public void shouldPreferLocalConfigurationOverGlobal() throws Exception {
        run("config", "set", "logging-level=INFO");
        run("config", "set", "logging-level=DEBUG", "--local");

        assertEquals("DEBUG", run("config", "get", "logging-level"));
        assertEquals("INFO", run("config", "get", "logging-level", "--global"));
        assertEquals("DEBUG", run("config", "get", "logging-level", "--local"));

        String list = run("config", "list");
        assertTrue(list.contains("logging-level=DEBUG"), list);
        assertFalse(list.contains("logging-level=INFO"), list);
        assertEquals("logging-level=DEBUG", run("config", "list", "--local"));
        assertEquals("logging-level=INFO", run("config", "list", "--global"));

        run("config", "unset", "logging-level", "--local");
        assertEquals("INFO", run("config", "get", "logging-level"));
        assertEquals("INFO", run("config", "get", "logging-level", "--global"));
    }

    @Test
    public void shouldDefaultWritesToGlobalAndKeepLocalUnsetScoped() throws Exception {
        run("config", "set", "runtime=quarkus");
        assertTrue(configStore.load(ConfigScope.GLOBAL).containsKey("runtime"));
        assertFalse(Files.exists(configStore.file(ConfigScope.LOCAL)));

        run("config", "set", "runtime=junit5", "--local");
        run("config", "unset", "runtime", "--local");
        assertTrue(configStore.load(ConfigScope.GLOBAL).containsKey("runtime"));
        assertFalse(configStore.load(ConfigScope.LOCAL).containsKey("runtime"));
    }

    @Test
    public void shouldNormalizeKnownValues() throws Exception {
        run("config", "set", "dsl=YAML");
        assertEquals("yaml", configStore.load(ConfigScope.GLOBAL).getProperty("dsl"));
        assertEquals("yaml", run("config", "get", "dsl"));

        run("config", "set", "logging-level=debug");
        assertEquals("DEBUG", configStore.load(ConfigScope.GLOBAL).getProperty("logging-level"));
        assertEquals("DEBUG", run("config", "get", "logging-level"));
    }

    @Test
    public void shouldRejectInvalidKnownValueWithoutCreatingFile() throws Exception {
        String output = run(1, "config", "set", "dsl=cobol");

        assertTrue(output.contains("Invalid value 'cobol'"), output);
        assertFalse(Files.exists(configStore.file(ConfigScope.GLOBAL)));
        assertFalse(Files.exists(configStore.file(ConfigScope.LOCAL)));
    }

    @Test
    public void shouldWarnAndStoreUnknownKey() throws Exception {
        run("config", "set", "my.key=x");

        assertTrue(printer.getWarningOutput().contains("Unknown configuration key 'my.key'"),
                printer.getWarningOutput());
        assertEquals("x", run("config", "get", "my.key"));
    }

    @Test
    public void shouldRoundTripValueContainingEquals() throws Exception {
        String value = "corp:https://repo.example.com/maven?a=b";
        run("config", "set", "repos=" + value);

        assertEquals(value, run("config", "get", "repos"));
    }

    @Test
    public void shouldAllowLocalEmptyReposToClearGlobal() throws Exception {
        run("config", "set", "repos=https://repo.example.com/maven");
        run("config", "set", "repos=", "--local");

        assertEquals("", configStore.load(ConfigScope.LOCAL).getProperty("repos"));
        assertTrue(run("config", "list").contains("repos="));
        assertEquals("", configStore.resolve("repos", null, null));
    }

    @Test
    public void shouldRejectInvalidRepositoryAndVersionValues() throws Exception {
        String repoOutput = run(1, "config", "set", "repos=corp:");
        assertTrue(repoOutput.contains("missing a URL"), repoOutput);
        assertFalse(Files.exists(configStore.file(ConfigScope.GLOBAL)));

        String versionOutput = run(1, "config", "set", "citrus-version=latest");
        assertTrue(versionOutput.contains("Invalid value"), versionOutput);
        assertFalse(Files.exists(configStore.file(ConfigScope.GLOBAL)));
    }

    @Test
    public void shouldFailOnMissingKeyForGetAndUnset() throws Exception {
        String getOutput = run(1, "config", "get", "dsl");
        assertTrue(getOutput.contains("Configuration key 'dsl' is not set"), getOutput);

        String unsetOutput = run(1, "config", "unset", "dsl");
        assertTrue(unsetOutput.contains("Configuration key 'dsl' is not set"), unsetOutput);
    }

    @Test
    public void shouldRejectConflictingScopeFlagsOnEachSubcommand() throws Exception {
        String[][] commands = {
                {"set", "dsl=yaml"},
                {"get", "dsl"},
                {"list"},
                {"unset", "dsl"}
        };

        for (String[] command : commands) {
            String output;
            if (command.length > 1) {
                output = run(1, "config", command[0], command[1], "--global", "--local");
            } else {
                output = run(1, "config", command[0], "--global", "--local");
            }
            assertTrue(output.contains("--global") && output.contains("--local"), output);
        }
    }

    @Test
    public void shouldRejectMalformedAssignment() throws Exception {
        String missingValue = run(1, "config", "set", "dsl");
        assertTrue(missingValue.contains("<key>=<value>"), missingValue);

        String missingKey = run(1, "config", "set", "=yaml");
        assertTrue(missingKey.contains("<key>=<value>"), missingKey);
    }

    @Test
    public void shouldFailCleanlyOnMalformedGlobalFileWithoutChangingIt() throws Exception {
        Files.createDirectories(configStore.file(ConfigScope.GLOBAL).getParent());
        byte[] original = "dsl=\\uZZZZ\n".getBytes(StandardCharsets.UTF_8);
        Files.write(configStore.file(ConfigScope.GLOBAL), original);

        String output = run(1, "config", "set", "runtime=quarkus");

        assertTrue(output.contains("Failed to read configuration file"), output);
        assertTrue(output.contains(configStore.file(ConfigScope.GLOBAL).toString()), output);
        assertArrayEquals(original, Files.readAllBytes(configStore.file(ConfigScope.GLOBAL)));
    }

    @Test
    public void shouldReadListAndUnsetHandEditedInvalidValueWithoutValidation() throws Exception {
        Files.createDirectories(configStore.file(ConfigScope.GLOBAL).getParent());
        Files.writeString(configStore.file(ConfigScope.GLOBAL), "dsl=cobol\n", StandardCharsets.UTF_8);

        assertEquals("cobol", run("config", "get", "dsl"));
        assertTrue(run("config", "list").contains("dsl=cobol"));

        run("config", "unset", "dsl");
        assertFalse(configStore.load(ConfigScope.GLOBAL).containsKey("dsl"));
    }

    private String run(String... args) {
        return run(0, args);
    }

    private String run(int expectedExitCode, String... args) {
        printer = new StringPrinter();
        createCitrusJBangMain(expectedExitCode).execute(args);
        return printer.getOutput();
    }
}
