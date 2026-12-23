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
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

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
    void keepsLiveChunkReadsAndReadsRemainderAfterExit(@TempDir Path tempDir) throws Exception {
        Path go = tempDir.resolve("go");
        Process process = new ProcessBuilder("sh", "-c",
                "printf 'first\\n'; while [ ! -f '" + go + "' ]; do sleep 0.05; done; printf 'second\\n'")
                .start();
        ProcessAndOutput processAndOutput = new ProcessAndOutput(process);

        String live = await().atMost(2, TimeUnit.SECONDS)
                .until(processAndOutput::getOutput, "first"::equals);
        Files.createFile(go);

        assertThat(live).isEqualTo("first");
        assertThat(processAndOutput.waitFor()).isEqualTo("firstsecond" + System.lineSeparator());
        assertThat(processAndOutput.getOutput()).isEqualTo("firstsecond" + System.lineSeparator());
    }

    @Test
    public void drainsLargeProcessOutputWithoutBlockingProcessExit() throws Exception {
        Process process = new ProcessBuilder("sh", "-c",
                "i=0; while [ $i -lt 20000 ]; do printf 'line %05d\\n' $i; i=$((i+1)); done")
                .start();
        try {
            ProcessAndOutput processAndOutput = new ProcessAndOutput(process);

            assertThat(process.waitFor(5, TimeUnit.SECONDS)).isTrue();

            String output = processAndOutput.getOutput();
            assertThat(output).startsWith("line 00000" + System.lineSeparator());
            assertThat(output).endsWith("line 19999" + System.lineSeparator());
            assertThat(output.lines().count()).isEqualTo(20000);
        } finally {
            process.destroyForcibly();
        }
    }

    @Test
    public void notifiesOutputListenerWhileProcessIsStillRunning(@TempDir Path tempDir) throws Exception {
        Path go = tempDir.resolve("go");
        Process process = new ProcessBuilder("sh", "-c",
                "printf 'first\\n'; while [ ! -f '" + go + "' ]; do sleep 0.05; done; printf 'second\\n'")
                .start();
        CountDownLatch firstLine = new CountDownLatch(1);
        ProcessAndOutput processAndOutput = new ProcessAndOutput(process, line -> {
            if (line.startsWith("first")) {
                firstLine.countDown();
            }
        });
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            Future<String> output = executor.submit(processAndOutput::waitFor);

            assertThat(firstLine.await(2, TimeUnit.SECONDS)).isTrue();
            assertThat(process.isAlive()).isTrue();

            Files.createFile(go);
            assertThat(output.get(5, TimeUnit.SECONDS))
                    .isEqualTo("first" + System.lineSeparator() + "second" + System.lineSeparator());
        } finally {
            executor.shutdownNow();
            process.destroyForcibly();
        }
    }
}
