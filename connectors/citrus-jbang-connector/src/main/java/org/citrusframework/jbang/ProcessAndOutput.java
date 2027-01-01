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

import org.awaitility.core.ConditionTimeoutException;
import org.citrusframework.exceptions.CitrusRuntimeException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Process wrapper also holds the output that has been produced by the completed process.
 */
public class ProcessAndOutput {

    /**
     * Logger
     */
    private static final Logger LOG = LoggerFactory.getLogger(ProcessAndOutput.class);

    private final Process process;
    private String output = "";

    private final ProcessOutputListener outputListener;

    private BufferedReader reader;

    private final boolean pipeBacked;
    private final SpoolingLineBuffer outputLines = new SpoolingLineBuffer();
    private boolean pipeOutputDrained;
    private volatile IOException outputReadError;

    public ProcessAndOutput(Process process) {
        this(process, null, null);
    }

    public ProcessAndOutput(Process process, ProcessOutputListener outputListener) {
        this(process, null, outputListener);
    }

    public ProcessAndOutput(Process process, File outputFile) {
        this(process, outputFile, null);
    }

    public ProcessAndOutput(Process process, File outputFile, ProcessOutputListener outputListener) {
        this.process = process;
        this.outputListener = outputListener;
        this.pipeBacked = outputFile == null;

        if (outputFile != null) {
            try {
                this.reader = new BufferedReader(new InputStreamReader(new FileInputStream(outputFile)));
            } catch (FileNotFoundException e) {
                throw new CitrusRuntimeException(String.format("Failed to access process output file %s", outputFile.getName()), e);
            }
        } else {
            this.reader = new BufferedReader(new InputStreamReader(process.getInputStream()));
            startPipeDrainer();
        }
    }

    private void startPipeDrainer() {
        BufferedReader pipeReader = this.reader;
        Thread outputDrainer = new Thread(() -> {
            try {
                String line;
                while ((line = pipeReader.readLine()) != null) {
                    outputLines.add(line);
                }
            } catch (IOException e) {
                outputReadError = e;
            } finally {
                try {
                    pipeReader.close();
                } catch (IOException e) {
                    LOG.debug("Failed to close JBang process output reader", e);
                } finally {
                    outputLines.finish();
                }
            }
        }, "jbang-process-output-drainer");
        outputDrainer.setDaemon(true);
        outputDrainer.start();
    }

    public Process getProcess() {
        return process;
    }

    public synchronized String getOutput() {
        if (process.isAlive()) {
            readChunk();
        } else if (pipeBacked || reader != null) {
            readAllAndClose();
        }

        return output;
    }

    public String waitFor() throws InterruptedException {
        readAllAndClose();

        process.waitFor();

        synchronized (this) {
            return output;
        }
    }

    /**
     * Reads process output until EOF and closes the stream reader.
     */
    private synchronized void readAllAndClose() {
        if (pipeBacked) {
            readAllPipeOutput();
            return;
        }

        if (reader == null) {
            return;
        }

        String line;
        StringBuilder builder = new StringBuilder();
        try {
            while ((line = reader.readLine()) != null) {
                builder.append(line).append(System.lineSeparator());
                if (outputListener != null) {
                    outputListener.handle(line + System.lineSeparator());
                }
            }

            if (!builder.isEmpty()) {
                output += builder;
            }
        } catch (IOException e) {
            throw new CitrusRuntimeException("Failed to get JBang process output", e);
        } finally {
            try {
                reader.close();
            } catch (IOException e) {
                LOG.debug("Failed to close JBang process output reader", e);
            } finally {
                reader = null;
            }
        }
    }

    /**
     * Reads a chunk of process output. Either reads maximum amount of lines or returns when reader is not ready (e.g.
     * no process output available). Chunk is added to the cached process output.
     */
    private void readChunk() {
        if (pipeBacked) {
            readPipeChunk();
            return;
        }

        String line;
        int read = 1;
        int maxRead = 100;
        StringBuilder builder = new StringBuilder();
        try {
            while (read <= maxRead && reader.ready() && (line = reader.readLine()) != null) {
                builder.append(line).append(System.lineSeparator());
                if (outputListener != null) {
                    outputListener.handle(line + System.lineSeparator());
                }
                read++;
            }
        } catch (IOException e) {
            throw new CitrusRuntimeException("Failed to get JBang process output", e);
        }

        if (!builder.isEmpty()) {
            if (output == null) {
                output = builder.toString();
            } else {
                output += builder.toString().stripTrailing();
            }
        }
    }

    private void readAllPipeOutput() {
        if (pipeOutputDrained) {
            checkPipeReadError();
            return;
        }

        String line;
        StringBuilder builder = new StringBuilder();
        try {
            while ((line = outputLines.take()) != null) {
                builder.append(line).append(System.lineSeparator());
                if (outputListener != null) {
                    outputListener.handle(line + System.lineSeparator());
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CitrusRuntimeException("Failed to get JBang process output", e);
        } catch (IOException e) {
            throw new CitrusRuntimeException("Failed to get JBang process output", e);
        } finally {
            // the lines are no longer in the buffer, so keep them also when reading fails
            if (!builder.isEmpty()) {
                output += builder;
            }
        }

        pipeOutputDrained = true;
        outputLines.close();
        checkPipeReadError();
    }

    private void readPipeChunk() {
        String line;
        int read = 1;
        int maxRead = 100;
        StringBuilder builder = new StringBuilder();
        try {
            while (read <= maxRead && (line = outputLines.poll()) != null) {
                builder.append(line).append(System.lineSeparator());
                if (outputListener != null) {
                    outputListener.handle(line + System.lineSeparator());
                }
                read++;
            }
        } catch (IOException e) {
            throw new CitrusRuntimeException("Failed to get JBang process output", e);
        }

        if (!builder.isEmpty()) {
            output += builder.toString().stripTrailing();
        }
        if (outputLines.isDrained()) {
            pipeOutputDrained = true;
            outputLines.close();
        }
        checkPipeReadError();
    }

    private static final class SpoolingLineBuffer {

        private static final int MAX_MEMORY_LINES = 4096;

        private final Deque<String> memory = new ArrayDeque<>();
        private Path spillFile;
        private BufferedWriter spillWriter;
        private BufferedReader spillReader;
        private long spilledLines;
        private long readSpilledLines;
        private boolean finished;
        private boolean spillFailed;

        synchronized void add(String line) {
            memory.addLast(line);
            while (memory.size() > MAX_MEMORY_LINES) {
                String overflow = memory.removeFirst();
                if (spillFailed) {
                    continue;
                }

                try {
                    if (spillWriter == null) {
                        spillFile = Files.createTempFile("citrus-process-output-", ".log");
                        spillFile.toFile().deleteOnExit();
                        spillWriter = Files.newBufferedWriter(spillFile);
                    }
                    spillWriter.write(overflow);
                    spillWriter.newLine();
                    spilledLines++;
                } catch (IOException e) {
                    onSpillFailed(e);
                }
            }
            notifyAll();
        }

        /**
         * Stops writing to the spill file, so the process output is still read when the disk is not writable.
         */
        private void onSpillFailed(IOException cause) {
            LOG.warn("Failed to write process output to temporary file - dropping the oldest unread lines", cause);
            spillFailed = true;
            if (spillWriter != null) {
                try {
                    spillWriter.close();
                } catch (IOException e) {
                    LOG.debug("Failed to close process output spill file writer", e);
                }
                spillWriter = null;
            }
        }

        synchronized void finish() {
            finished = true;
            if (spillWriter != null) {
                try {
                    spillWriter.close();
                } catch (IOException e) {
                    LOG.debug("Failed to close process output spill file writer", e);
                }
                spillWriter = null;
            }
            notifyAll();
        }

        /**
         * Returns the next line or {@code null} when no line is available at the moment.
         */
        synchronized String poll() throws IOException {
            return nextLine();
        }

        /**
         * Checks that the end of the process output has been reached and all lines have been read.
         */
        synchronized boolean isDrained() {
            return finished && memory.isEmpty() && readSpilledLines == spilledLines;
        }

        /**
         * Waits for the next line. Returns {@code null} when the end of the process output has been reached.
         */
        synchronized String take() throws IOException, InterruptedException {
            while (true) {
                String line = nextLine();
                if (line != null) {
                    return line;
                }
                if (finished) {
                    return null;
                }
                wait();
            }
        }

        private String nextLine() throws IOException {
            if (readSpilledLines < spilledLines) {
                if (spillWriter != null) {
                    try {
                        spillWriter.flush();
                    } catch (IOException e) {
                        onSpillFailed(e);
                    }
                }
                if (spillReader == null) {
                    spillReader = Files.newBufferedReader(spillFile);
                }
                String line = spillReader.readLine();
                if (line != null) {
                    readSpilledLines++;
                    return line;
                }
                if (spillWriter == null) {
                    // writing has failed or finished, so missing lines never show up in the file
                    readSpilledLines = spilledLines;
                }
            }
            return memory.pollFirst();
        }

        synchronized void close() {
            if (spillReader != null) {
                try {
                    spillReader.close();
                } catch (IOException e) {
                    LOG.debug("Failed to close process output spill file reader", e);
                }
                spillReader = null;
            }
            if (spillWriter != null) {
                try {
                    spillWriter.close();
                } catch (IOException e) {
                    LOG.debug("Failed to close process output spill file writer", e);
                }
                spillWriter = null;
            }
            if (spillFile != null) {
                try {
                    Files.deleteIfExists(spillFile);
                } catch (IOException e) {
                    LOG.debug("Failed to delete process output spill file", e);
                }
                spillFile = null;
            }
        }
    }

    private void checkPipeReadError() {
        IOException error = outputReadError;
        if (error != null) {
            outputReadError = null;
            throw new CitrusRuntimeException("Failed to get JBang process output", error);
        }
    }

    /**
     * Get the process id of first descendant or the parent process itself in case there is no descendant process.
     * On Linux the shell command represents the parent process and the JBang command as descendant process.
     * Typically, we need the JBang command process id.
     *
     * @return
     */
    public Long getProcessId() {
        return process.pid();
    }

    /**
     * Get the process descendants.
     * On some Linux distributions the shell command represents the parent process and the JBang command as descendant process.
     * Typically, we need the JBang command process id.
     *
     * @return
     */
    public List<Long> getDescendants() {
        try {
            return process.descendants()
                    .peek(p -> {
                        if (LOG.isDebugEnabled()) {
                            LOG.info("Found descendant process (pid:{}) for process '{}'", p.pid(), getProcessId());
                        }
                    })
                    .map(ProcessHandle::pid)
                    .collect(Collectors.toList());
        } catch (ConditionTimeoutException | UnsupportedOperationException | SecurityException e) {
            // not able or not allowed to manage descendant process snapshot
            // return parent process id as a fallback
            return Collections.emptyList();
        }
    }
}
