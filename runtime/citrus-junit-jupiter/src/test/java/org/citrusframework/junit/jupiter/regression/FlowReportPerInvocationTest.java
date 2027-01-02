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

package org.citrusframework.junit.jupiter.regression;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;

import org.citrusframework.CitrusInstanceManager;
import org.citrusframework.junit.jupiter.CitrusExtension;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Isolated;
import org.junit.platform.engine.discovery.DiscoverySelectors;
import org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder;
import org.junit.platform.launcher.core.LauncherFactory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Each invocation of a test keeps its own flow report, also when Surefire runs the test again in the same JVM.
 */
@Isolated("Changes the report directory of the JVM")
class FlowReportPerInvocationTest {

    private static final String REPORT_DIRECTORY_PROPERTY = "citrus.report.directory";

    @TempDir
    private Path reportDirectory;

    private String previousReportDirectory;

    @BeforeEach
    void setUp() {
        reset();
        FlowReportPerInvocationSample.RUNS.set(0);
        FlowReportPerInvocationSample.PRINTED.clear();
        previousReportDirectory = System.getProperty(REPORT_DIRECTORY_PROPERTY);
        System.setProperty(REPORT_DIRECTORY_PROPERTY, reportDirectory.toString());
    }

    @AfterEach
    void tearDown() {
        reset();
        if (previousReportDirectory == null) {
            System.clearProperty(REPORT_DIRECTORY_PROPERTY);
        } else {
            System.setProperty(REPORT_DIRECTORY_PROPERTY, previousReportDirectory);
        }
    }

    @Test
    void shouldWriteReportOfEachInvocationToPrintedFile() throws IOException {
        runSample();
        runSample();

        Map<String, String> printed = FlowReportPerInvocationSample.PRINTED;
        assertEquals(Set.of("failure 1", "failure 2", "failure 3", "failure 4"), printed.keySet());
        assertEquals(4, Set.copyOf(printed.values()).size(), printed.toString());
        for (Map.Entry<String, String> failure : printed.entrySet()) {
            String report = Files.readString(Path.of(failure.getValue()));
            assertTrue(report.contains(failure.getKey()), report);
        }
        assertEquals("FlowReportPerInvocationSample.repeated-flow.json", Path.of(printed.get("failure 1")).getFileName().toString());
    }

    private static void runSample() {
        LauncherFactory.create().execute(LauncherDiscoveryRequestBuilder.request()
                .selectors(DiscoverySelectors.selectClass(FlowReportPerInvocationSample.class))
                .build());
    }

    private static void reset() {
        CitrusExtension.reset();
        CitrusInstanceManager.reset();
    }
}
