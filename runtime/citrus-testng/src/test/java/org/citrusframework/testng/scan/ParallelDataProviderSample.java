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

package org.citrusframework.testng.scan;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.citrusframework.TestCaseRunner;
import org.citrusframework.annotations.CitrusResource;
import org.citrusframework.annotations.CitrusTest;
import org.citrusframework.dsl.TestActionSupport;
import org.citrusframework.testng.CitrusParameters;
import org.citrusframework.testng.TestNGCitrusSupport;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

/**
 * Runs a Citrus test with a parallel TestNG data provider. All invocations wait for each other before they complete,
 * so they all resolve their parameters while no invocation has completed yet.
 */
public class ParallelDataProviderSample extends TestNGCitrusSupport implements TestActionSupport {

    public static final Set<String> MESSAGES = Set.of("Hello", "Hallo", "Hola");

    public static final Set<String> RECEIVED_MESSAGES = ConcurrentHashMap.newKeySet();
    public static final AtomicInteger DATA_PROVIDER_INVOCATIONS = new AtomicInteger();

    private static final CyclicBarrier INVOCATIONS = new CyclicBarrier(MESSAGES.size());

    @CitrusTest
    @CitrusParameters({ "message", "runner" })
    @Test(dataProvider = "messages")
    public void parallelDataProvider(String message, @CitrusResource TestCaseRunner runner) throws Exception {
        INVOCATIONS.await(10, TimeUnit.SECONDS);

        runner.run(echo("${message}"));
        runner.run(action(context -> Assert.assertEquals(context.getVariable("message"), message)));

        RECEIVED_MESSAGES.add(message);
    }

    @DataProvider(parallel = true)
    public Object[][] messages() {
        DATA_PROVIDER_INVOCATIONS.incrementAndGet();
        return MESSAGES.stream()
                .map(message -> new Object[] { message, null })
                .toArray(Object[][]::new);
    }

    public static void reset() {
        RECEIVED_MESSAGES.clear();
        DATA_PROVIDER_INVOCATIONS.set(0);
        INVOCATIONS.reset();
    }
}
