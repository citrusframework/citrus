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

package org.citrusframework.lint.parser;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

import org.citrusframework.lint.model.Source;

/** Depth counts nested collections. Expanded nodes include keys and every alias occurrence. */
public record Limits(int bytes, int depth, int aliases, int expandedNodes) {
    public Limits {
        if (bytes < 1 || depth < 1 || aliases < 0 || expandedNodes < 1) {
            throw new IllegalArgumentException("Invalid parser limits");
        }
    }

    public static Limits defaults() {
        return new Limits(8 * 1024 * 1024, 100, 50, 100_000);
    }

    public Source read(Path path, Source.Format format) throws IOException {
        return read(path, format, Set.of());
    }

    public Source read(Path path, Source.Format format, Set<String> endpointBuilders) throws IOException {
        try (var input = Files.newInputStream(path)) {
            byte[] data = input.readNBytes(bytes);
            if (input.read() != -1) {
                throw new SizeLimitException(bytes);
            }
            String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(data)).toString();
            return new Source(path, format, text, endpointBuilders);
        }
    }

    public boolean exceedsBytes(String text) {
        return text.length() > bytes || text.getBytes(StandardCharsets.UTF_8).length > bytes;
    }

    public static final class SizeLimitException extends IOException {
        private SizeLimitException(int bytes) {
            super("Input exceeds " + bytes + " bytes");
        }
    }
}
