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

package org.citrusframework.jbang.cli.doctor;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

public class ProcessCommandRunnerTest {

    private final ProcessCommandRunner runner = new ProcessCommandRunner();

    @Test
    public void shouldCaptureProcessOutput() {
        CommandExecution result = runner.run(List.of(javaBinary(), "-version"), Duration.ofSeconds(5));

        Assertions.assertTrue(result.started());
        Assertions.assertTrue(result.succeeded());
        Assertions.assertFalse(result.timedOut());
        Assertions.assertTrue(result.output().toLowerCase().contains("version"));
    }

    @Test
    public void shouldReportMissingCommand() {
        CommandExecution result = runner.run(List.of("citrus-doctor-missing-command"), Duration.ofSeconds(1));

        Assertions.assertFalse(result.started());
        Assertions.assertFalse(result.succeeded());
        Assertions.assertFalse(result.timedOut());
        Assertions.assertFalse(result.output().isBlank());
    }

    @Test
    public void shouldTimeOutLongRunningCommand() {
        Assumptions.assumeFalse(System.getProperty("os.name", "").toLowerCase().contains("win"));

        CommandExecution result = runner.run(List.of("sh", "-c", "sleep 5"), Duration.ofMillis(200));

        Assertions.assertTrue(result.started());
        Assertions.assertTrue(result.timedOut());
        Assertions.assertFalse(result.succeeded());
    }

    private static String javaBinary() {
        String executable = System.getProperty("os.name", "").toLowerCase().contains("win") ? "java.exe" : "java";
        return Path.of(System.getProperty("java.home"), "bin", executable).toString();
    }
}
