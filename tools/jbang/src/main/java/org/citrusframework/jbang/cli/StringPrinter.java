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

package org.citrusframework.jbang.cli;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;

public class StringPrinter implements Printer {

    private final StringWriter writer = new StringWriter();
    private final StringWriter warningWriter = new StringWriter();

    @Override
    public void println() {
        writer.write(System.lineSeparator());
    }

    @Override
    public void println(String line) {
        printf("%s%n", line);
    }

    @Override
    public void print(String output) {
        writer.write(output);
    }

    @Override
    public void printf(String format, Object... args) {
        writer.write(format.formatted(args));
    }

    @Override
    public void printWarn(String message) {
        warningWriter.write("Warning: %s%n".formatted(message));
    }

    /**
     * Provides access to the cached warning output.
     */
    public String getWarningOutput() {
        return warningWriter.toString().trim();
    }

    /**
     * Provides access to the cached output.
     */
    public String getOutput() {
        return writer.toString().trim();
    }

    /**
     * Provides access to all lines of the cached output.
     */
    public List<String> getLines() throws IOException {
        BufferedReader buf = new BufferedReader(new StringReader(getOutput()));
        List<String> lines = new ArrayList<>();
        String line;
        while ((line = buf.readLine()) != null) {
            lines.add(line.trim());
        }

        return lines;
    }
}
