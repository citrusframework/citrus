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

package org.citrusframework.condition;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.Callable;

import org.citrusframework.api.condition.Condition;

/**
 * What a condition has found out in one check. A wait action runs each check in a thread of its own and does not wait
 * for a check that takes too long, so each check has its own state, and a late check can not change the state of another.
 */
public final class ConditionCheck {

    private static final ThreadLocal<ConditionCheck> CURRENT = new ThreadLocal<>();

    private final Map<String, Object> state = new LinkedHashMap<>();

    /**
     * Records a value of the check that runs in the current thread, for example the last response code. Does nothing
     * when the condition is not checked by a wait action.
     */
    public static void record(String name, Object value) {
        ConditionCheck check = CURRENT.get();
        if (check != null && value != null) {
            synchronized (check.state) {
                check.state.put(name, value);
            }
        }
    }

    /**
     * Runs the given check of a {@link Condition} in the current thread and keeps the values that it records.
     */
    public boolean run(Callable<Boolean> check) throws Exception {
        CURRENT.set(this);
        try {
            return check.call();
        } finally {
            CURRENT.remove();
        }
    }

    /**
     * Gets a copy of the values that have been recorded until now.
     */
    public Map<String, Object> getState() {
        synchronized (state) {
            return new LinkedHashMap<>(state);
        }
    }
}
