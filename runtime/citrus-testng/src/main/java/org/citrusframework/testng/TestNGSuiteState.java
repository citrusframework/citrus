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

package org.citrusframework.testng;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import org.citrusframework.Citrus;
import org.citrusframework.api.container.AfterSuite;
import org.testng.ISuite;
import org.testng.ITestContext;
import org.testng.ITestNGMethod;
import org.testng.ITestResult;
import org.testng.Reporter;

/**
 * Thread-safe coordinator for Citrus instances participating in a TestNG suite.
 * Ensures every distinct {@link org.citrusframework.CitrusContext} runs its suite lifecycle hooks
 * once and all test results are aggregated into a single final summary report, including under
 * TestNG parallel execution modes ({@code classes}, {@code methods}, {@code tests}, {@code instances})
 * and concurrent suites.
 *
 * <p>Lock hierarchy (strictly acyclic):
 * <ol>
 *   <li>Per-scope-key lock ({@code scopeLocks}) -&gt; {@link SuiteEntry}</li>
 *   <li>Per-context lock ({@link ContextEntry#lock}) -&gt; {@link SuiteEntry}</li>
 * </ol>
 * The global {@code SUITES} lock is never acquired while holding another lock, and {@link SuiteEntry}
 * is never held across Citrus or Spring callbacks.
 */
public final class TestNGSuiteState {

    private static final Map<ISuite, SuiteEntry> SUITES = new IdentityHashMap<>();

    private TestNGSuiteState() {
        // utility class
    }

    /**
     * Resolves the current TestNG suite from the given test result or {@link Reporter#getCurrentTestResult()}.
     */
    public static ISuite resolveSuite(ITestResult testResult) {
        ITestResult current = testResult != null ? testResult : Reporter.getCurrentTestResult();
        if (current != null && current.getTestContext() != null) {
            return current.getTestContext().getSuite();
        }
        return null;
    }

    /**
     * Resolves the suite name from the current TestNG result.
     */
    public static String resolveSuiteName(ITestResult testResult) {
        ISuite suite = resolveSuite(testResult);
        return suite != null ? suite.getName() : null;
    }

    /**
     * Resolves the test groups across the suite (falling back to the current {@link ITestContext}).
     */
    public static String[] resolveTestGroups(ITestResult testResult) {
        ITestResult current = testResult != null ? testResult : Reporter.getCurrentTestResult();
        if (current != null && current.getTestContext() != null) {
            ITestContext testContext = current.getTestContext();
            ISuite suite = testContext.getSuite();
            if (suite != null) {
                List<ITestNGMethod> suiteMethods = suite.getAllMethods();
                if (suiteMethods != null && !suiteMethods.isEmpty()) {
                    return suiteMethods.stream()
                            .flatMap(method -> Arrays.stream(method.getGroups()))
                            .collect(Collectors.toCollection(LinkedHashSet::new))
                            .toArray(new String[0]);
                }
            }
            return Arrays.stream(testContext.getAllTestMethods())
                    .flatMap(method -> Arrays.stream(method.getGroups()))
                    .collect(Collectors.toCollection(LinkedHashSet::new))
                    .toArray(new String[0]);
        }
        return new String[0];
    }

    /**
     * Resolves or creates a {@link Citrus} instance scoped to the given TestNG suite and scope key
     * (for example a Spring {@code ApplicationContext}). When {@code scopeKey} is {@code null},
     * instances are deduplicated by their {@link org.citrusframework.CitrusContext} identity.
     *
     * <p>Concurrent calls for distinct scope keys execute {@code supplier} in parallel without
     * blocking each other; concurrent calls for the same scope key serialize so {@code supplier}
     * executes once.
     *
     * <p>When {@code scopeKey} is {@code null} the deduplication key is the created instance's
     * {@link org.citrusframework.CitrusContext} identity, so {@code supplier} must run before any
     * existing entry can be checked. If an entry with the same context already exists, the newly
     * created {@link Citrus} wrapper is discarded in favour of the existing one. This is safe
     * because instances deduplicated this way share the very same {@code CitrusContext} object
     * (that is how the key matched) — all mutable state lives in the context, not in the wrapper.
     * The Spring path always passes a non-null scope key (the {@code ApplicationContext}), so it
     * checks for an existing instance before invoking {@code supplier} at all.
     */
    public static Citrus resolveCitrus(ISuite suite, Object scopeKey, Supplier<Citrus> supplier) {
        if (suite == null) {
            return supplier.get();
        }

        SuiteEntry entry = getOrCreate(suite);
        if (scopeKey == null) {
            // Check-first is impossible here: the deduplication key is the created instance's
            // CitrusContext identity. Discarding the wrapper below is safe when a duplicate is
            // found, because both wrappers share that same CitrusContext instance.
            Citrus created = supplier.get();
            synchronized (entry) {
                Citrus existing = entry.scopedInstances.putIfAbsent(created.getCitrusContext(), created);
                Citrus resolved = existing != null ? existing : created;
                entry.contexts.computeIfAbsent(resolved, ignored -> new ContextEntry());
                return resolved;
            }
        }

        Object keyLock;
        synchronized (entry) {
            Citrus existing = entry.scopedInstances.get(scopeKey);
            if (existing != null) {
                return existing;
            }
            keyLock = entry.scopeLocks.computeIfAbsent(scopeKey, ignored -> new Object());
        }

        synchronized (keyLock) {
            synchronized (entry) {
                Citrus existing = entry.scopedInstances.get(scopeKey);
                if (existing != null) {
                    return existing;
                }
            }

            Citrus created = supplier.get();
            synchronized (entry) {
                entry.scopedInstances.put(scopeKey, created);
                entry.contexts.computeIfAbsent(created, ignored -> new ContextEntry());
                return created;
            }
        }
    }

    /**
     * Marks suite startup for a primary Citrus instance invoked from {@code @BeforeSuite}.
     */
    public static void beforeSuite(ISuite suite, Citrus citrus, String suiteName, String[] groups) {
        if (suite == null) {
            citrus.beforeSuite(suiteName, groups);
            return;
        }

        SuiteEntry entry = getOrCreate(suite);
        ContextEntry contextEntry;
        synchronized (entry) {
            entry.activeBeforeSuites++;
            if (entry.suiteName == null) {
                entry.suiteName = suiteName;
            }
            if (groups != null) {
                entry.groups.addAll(Arrays.asList(groups));
            }
            contextEntry = entry.contexts.computeIfAbsent(citrus, ignored -> new ContextEntry());
        }

        synchronized (contextEntry.lock) {
            if (contextEntry.beforeSuiteCompleted) {
                return;
            }
            citrus.beforeSuite(suiteName, groups);
            synchronized (entry) {
                entry.beforeSuiteCompleted.add(citrus);
                contextEntry.beforeSuiteCompleted = true;
            }
        }
    }

    /**
     * Ensures {@link Citrus#beforeSuite(String, String...)} has executed once for a secondary
     * {@link Citrus} instance created during class setup or test execution within an active suite.
     * Threads sharing the same {@link Citrus} instance wait until its {@code beforeSuite} finishes;
     * threads using distinct {@link Citrus} instances execute concurrently.
     */
    public static void ensureBeforeSuite(ISuite suite, Citrus citrus) {
        if (suite == null || citrus == null) {
            return;
        }

        SuiteEntry entry;
        synchronized (SUITES) {
            entry = SUITES.get(suite);
        }
        if (entry == null) {
            return;
        }

        ContextEntry contextEntry;
        synchronized (entry) {
            if (entry.activeBeforeSuites <= 0) {
                return;
            }
            contextEntry = entry.contexts.computeIfAbsent(citrus, ignored -> new ContextEntry());
        }

        if (contextEntry.beforeSuiteCompleted) {
            return;
        }

        synchronized (contextEntry.lock) {
            if (contextEntry.beforeSuiteCompleted) {
                return;
            }

            String effectiveSuiteName;
            String[] effectiveGroups;
            synchronized (entry) {
                if (entry.activeBeforeSuites <= 0) {
                    return;
                }
                effectiveSuiteName = entry.suiteName != null ? entry.suiteName : suite.getName();
                effectiveGroups = entry.groups.toArray(new String[0]);
            }

            citrus.beforeSuite(effectiveSuiteName, effectiveGroups);
            synchronized (entry) {
                entry.beforeSuiteCompleted.add(citrus);
                contextEntry.beforeSuiteCompleted = true;
            }
        }
    }

    /**
     * Completes suite teardown for the suite. On the final {@code @AfterSuite} invocation for
     * the suite, finishes all secondary Citrus instances, merges their {@link org.citrusframework.report.TestResults}
     * into {@code primary}, and triggers {@code primary.afterSuite(...)} once so reports include every context.
     */
    public static void afterSuite(ISuite suite, Citrus primary, String suiteName, String[] groups) {
        if (suite == null) {
            primary.afterSuite(suiteName, groups);
            return;
        }

        SuiteEntry entry;
        synchronized (SUITES) {
            entry = SUITES.get(suite);
        }
        if (entry == null) {
            primary.afterSuite(suiteName, groups);
            return;
        }

        List<Citrus> completed;
        String effectiveSuiteName;
        String[] effectiveGroups;
        synchronized (entry) {
            entry.activeBeforeSuites--;
            if (entry.activeBeforeSuites > 0) {
                return;
            }
            completed = new ArrayList<>(entry.beforeSuiteCompleted);
            effectiveSuiteName = suiteName != null ? suiteName : entry.suiteName;
            if (groups != null && groups.length > 0) {
                entry.groups.addAll(Arrays.asList(groups));
            }
            effectiveGroups = entry.groups.toArray(new String[0]);
        }

        try {
            if (completed.isEmpty()) {
                return;
            }

            Citrus reportingPrimary = primary != null ? primary : completed.get(0);

            for (Citrus candidate : completed) {
                if (candidate == reportingPrimary
                        || candidate.getCitrusContext() == reportingPrimary.getCitrusContext()) {
                    continue;
                }
                finishSecondary(candidate, reportingPrimary, effectiveSuiteName, effectiveGroups);
            }

            reportingPrimary.afterSuite(effectiveSuiteName, effectiveGroups);
        } finally {
            synchronized (SUITES) {
                SUITES.remove(suite);
            }
        }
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

    private static SuiteEntry getOrCreate(ISuite suite) {
        synchronized (SUITES) {
            return SUITES.computeIfAbsent(suite, ignored -> new SuiteEntry());
        }
    }

    private static final class ContextEntry {
        private final Object lock = new Object();
        private volatile boolean beforeSuiteCompleted;
    }

    private static final class SuiteEntry {
        private final Map<Object, Citrus> scopedInstances = new IdentityHashMap<>();
        private final Map<Object, Object> scopeLocks = new IdentityHashMap<>();
        private final Map<Citrus, ContextEntry> contexts = new IdentityHashMap<>();
        private final Set<Citrus> beforeSuiteCompleted = new LinkedHashSet<>();
        private final Set<String> groups = new LinkedHashSet<>();
        private int activeBeforeSuites;
        private String suiteName;
    }
}
