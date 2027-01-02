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

package org.citrusframework.cucumber.integration.identity;

import io.cucumber.java.en.Then;
import org.citrusframework.TestCaseRunner;
import org.citrusframework.TestIdentity;
import org.citrusframework.TestIdentityAware;
import org.citrusframework.annotations.CitrusResource;
import org.junit.jupiter.api.Assertions;

public class TestIdentitySteps {

    @CitrusResource
    private TestCaseRunner runner;

    @Then("the test is the scenario {string} in line {int}")
    public void verifyIdentity(String name, int line) {
        Assertions.assertEquals(TestIdentity.builder("cucumber")
                .displayName(name)
                .uniqueId("classpath:org/citrusframework/cucumber/integration/identity/identity.feature:" + line)
                .build(), ((TestIdentityAware) runner.getTestCase()).getTestIdentity());
    }
}
