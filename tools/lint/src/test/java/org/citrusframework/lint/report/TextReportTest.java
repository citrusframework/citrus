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

package org.citrusframework.lint.report;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.citrusframework.lint.LintRequest;
import org.citrusframework.lint.LintRunner;
import org.citrusframework.lint.report.TextReport.Level;
import org.citrusframework.lint.report.TextReport.Line;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TextReportTest {
    @Test
    void rendersLocatedDiagnosticsAndCountsEvenWithThresholdsDisabled(@TempDir Path base) throws IOException {
        Files.writeString(base.resolve("PaymentTest.xml"), "<test name='payment'><actions><receive\n"
                + "\n".repeat(21) + "endpoint\n      =\"paymentEndpoint\"/></actions></test>");
        Files.writeString(base.resolve("OrderTest.citrus.yaml"), "name: order\nactions:\n  - echo:\n"
                + "\n".repeat(8) + "      message:   ${orderNumber}");
        var request = new LintRequest(base, List.of(base), List.of(), List.of(), List.of(), false, false);
        var lines = TextReport.lines(new LintRunner().run(request));
        assertEquals(List.of(
                new Line(Level.INFO, "Analyzing 1 YAML and 1 XML test files"),
                new Line(Level.INFO, "Validating Citrus DSL semantics"),
                new Line(Level.ERROR, "OrderTest.citrus.yaml:[12,18] error [variable-undefined] Undefined variable 'orderNumber'"),
                new Line(Level.ERROR, "PaymentTest.xml:[24,9] error [endpoint-unresolved] Unresolved endpoint 'paymentEndpoint'"),
                new Line(Level.INFO, "Analyzed 2 files"),
                new Line(Level.INFO, "2 errors, 0 warnings")), lines);
    }

    @Test
    void marksPartialReports(@TempDir Path base) {
        var request = new LintRequest(base, List.of(Path.of("missing")), List.of(), List.of(), List.of(), false, false);
        var lines = TextReport.lines(new LintRunner().run(request));
        assertEquals(Level.ERROR, lines.get(2).level());
        assertTrue(lines.getLast().text().contains("incomplete"));
    }
}
