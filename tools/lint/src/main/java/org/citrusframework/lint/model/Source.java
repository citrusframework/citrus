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

package org.citrusframework.lint.model;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.Objects;
import java.util.Set;
import java.util.stream.IntStream;

/** Original document and its line index. Locations can outlive the source buffer. */
public final class Source {
    public enum Format { YAML, XML }

    /** One-based line and Unicode code-point column. */
    public record Position(int line, int column) { }

    private final Path path;
    private final Format format;
    private final String text;
    private final int[] lineStarts;

    private final Set<String> endpointBuilders;

    public boolean hasEndpointBuilder(String name) {
        return endpointBuilders.contains(name);
    }

    public Source(Path path, Format format, String text) {
        this(path, format, text, Set.of());
    }

    public Source(Path path, Format format, String text, Set<String> endpointBuilders) {
        this.endpointBuilders = Set.copyOf(endpointBuilders);
        this.path = Objects.requireNonNull(path);
        this.format = Objects.requireNonNull(format);
        this.text = Objects.requireNonNull(text);
        var starts = IntStream.builder().add(0);
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch == '\r' || ch == '\n') {
                if (ch == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') {
                    i++;
                }
                starts.add(i + 1);
            }
        }
        lineStarts = starts.build().toArray();
    }

    public Path path() {
        return path;
    }

    public Format format() {
        return format;
    }

    public String text() {
        return text;
    }

    public Position position(int offset) {
        int line = Arrays.binarySearch(lineStarts, offset);
        if (line < 0) {
            line = -line - 2;
        }
        return new Position(line + 1, text.codePointCount(lineStarts[line], offset) + 1);
    }

    public Diagnostic.Location locate(Span span) {
        if (!path.equals(span.path())) {
            throw new IllegalArgumentException("Span belongs to another source");
        }
        return new Diagnostic.Location(span, position(span.start()), position(span.end()));
    }
}
