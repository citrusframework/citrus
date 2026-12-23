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
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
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

    private static final String END_OF_STREAM = new String();

    private final boolean pipeBacked;
    private final BlockingQueue<String> outputLines = new LinkedBlockingQueue<>();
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
                    outputLines.add(END_OF_STREAM);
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
            while ((line = outputLines.take()) != END_OF_STREAM) {
                builder.append(line).append(System.lineSeparator());
                if (outputListener != null) {
                    outputListener.handle(line + System.lineSeparator());
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CitrusRuntimeException("Failed to get JBang process output", e);
        }

        if (!builder.isEmpty()) {
            output += builder;
        }
        pipeOutputDrained = true;
        checkPipeReadError();
    }

    private void readPipeChunk() {
        String line;
        int read = 1;
        int maxRead = 100;
        StringBuilder builder = new StringBuilder();
        while (read <= maxRead && (line = outputLines.poll()) != null) {
            if (line == END_OF_STREAM) {
                pipeOutputDrained = true;
                break;
            }
            builder.append(line).append(System.lineSeparator());
            if (outputListener != null) {
                outputListener.handle(line + System.lineSeparator());
            }
            read++;
        }

        if (!builder.isEmpty()) {
            output += builder.toString().stripTrailing();
        }
        checkPipeReadError();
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
