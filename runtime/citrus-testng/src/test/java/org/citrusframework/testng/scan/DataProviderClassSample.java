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

import java.util.Iterator;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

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
 * Runs a Citrus test with a TestNG data provider that is defined in another class and returns an iterator.
 */
public class DataProviderClassSample extends TestNGCitrusSupport implements TestActionSupport {

    public static final Set<String> MESSAGES = Set.of("Hello", "Hallo", "Hola");

    public static final Set<String> RECEIVED_MESSAGES = ConcurrentHashMap.newKeySet();

    @CitrusTest
    @CitrusParameters({ "message", "runner" })
    @Test(dataProvider = "messages", dataProviderClass = MessageDataProvider.class)
    public void dataProviderClass(String message, @CitrusResource TestCaseRunner runner) {
        runner.run(action(context -> Assert.assertEquals(context.getVariable("message"), message)));

        RECEIVED_MESSAGES.add(message);
    }

    public static class MessageDataProvider {

        @DataProvider(name = "messages")
        public static Iterator<Object[]> messages() {
            return MESSAGES.stream()
                    .map(message -> new Object[] { message, null })
                    .iterator();
        }
    }
}
