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

package org.citrusframework.base.report;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.citrusframework.TestCase;
import org.citrusframework.TestIdentity;

/**
 * Gives each test run the name of its report files. The first test keeps its own name. Each further test with this name
 * gets a hash of its identity, which is the same in each build, and a number when the same test runs again or when two
 * tests cannot be told apart. No two test runs get the same name, also when the file system ignores upper and lower case.
 */
final class FlowReportNames {

    private static final int HASH_BYTES = 4;

    /** All names in lower case */
    private final Set<String> used = new HashSet<>();

    /** Number of runs of each test */
    private final Map<TestKey, Integer> runs = new HashMap<>();

    /**
     * Identifies a test among the tests with the same name. The display name is left out, because it can contain a secret
     * and the hash is part of the file name.
     */
    private record TestKey(String testName, String engine, String className, String methodName, String uniqueId, String packageName) {

        private static TestKey of(TestCase test, TestIdentity identity) {
            if (identity == null) {
                Class<?> testClass = test.getTestClass();
                return new TestKey(test.getName(), null, testClass == null ? null : testClass.getName(), null, null, test.getPackageName());
            }

            return new TestKey(test.getName(), identity.getEngine(), identity.getClassName(), identity.getMethodName(),
                    identity.getUniqueId(), test.getPackageName());
        }

        private String hash() {
            return TestFlowReportLocation.fingerprint(Stream.of(engine, className, methodName, uniqueId, packageName)
                    .map(value -> Objects.toString(value, ""))
                    .collect(Collectors.joining("\n")), HASH_BYTES);
        }
    }

    /**
     * Gets a new name for the report files of a test run that starts.
     * @param identity the identity of the test in the test engine, null if not known
     */
    synchronized String assign(TestCase test, TestIdentity identity) {
        TestKey key = TestKey.of(test, identity);
        int run = runs.merge(key, 1, Integer::sum);

        String name = TestFlowReportLocation.toSafeReportName(test.getName());
        if (use(name)) {
            return name;
        }

        String hash = "-" + key.hash();
        String suffixed = withSuffix(name, run == 1 ? hash : hash + "-" + run);
        while (!use(suffixed)) {
            run++;
            suffixed = withSuffix(name, hash + "-" + run);
        }
        // the next run of this test continues with the next number
        runs.put(key, run);
        return suffixed;
    }

    synchronized void clear() {
        used.clear();
        runs.clear();
    }

    private boolean use(String name) {
        return used.add(name.toLowerCase(Locale.ROOT));
    }

    private static String withSuffix(String name, String suffix) {
        int maxLength = TestFlowReportLocation.MAX_REPORT_NAME_LENGTH - suffix.length();
        return (name.length() > maxLength ? name.substring(0, maxLength) : name) + suffix;
    }
}
