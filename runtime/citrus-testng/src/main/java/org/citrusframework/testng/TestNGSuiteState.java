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
import org.testng.ITestResult;
import org.testng.Reporter;

/**
 * Tracks Citrus instances participating in a TestNG suite so that every distinct
 * {@link org.citrusframework.CitrusContext} runs its suite lifecycle hooks once and all
 * test results are aggregated into a single final summary report.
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
        ITestResult current = testResult != null ? testResult : Reporter.getCurrentTestResult();
        if (current != null && current.getTestContext() != null && current.getTestContext().getSuite() != null) {
            return current.getTestContext().getSuite().getName();
        }
        return null;
    }

    /**
     * Resolves the test groups from the current TestNG result.
     */
    public static String[] resolveTestGroups(ITestResult testResult) {
        ITestResult current = testResult != null ? testResult : Reporter.getCurrentTestResult();
        if (current != null && current.getTestContext() != null) {
            ITestContext testContext = current.getTestContext();
            return Arrays.stream(testContext.getAllTestMethods())
                    .flatMap(method -> Arrays.stream(method.getGroups()))
                    .collect(Collectors.toSet())
                    .toArray(new String[0]);
        }
        return new String[0];
    }

    /**
     * Resolves or creates a {@link Citrus} instance scoped to the given TestNG suite and scope key
     * (for example a Spring {@code ApplicationContext}). When {@code scopeKey} is {@code null},
     * instances are deduplicated by their {@link org.citrusframework.CitrusContext} identity.
     */
    public static Citrus resolveCitrus(ISuite suite, Object scopeKey, Supplier<Citrus> supplier) {
        if (suite == null) {
            return supplier.get();
        }

        SuiteEntry entry = getOrCreate(suite);
        synchronized (entry) {
            if (scopeKey != null) {
                Citrus existing = entry.scopedInstances.get(scopeKey);
                if (existing != null) {
                    return existing;
                }
            }

            Citrus created = supplier.get();
            Object effectiveKey = scopeKey != null ? scopeKey : created.getCitrusContext();
            Citrus existing = entry.scopedInstances.get(effectiveKey);
            if (existing != null) {
                return existing;
            }

            entry.scopedInstances.put(effectiveKey, created);
            return created;
        }
    }

    /**
     * Marks suite startup for the primary Citrus instance invoked from {@code @BeforeSuite}.
     */
    public static void beforeSuite(ISuite suite, Citrus citrus, String suiteName, String[] groups) {
        if (suite == null) {
            citrus.beforeSuite(suiteName, groups);
            return;
        }

        SuiteEntry entry = getOrCreate(suite);
        synchronized (citrus) {
            boolean shouldRun;
            synchronized (entry) {
                entry.activeBeforeSuites++;
                if (entry.suiteName == null) {
                    entry.suiteName = suiteName;
                }
                if (entry.groups.length == 0 && groups != null && groups.length > 0) {
                    entry.groups = groups.clone();
                }
                shouldRun = !entry.beforeSuiteCompleted.contains(citrus);
            }

            if (shouldRun) {
                citrus.beforeSuite(suiteName, groups);
                synchronized (entry) {
                    entry.beforeSuiteCompleted.add(citrus);
                }
            }
        }
    }

    /**
     * Ensures {@link Citrus#beforeSuite(String, String...)} has executed once for a secondary
     * {@link Citrus} instance created during class setup or test execution within an active suite.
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

        synchronized (citrus) {
            String effectiveSuiteName;
            String[] effectiveGroups;
            synchronized (entry) {
                if (entry.activeBeforeSuites <= 0 || entry.beforeSuiteCompleted.contains(citrus)) {
                    return;
                }
                effectiveSuiteName = entry.suiteName != null ? entry.suiteName : suite.getName();
                effectiveGroups = entry.groups;
            }

            citrus.beforeSuite(effectiveSuiteName, effectiveGroups);
            synchronized (entry) {
                entry.beforeSuiteCompleted.add(citrus);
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
            effectiveGroups = (groups != null && groups.length > 0) ? groups : entry.groups;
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

    private static final class SuiteEntry {
        private final Map<Object, Citrus> scopedInstances = new IdentityHashMap<>();
        private final Set<Citrus> beforeSuiteCompleted = new LinkedHashSet<>();
        private int activeBeforeSuites;
        private String suiteName;
        private String[] groups = new String[0];
    }
}