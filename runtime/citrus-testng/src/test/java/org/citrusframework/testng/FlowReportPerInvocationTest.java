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

package org.citrusframework.testng;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;

import org.testng.Assert;
import org.testng.TestNG;
import org.testng.annotations.Test;

/**
 * Each row of a data provider and each attempt of a test keeps its own flow report.
 */
public class FlowReportPerInvocationTest {

    private static final String REPORT_DIRECTORY_PROPERTY = "citrus.report.directory";

    @Test
    public void shouldWriteReportOfEachRowToPrintedFile() throws IOException {
        run(FlowReportPerInvocationSamples.RowsSample.class);

        assertReports("row first", "row second", "row third");
    }

    @Test
    public void shouldWriteReportOfEachAttemptToPrintedFile() throws IOException {
        run(FlowReportPerInvocationSamples.RetrySample.class);

        assertReports("attempt 1", "attempt 2");
    }

    private static void assertReports(String... failures) throws IOException {
        Assert.assertEquals(FlowReportPerInvocationSamples.PRINTED.keySet(), Set.of(failures));
        Assert.assertEquals(Set.copyOf(FlowReportPerInvocationSamples.PRINTED.values()).size(), failures.length, FlowReportPerInvocationSamples.PRINTED.toString());
        for (Map.Entry<String, String> failure : FlowReportPerInvocationSamples.PRINTED.entrySet()) {
            String report = Files.readString(Path.of(failure.getValue()));
            Assert.assertTrue(report.contains(failure.getKey()), report);
        }
    }

    private static void run(Class<?> sample) throws IOException {
        FlowReportPerInvocationSamples.PRINTED.clear();
        Path reportDirectory = Files.createTempDirectory(Files.createDirectories(Path.of("target", "flow-report-per-invocation")), sample.getSimpleName());
        String previous = System.getProperty(REPORT_DIRECTORY_PROPERTY);
        System.setProperty(REPORT_DIRECTORY_PROPERTY, reportDirectory.toString());
        try {
            TestNG testNG = new TestNG(false);
            testNG.setTestClasses(new Class<?>[] {sample});
            testNG.run();
        } finally {
            if (previous == null) {
                System.clearProperty(REPORT_DIRECTORY_PROPERTY);
            } else {
                System.setProperty(REPORT_DIRECTORY_PROPERTY, previous);
            }
        }
    }
}
