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

package org.citrusframework.jbang;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

class ProcessAndOutputTest {

    @Test
    void readsCompleteOutputWhenExitWatcherAndReporterReadConcurrently() throws Exception {
        for (int iteration = 0; iteration < 200; iteration++) {
            Process process = new ProcessBuilder("sh", "-c", "printf 'first\\nsecond\\nthird\\n'").start();
            ProcessAndOutput processAndOutput = new ProcessAndOutput(process);
            process.waitFor();

            ExecutorService executor = Executors.newFixedThreadPool(2);
            try {
                CountDownLatch start = new CountDownLatch(1);
                Future<String> reporter = executor.submit(() -> {
                    start.await();
                    return processAndOutput.getOutput();
                });
                Future<String> watcher = executor.submit(() -> {
                    start.await();
                    return processAndOutput.waitFor();
                });

                start.countDown();
                assertThat(reporter.get()).isEqualTo("first" + System.lineSeparator()
                        + "second" + System.lineSeparator()
                        + "third" + System.lineSeparator());
                assertThat(watcher.get()).isEqualTo("first" + System.lineSeparator()
                        + "second" + System.lineSeparator()
                        + "third" + System.lineSeparator());
                assertThat(processAndOutput.getOutput()).isEqualTo("first" + System.lineSeparator()
                        + "second" + System.lineSeparator()
                        + "third" + System.lineSeparator());
            } finally {
                executor.shutdownNow();
            }
        }
    }

    @Test
    void keepsLiveChunkReadsAndReadsRemainderAfterExit() throws Exception {
        Process process = new ProcessBuilder("sh", "-c", "printf 'first\\n'; read; printf 'second\\n'")
                .redirectInput(ProcessBuilder.Redirect.PIPE)
                .start();
        ProcessAndOutput processAndOutput = new ProcessAndOutput(process);

        String live = await().atMost(2, TimeUnit.SECONDS)
                .until(processAndOutput::getOutput, "first"::equals);
        process.getOutputStream().write('\n');
        process.getOutputStream().flush();
        process.getOutputStream().close();

        assertThat(live).isEqualTo("first");
        assertThat(processAndOutput.waitFor()).isEqualTo("firstsecond" + System.lineSeparator());
        assertThat(processAndOutput.getOutput()).isEqualTo("firstsecond" + System.lineSeparator());
    }
}
