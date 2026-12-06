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

package org.citrusframework.junit;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import org.citrusframework.Citrus;
import org.citrusframework.api.container.AfterSuite;

/**
 * Coordinates suite-level Citrus lifecycle across JUnit 4 test classes so every distinct
 * {@link org.citrusframework.CitrusContext} runs its suite hooks once and all test results
 * are aggregated into a single final summary report.
 */
public final class TestSuiteState {

    private static final Object LOCK = new Object();
    private static final Map<Object, Citrus> SCOPED_INSTANCES = new IdentityHashMap<>();
    private static final Set<Citrus> BEFORE_SUITE_COMPLETED = new LinkedHashSet<>();

    private static boolean beforeSuiteExecuted = false;
    private static boolean shutdownHookRegistered = false;
    private static String activeSuiteName;
    private static String[] activeGroups = new String[0];

    private TestSuiteState() {
        // utility class
    }

    /**
     * Checks whether the suite startup hook still needs to execute.
     *
     * @return {@code true} on the first call before suite startup has completed, {@code false} afterwards.
     */
    public static boolean shouldExecuteBeforeSuite() {
        synchronized (LOCK) {
            if (!beforeSuiteExecuted) {
                beforeSuiteExecuted = true;
                return true;
            }
            return false;
        }
    }

    /**
     * Resolves or creates a {@link Citrus} instance scoped to {@code scopeKey} (for example a Spring
     * {@code ApplicationContext}). When {@code scopeKey} is {@code null}, instances are deduplicated
     * by their {@link org.citrusframework.CitrusContext} identity.
     */
    public static Citrus resolveCitrus(Object scopeKey, Supplier<Citrus> supplier) {
        synchronized (LOCK) {
            if (scopeKey != null) {
                Citrus existing = SCOPED_INSTANCES.get(scopeKey);
                if (existing != null) {
                    return existing;
                }
            }

            Citrus created = supplier.get();
            Object effectiveKey = scopeKey != null ? scopeKey : created.getCitrusContext();
            Citrus existing = SCOPED_INSTANCES.get(effectiveKey);
            if (existing != null) {
                return existing;
            }

            SCOPED_INSTANCES.put(effectiveKey, created);
            return created;
        }
    }

    /**
     * Executes {@link Citrus#beforeSuite(String, String...)} at most once for the given {@link Citrus}
     * instance in the current suite and ensures a JVM shutdown hook is registered to finalize the suite.
     */
    public static void beforeSuite(Citrus citrus, String suiteName, String... groups) {
        if (citrus == null) {
            return;
        }

        synchronized (citrus) {
            synchronized (LOCK) {
                if (BEFORE_SUITE_COMPLETED.contains(citrus)) {
                    return;
                }
                beforeSuiteExecuted = true;
                if (activeSuiteName == null) {
                    activeSuiteName = suiteName;
                }
                if (activeGroups.length == 0 && groups != null && groups.length > 0) {
                    activeGroups = groups.clone();
                }
                registerShutdownHookIfNeeded();
            }

            citrus.beforeSuite(suiteName, groups);

            synchronized (LOCK) {
                BEFORE_SUITE_COMPLETED.add(citrus);
            }
        }
    }

    /**
     * Finalizes all tracked {@link Citrus} instances for the current suite, merges every secondary
     * context's {@link org.citrusframework.report.TestResults} into the primary context, and triggers
     * {@link Citrus#afterSuite(String, String...)} once on the primary instance.
     */
    public static void afterSuite(String suiteName, String... groups) {
        List<Citrus> completed;
        String effectiveSuiteName;
        String[] effectiveGroups;

        synchronized (LOCK) {
            completed = new ArrayList<>(BEFORE_SUITE_COMPLETED);
            effectiveSuiteName = suiteName != null ? suiteName : activeSuiteName;
            effectiveGroups = (groups != null && groups.length > 0) ? groups : activeGroups;
            SCOPED_INSTANCES.clear();
            BEFORE_SUITE_COMPLETED.clear();
            beforeSuiteExecuted = false;
            activeSuiteName = null;
            activeGroups = new String[0];
        }

        if (completed.isEmpty()) {
            return;
        }

        Citrus primary = completed.get(0);

        for (Citrus candidate : completed) {
            if (candidate == primary || candidate.getCitrusContext() == primary.getCitrusContext()) {
                continue;
            }
            finishSecondary(candidate, primary, effectiveSuiteName, effectiveGroups);
        }

        primary.afterSuite(effectiveSuiteName, effectiveGroups);
    }

    private static void finishSecondary(Citrus secondary, Citrus primary, String suiteName, String[] groups) {
        // Intentionally diverges from Citrus.afterSuite(): onFinishSuccess() is omitted here because
        // results are merged into the primary context below and primary.afterSuite() generates the
        // single aggregated report. Calling onFinishSuccess() on the secondary would emit a duplicate
        // partial summary containing only this context's results.
        secondary.getCitrusContext().getTestSuiteListeners().onFinish();
        for (AfterSuite sequenceAfterSuite : secondary.getCitrusContext().getAfterSuite()) {
            try {
                if (sequenceAfterSuite.shouldExecute(suiteName, groups)) {
                    sequenceAfterSuite.execute(secondary.getCitrusContext().createTestContext());
                }
            } catch (Exception e) {
                secondary.getCitrusContext().getTestSuiteListeners().onFinishFailure(e);
                throw new AssertionError("After suite failed with errors", e);
            }
        }
        primary.getCitrusContext().handleTestResults(secondary.getCitrusContext().getTestResults());
        secondary.getCitrusContext().getTestResults().clear();
    }

    private static void registerShutdownHookIfNeeded() {
        if (!shutdownHookRegistered) {
            shutdownHookRegistered = true;
            Runtime.getRuntime().addShutdownHook(new Thread(() -> afterSuite(null)));
        }
    }
}
