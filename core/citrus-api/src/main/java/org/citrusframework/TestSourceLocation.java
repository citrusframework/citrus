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

package org.citrusframework;

import java.util.Objects;

import jakarta.annotation.Nullable;

/**
 * Location of a test action within its defining test file, used in failure reports
 * to identify the exact action that failed (see GitHub issue #2311).
 *
 * @since 5.3
 */
public final class TestSourceLocation {

    private final @Nullable String filePath;
    private final int line;
    private final int column;

    public TestSourceLocation(@Nullable String filePath, int line) {
        this(filePath, line, 0);
    }

    public TestSourceLocation(@Nullable String filePath, int line, int column) {
        this.filePath = filePath;
        this.line = line;
        this.column = column;
    }

    public @Nullable String getFilePath() {
        return filePath;
    }

    public int getLine() {
        return line;
    }

    public int getColumn() {
        return column;
    }

    @Override
    public String toString() {
        StringBuilder builder = new StringBuilder();
        if (filePath != null && !filePath.isBlank()) {
            builder.append(filePath).append(":");
        }
        builder.append(line);
        if (column > 0) {
            builder.append(":").append(column);
        }
        return builder.toString();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        TestSourceLocation that = (TestSourceLocation) o;
        return line == that.line && column == that.column && Objects.equals(filePath, that.filePath);
    }

    @Override
    public int hashCode() {
        return Objects.hash(filePath, line, column);
    }
}
