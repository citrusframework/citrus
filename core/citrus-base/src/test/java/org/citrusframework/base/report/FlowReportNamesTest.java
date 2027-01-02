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

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

import org.citrusframework.TestIdentity;
import org.citrusframework.base.DefaultTestCase;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class FlowReportNamesTest {

    private final FlowReportNames names = new FlowReportNames();

    @Test
    void firstTestKeepsItsName() {
        assertThat(assign("Order.create", identity("a.Order", "1"))).isEqualTo("Order.create");
        assertThat(assign("Order.cancel", identity("a.Order", "2"))).isEqualTo("Order.cancel");
    }

    @Test
    void otherTestWithSameNameGetsHash() {
        assign("Order.create", identity("a.Order", "1"));

        assertThat(assign("Order.create", identity("b.Order", "2"))).matches("Order\\.create-[0-9a-f]{8}");
    }

    @Test
    void hashIsTheSameInEachBuild() {
        assign("Order.create", identity("a.Order", "1"));
        String name = assign("Order.create", identity("b.Order", "2"));

        names.clear();
        assign("Order.create", identity("c.Order", "3"));

        assertThat(assign("Order.create", identity("b.Order", "2"))).isEqualTo(name);
    }

    @Test
    void sameTestIsNumbered() {
        TestIdentity identity = identity("a.Order", "1");

        assertThat(assign("Order.create", identity)).isEqualTo("Order.create");
        assertThat(assign("Order.create", identity)).matches("Order\\.create-[0-9a-f]{8}-2");
        assertThat(assign("Order.create", identity)).matches("Order\\.create-[0-9a-f]{8}-3");
    }

    @Test
    void otherTestIsNumberedFromItsSecondRun() {
        assign("Order.create", identity("a.Order", "1"));

        String first = assign("Order.create", identity("b.Order", "2"));
        assertThat(assign("Order.create", identity("b.Order", "2"))).isEqualTo(first + "-2");
    }

    @Test
    void testsOfOneMethodAreNotCountedTogether() {
        TestIdentity identity = identity("a.Order", "1");
        assign("first", identity);

        assertThat(assign("second", identity)).isEqualTo("second");
        assertThat(assign("second", identity)).endsWith("-2");
    }

    @Test
    void testsWithoutIdentityAreToldApartByClassAndPackage() {
        DefaultTestCase test = test("same");
        test.setPackageName("a");
        DefaultTestCase otherPackage = test("same");
        otherPackage.setPackageName("b");

        assertThat(names.assign(test, null)).isEqualTo("same");
        assertThat(names.assign(otherPackage, null)).matches("same-[0-9a-f]{8}");
        assertThat(names.assign(test, null)).matches("same-[0-9a-f]{8}-2");
    }

    @Test
    void displayNameDoesNotChangeTheHash() {
        assign("login", identity("a.Login", "1"));
        String name = assign("login", TestIdentity.builder("testng").className("b.Login").displayName("s3cr3t-1").build());

        names.clear();
        assign("login", identity("a.Login", "1"));

        assertThat(assign("login", TestIdentity.builder("testng").className("b.Login").displayName("s3cr3t-2").build()))
                .isEqualTo(name);
    }

    @Test
    void namesThatDifferInCaseOnlyCountAsEqual() {
        assign("Order", identity("a.Order", "1"));

        assertThat(assign("order", identity("a.Order", "2"))).matches("order-[0-9a-f]{8}");
    }

    @Test
    void nameOfAnotherTestIsNotUsedAgain() {
        assign("Order", identity("a.Order", "1"));
        String suffixed = assign("Order", identity("b.Order", "2"));

        names.clear();
        assertThat(assign(suffixed, identity("c.Order", "3"))).isEqualTo(suffixed);
        assign("Order", identity("a.Order", "1"));

        assertThat(assign("Order", identity("b.Order", "2"))).isEqualTo(suffixed + "-2");
        assertThat(assign("Order", identity("b.Order", "2"))).isEqualTo(suffixed + "-3");
    }

    @Test
    void longNamesAreCutAndStayDifferent() {
        String prefix = "x".repeat(400);
        Set<String> assigned = new HashSet<>();
        for (String name : new String[] {prefix + "1", prefix + "2", "y".repeat(230)}) {
            for (int run = 0; run < 3; run++) {
                String reportName = assign(name, identity("a.Order", "1"));
                assertThat(reportName.length()).isLessThanOrEqualTo(230);
                assertThat(assigned.add(reportName.toLowerCase(Locale.ROOT))).isTrue();
            }
        }
        assertThat(assigned).contains("y".repeat(230));
    }

    private String assign(String name, TestIdentity identity) {
        return names.assign(test(name), identity);
    }

    private static DefaultTestCase test(String name) {
        DefaultTestCase test = new DefaultTestCase();
        test.setName(name);
        return test;
    }

    private static TestIdentity identity(String className, String uniqueId) {
        return TestIdentity.builder("junit-jupiter").className(className).methodName("run").uniqueId(uniqueId).build();
    }
}
