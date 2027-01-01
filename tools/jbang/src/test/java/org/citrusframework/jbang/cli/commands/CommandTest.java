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
import java.nio.file.Paths;

import org.citrusframework.exceptions.CitrusRuntimeException;
import org.citrusframework.jbang.cli.CitrusJBangMain;
import org.citrusframework.jbang.cli.Printer;
import org.citrusframework.jbang.cli.StringPrinter;
import org.citrusframework.jbang.cli.config.ConfigStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;

public class CommandTest {

    protected final Path workingDir = Paths.get("target").toAbsolutePath();
    @TempDir
    Path configDir;
    protected ConfigStore configStore;
    protected StringPrinter printer;

    @BeforeEach
    public void setup() {
        printer = new StringPrinter();
        configStore = new ConfigStore(
                configDir.resolve("global/citrus-cli.properties"),
                configDir.resolve("local/citrus-cli.properties"));
    }

    /**
     * Creates CitrusJBangMain instance ready for unit testing.
     * Automatically sets the out printer.
     */
    protected CitrusJBangMain createCitrusJBangMain() {
        return createCitrusJBangMain(0);
    }

    /**
     * Creates CitrusJBangMain instance ready for unit testing.
     * Automatically sets the out printer.
     */
    protected CitrusJBangMain createCitrusJBangMain(int expectedExitCode) {
        return new CitrusJBangMain() {
            @Override
            public void quit(int exitCode) {
                if (exitCode != expectedExitCode) {
                    throw new CitrusRuntimeException("Unexpected exit code: " + exitCode);
                }
            }

            @Override
            public int execute(String... args) {
                int exitCode = super.execute(args);
                if (exitCode != expectedExitCode) {
                    throw new CitrusRuntimeException("Unexpected exit code: " + exitCode);
                }
                return exitCode;
            }

            @Override
            public Printer getOut() {
                return printer;
            }

            @Override
            public ConfigStore getConfigStore() {
                return configStore;
            }
        };
    }
}
