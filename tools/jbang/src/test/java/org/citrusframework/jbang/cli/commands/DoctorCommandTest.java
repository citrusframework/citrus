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

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;
import org.apache.logging.log4j.core.layout.PatternLayout;
import org.citrusframework.jbang.cli.CitrusJBangMain;
import org.citrusframework.jbang.cli.JsonSupport;
import org.citrusframework.jbang.cli.LoggingSupport;
import org.citrusframework.jbang.cli.doctor.CheckResult;
import org.citrusframework.jbang.cli.doctor.CheckStatus;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;

public class DoctorCommandTest extends CommandTest {

    @Test
    public void shouldRenderTableAndPass() {
        Doctor doctor = doctor(() -> List.of(
                new CheckResult("Java", CheckStatus.OK, "21.0.2"),
                new CheckResult("Maven", CheckStatus.OK, "3.9.9")));

        Assertions.assertEquals(0, doctor.call());
        String output = printer.getOutput();
        Assertions.assertTrue(output.contains("Citrus Doctor"));
        Assertions.assertTrue(output.contains("CHECK"));
        Assertions.assertTrue(output.contains("STATUS"));
        Assertions.assertTrue(output.contains("DETAILS"));
        Assertions.assertTrue(output.contains("✓ OK"));
        Assertions.assertTrue(output.contains("All checks passed."));
    }

    @Test
    public void shouldRenderJson() {
        Doctor doctor = doctor(() -> List.of(
                new CheckResult("Java", CheckStatus.OK, "21.0.2"),
                new CheckResult("Maven", CheckStatus.OK, "3.9.9")));
        doctor.json = true;

        Assertions.assertEquals(0, doctor.call());
        JsonNode json = JsonSupport.json().readTree(printer.getOutput());
        Assertions.assertTrue(json.path("passed").asBoolean());
        Assertions.assertEquals(2, json.path("checks").size());
        Assertions.assertEquals("Java", json.path("checks").get(0).path("check").asString());
        Assertions.assertEquals("OK", json.path("checks").get(0).path("status").asString());
    }

    @Test
    public void shouldFailWhenAnyCheckFails() {
        Doctor doctor = doctor(() -> List.of(new CheckResult("Java", CheckStatus.FAIL, "requires Java 21")));

        Assertions.assertEquals(1, doctor.call());
        Assertions.assertTrue(printer.getOutput().contains("✗ FAIL"));
        Assertions.assertTrue(printer.getOutput().contains("One or more critical checks failed."));
    }

    @Test
    public void shouldWarnWithoutFailing() {
        Doctor doctor = doctor(() -> List.of(new CheckResult("Docker/Podman", CheckStatus.WARN, "not available")));

        Assertions.assertEquals(0, doctor.call());
        Assertions.assertTrue(printer.getOutput().contains("⚠ WARN"));
        Assertions.assertTrue(printer.getOutput().contains("All critical checks passed with warnings."));
    }

    @Test
    public void shouldPrintHelp() {
        CitrusJBangMain main = createCitrusJBangMain();
        PrintStream originalOut = System.out;
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        try {
            System.setOut(new PrintStream(captured, true));
            main.execute("doctor", "--help");
        } finally {
            System.setOut(originalOut);
        }

        String output = captured.toString();
        Assertions.assertTrue(output.contains("doctor"));
        Assertions.assertTrue(output.contains("--json"));
    }

    @Test
    public void shouldSilenceLoggingForJsonOutput() throws Exception {
        LoggingSupport.configureLog("info", false, null);
        Logger rootLogger = (Logger) LogManager.getRootLogger();
        List<LogEvent> events = new ArrayList<>();
        AbstractAppender appender = new AbstractAppender("capture", null, PatternLayout.newBuilder().build(), false, Property.EMPTY_ARRAY) {
            @Override
            public void append(LogEvent event) {
                events.add(event.toImmutable());
            }
        };
        appender.start();
        rootLogger.addAppender(appender);
        Doctor doctor = doctor(() -> {
            LoggerFactory.getLogger(DoctorCommandTest.class).info("probe log line");
            return List.of(new CheckResult("Java", CheckStatus.OK, "21.0.2"));
        });
        doctor.json = true;

        int exitCode;
        try {
            exitCode = doctor.call();
        } finally {
            rootLogger.removeAppender(appender);
            appender.stop();
        }

        Assertions.assertEquals(0, exitCode);
        Assertions.assertTrue(events.isEmpty());
        JsonNode json = JsonSupport.json().readTree(printer.getOutput());
        Assertions.assertTrue(json.path("passed").asBoolean());
    }

    @Test
    public void shouldEmitJsonErrorWhenChecksThrow() {
        Doctor doctor = doctor(() -> {
            throw new IllegalStateException("boom");
        });
        doctor.json = true;

        Assertions.assertEquals(1, doctor.call());
        JsonNode json = JsonSupport.json().readTree(printer.getOutput());
        Assertions.assertFalse(json.path("passed").asBoolean());
        Assertions.assertEquals(0, json.path("checks").size());
        Assertions.assertEquals("boom", json.path("error").asString());
    }

    @Test
    public void shouldWriteTableErrorToStderr() {
        Doctor doctor = doctor(() -> {
            throw new IllegalStateException("boom");
        });
        PrintStream originalErr = System.err;
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        int exitCode;
        try {
            System.setErr(new PrintStream(captured, true));
            exitCode = doctor.call();
        } finally {
            System.setErr(originalErr);
        }

        Assertions.assertEquals(1, exitCode);
        Assertions.assertEquals("", printer.getOutput());
        Assertions.assertTrue(captured.toString().contains("Failed to run health checks: boom"));
    }

    private Doctor doctor(Supplier<List<CheckResult>> results) {
        return new Doctor(createCitrusJBangMain(), results);
    }
}
