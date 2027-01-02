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
 * Identifies a test in the test engine that runs it, such as JUnit or TestNG. Holds only the values that the test engine
 * knows, all others are null. The display name and the unique id can contain parameter values of the test.
 *
 * @since 5.4
 */
public final class TestIdentity {

    private final String engine;
    private final String className;
    private final String methodName;
    private final String displayName;
    private final String uniqueId;

    private TestIdentity(Builder builder) {
        this.engine = builder.engine;
        this.className = builder.className;
        this.methodName = builder.methodName;
        this.displayName = builder.displayName;
        this.uniqueId = builder.uniqueId;
    }

    /**
     * Creates a builder for the identity of a test that the given test engine runs.
     * @param engine the name of the test engine, for example junit-jupiter
     */
    public static Builder builder(String engine) {
        return new Builder(engine);
    }

    public String getEngine() {
        return engine;
    }

    /**
     * Gets the fully qualified name of the test class.
     */
    @Nullable
    public String getClassName() {
        return className;
    }

    @Nullable
    public String getMethodName() {
        return methodName;
    }

    /**
     * Gets the name that the test engine shows for the test.
     */
    @Nullable
    public String getDisplayName() {
        return displayName;
    }

    /**
     * Gets the id that tells the test, and each invocation of a repeated or parameterized test, from all others. The id
     * is the same when the test runs again.
     */
    @Nullable
    public String getUniqueId() {
        return uniqueId;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof TestIdentity identity
                && engine.equals(identity.engine)
                && Objects.equals(className, identity.className)
                && Objects.equals(methodName, identity.methodName)
                && Objects.equals(displayName, identity.displayName)
                && Objects.equals(uniqueId, identity.uniqueId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(engine, className, methodName, displayName, uniqueId);
    }

    /** Leaves out the display name and the unique id, because they can contain a secret. */
    @Override
    public String toString() {
        return "TestIdentity[engine=%s, className=%s, methodName=%s]".formatted(engine, className, methodName);
    }

    public static final class Builder {

        private final String engine;
        private String className;
        private String methodName;
        private String displayName;
        private String uniqueId;

        private Builder(String engine) {
            this.engine = Objects.requireNonNull(engine, "engine");
        }

        public Builder className(@Nullable String className) {
            this.className = className;
            return this;
        }

        public Builder methodName(@Nullable String methodName) {
            this.methodName = methodName;
            return this;
        }

        public Builder displayName(@Nullable String displayName) {
            this.displayName = displayName;
            return this;
        }

        public Builder uniqueId(@Nullable String uniqueId) {
            this.uniqueId = uniqueId;
            return this;
        }

        public TestIdentity build() {
            return new TestIdentity(this);
        }
    }
}
