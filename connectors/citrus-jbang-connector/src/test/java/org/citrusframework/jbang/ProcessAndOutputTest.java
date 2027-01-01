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

import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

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

    @Test
    public void keepsConsumedOutputWhenReaderIsInterrupted() throws Exception {
        Process process = new ProcessBuilder("sh", "-c", "echo first; sleep 2; echo second").start();
        CountDownLatch firstLine = new CountDownLatch(1);
        ProcessAndOutput processAndOutput = new ProcessAndOutput(process, line -> firstLine.countDown());
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            Future<String> output = executor.submit(processAndOutput::waitFor);
            assertThat(firstLine.await(2, TimeUnit.SECONDS)).isTrue();
            executor.shutdownNow();
            assertThat(executor.awaitTermination(1, TimeUnit.SECONDS)).isTrue();
            assertThat(output.isDone()).isTrue();

            assertThat(process.waitFor(5, TimeUnit.SECONDS)).isTrue();
            assertThat(processAndOutput.getOutput())
                    .isEqualTo("first" + System.lineSeparator() + "second" + System.lineSeparator());
        } finally {
            process.destroyForcibly();
        }
    }

    @Test
    public void stopsProcessWhenExecuteIsInterrupted(@TempDir Path tempDir) throws Exception {
        Assumptions.assumeFalse(ProcessLauncher.IS_OS_WINDOWS, "sh does not report the Windows process id");
        Path pidFile = tempDir.resolve("pid");
        CountDownLatch started = new CountDownLatch(1);
        ExecutorService executor = Executors.newSingleThreadExecutor();
        executor.submit(() -> JBangSupport.jbang().execute(
                List.of("sh", "-c", "echo $$ > pid; echo started; sleep 30"), tempDir, null, line -> started.countDown()));
        try {
            assertThat(started.await(60, TimeUnit.SECONDS)).isTrue();
            long pid = Long.parseLong(Files.readString(pidFile).trim());
            executor.shutdownNow();

            await().atMost(5, TimeUnit.SECONDS)
                    .until(() -> ProcessHandle.of(pid).map(ProcessHandle::isAlive).orElse(false), alive -> !alive);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    public void drainsProcessOutputWhenTempDirectoryIsNotWritable(@TempDir Path tempDir) throws Exception {
        // the JVM reads java.io.tmpdir only once, so use a new one
        Path main = Files.writeString(tempDir.resolve("SpillFailure.java"), """
                import org.citrusframework.jbang.ProcessAndOutput;

                public class SpillFailure {
                    public static void main(String[] args) throws Exception {
                        Process process = new ProcessBuilder("sh", "-c",
                                "i=0; while [ $i -lt 20000 ]; do echo line $i; i=$((i+1)); done").start();
                        ProcessAndOutput pao = new ProcessAndOutput(process);
                        int exitCode = process.waitFor();
                        // lines read while the drainer is still adding new ones are not limited by the buffer size
                        for (Thread thread : Thread.getAllStackTraces().keySet()) {
                            if ("jbang-process-output-drainer".equals(thread.getName())) {
                                thread.join();
                            }
                        }
                        String output = pao.getOutput();
                        System.out.println("exit=" + exitCode + " last=" + output.contains("line 19999")
                                + " lines=" + output.lines().count());
                    }
                }
                """);
        Process process = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-Djava.io.tmpdir=" + tempDir.resolve("missing"),
                "-cp", System.getProperty("java.class.path"), main.toString()).redirectErrorStream(true).start();

        assertThat(new ProcessAndOutput(process).waitFor()).contains("exit=0 last=true lines=4096");
    }

    @Test
    public void readsSpilledOutputInChunksUntilEndOfStream() throws Exception {
        // the process closes its output, but is still running, so the output is read in chunks to the end
        Process process = new ProcessBuilder("sh", "-c",
                "i=0; while [ $i -lt 5000 ]; do echo line $i; i=$((i+1)); done; exec >&- 2>&-; sleep 60").start();
        try {
            List<String> lines = new CopyOnWriteArrayList<>();
            ProcessAndOutput processAndOutput = new ProcessAndOutput(process, line -> lines.add(line.trim()));

            await().atMost(30, TimeUnit.SECONDS).pollInterval(10, TimeUnit.MILLISECONDS).until(() -> {
                processAndOutput.getOutput();
                return lines.size() == 5000;
            });
            String output = processAndOutput.getOutput();
            assertThat(process.isAlive()).isTrue();
            assertThat(lines).isEqualTo(IntStream.range(0, 5000).mapToObj(i -> "line " + i).toList());

            // no output is lost or added after the end of the stream
            process.destroyForcibly().waitFor();
            assertThat(processAndOutput.getOutput()).isEqualTo(output);
            assertThat(lines).hasSize(5000);
        } finally {
            process.destroyForcibly();
        }
    }
}
