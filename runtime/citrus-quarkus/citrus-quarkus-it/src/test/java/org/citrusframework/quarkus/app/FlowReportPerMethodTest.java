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

package org.citrusframework.quarkus.app;

import java.nio.file.Path;
import java.util.List;

import io.quarkus.test.junit.QuarkusTest;
import org.citrusframework.Citrus;
import org.citrusframework.TestCaseRunner;
import org.citrusframework.annotations.CitrusFramework;
import org.citrusframework.annotations.CitrusResource;
import org.citrusframework.base.report.TestFlowReporter;
import org.citrusframework.quarkus.CitrusSupport;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * All methods of a Quarkus test have the same Citrus test name. Each one keeps its own flow report.
 */
@QuarkusTest
@CitrusSupport(applicationPropertiesSupplier = DemoApplicationTest.class)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
public class FlowReportPerMethodTest {

    @CitrusFramework
    private Citrus citrus;

    @CitrusResource
    private TestCaseRunner runner;

    @Test
    @Order(1)
    void firstMethodKeepsTheName() {
        assertEquals("FlowReportPerMethodTest-flow.json", reportFile());
    }

    @Test
    @Order(2)
    void secondMethodGetsAnotherFile() {
        assertTrue(reportFile().matches("FlowReportPerMethodTest-[0-9a-f]{8}-2-flow\\.json"), reportFile());
    }

    private String reportFile() {
        List<String> paths = citrus.getCitrusContext().getTestListeners().getTestListeners().stream()
                .filter(TestFlowReporter.class::isInstance)
                .map(TestFlowReporter.class::cast)
                .flatMap(reporter -> reporter.getReportPaths(runner.getTestCase()).stream())
                .toList();
        assertEquals(1, paths.size());
        return Path.of(paths.get(0)).getFileName().toString();
    }
}
