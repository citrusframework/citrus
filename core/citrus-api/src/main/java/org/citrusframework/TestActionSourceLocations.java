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

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

import jakarta.annotation.Nullable;

/**
 * Registry that associates builders (created while loading YAML/XML test definitions)
 * with the source location of the action they build. Entries are held weakly by builder
 * identity, so they disappear together with the builder. At execution time the regular
 * build sites attach the registered location to the created action via {@link #build}
 * or {@link #attach}, which keeps third-party (SPI) builders working without changes.
 *
 * @since 5.3
 */
public final class TestActionSourceLocations {

    private static final Map<TestActionBuilder<?>, TestSourceLocation> LOCATIONS =
            Collections.synchronizedMap(new WeakHashMap<>());

    private static final Map<TestAction, TestSourceLocation> ACTION_LOCATIONS =
            Collections.synchronizedMap(new WeakHashMap<>());

    private TestActionSourceLocations() {
    }

    public static void register(@Nullable TestActionBuilder<?> builder, @Nullable TestSourceLocation location) {
        if (builder != null && location != null) {
            LOCATIONS.put(builder, location);
        }
    }

    public static @Nullable TestSourceLocation get(@Nullable TestActionBuilder<?> builder) {
        if (builder == null) {
            return null;
        }
        return LOCATIONS.get(builder);
    }

    /**
     * Registers the source location for an action that does not store the location itself.
     */
    public static void registerAction(@Nullable TestAction action, @Nullable TestSourceLocation location) {
        if (action != null && location != null) {
            ACTION_LOCATIONS.put(action, location);
        }
    }

    /**
     * Gets the source location registered for the given action, if any.
     */
    public static @Nullable TestSourceLocation getActionLocation(@Nullable TestAction action) {
        if (action == null) {
            return null;
        }
        return ACTION_LOCATIONS.get(action);
    }

    /**
     * Builds the action with the given builder and attaches any registered source location.
     */
    public static <T extends TestAction> T build(TestActionBuilder<T> builder) {
        T action = builder.build();
        attach(builder, action);
        return action;
    }

    /**
     * Attaches the location registered for the given builder to the action. The location of the
     * current builder always wins, so a shared action instance reused across test files reports
     * the location of the file it is currently executed from. Concurrent execution of the same
     * shared action instance from different files remains racy.
     */
    public static void attach(@Nullable TestActionBuilder<?> builder, @Nullable TestAction action) {
        TestSourceLocation location = get(builder);
        if (location != null && action != null) {
            action.setSourceLocation(location);
        }
    }
}
