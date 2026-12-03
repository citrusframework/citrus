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

package org.citrusframework.testcontainers;

import java.net.MalformedURLException;
import java.net.URI;
import java.net.URL;

import org.junit.jupiter.api.Test;
import org.testcontainers.containers.wait.strategy.DockerHealthcheckWaitStrategy;
import org.testcontainers.containers.wait.strategy.HostPortWaitStrategy;
import org.testcontainers.containers.wait.strategy.HttpWaitStrategy;
import org.testcontainers.containers.wait.strategy.LogMessageWaitStrategy;
import org.testcontainers.containers.wait.strategy.WaitStrategy;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class WaitStrategyHelperTest {

    @Test
    void shouldCreateNoopStrategy() {
        WaitStrategy strategy = WaitStrategyHelper.getNoopStrategy();
        assertNotNull(strategy);
    }

    @Test
    void shouldCreateLogMessageStrategy() {
        WaitStrategy strategy = WaitStrategyHelper.waitFor(".*started.*");
        assertInstanceOf(LogMessageWaitStrategy.class, strategy);
    }

    @Test
    void shouldCreateLogMessageStrategyWithTimes() {
        WaitStrategy strategy = WaitStrategyHelper.waitFor(".*started.*", 2);
        assertInstanceOf(LogMessageWaitStrategy.class, strategy);
    }

    @Test
    void shouldCreateHttpStrategy() throws MalformedURLException {
        URL url = URI.create("http://localhost:8080/health").toURL();
        WaitStrategy strategy = WaitStrategyHelper.waitFor(url);
        assertInstanceOf(HttpWaitStrategy.class, strategy);
    }

    @Test
    void shouldCreateHttpsStrategy() throws MalformedURLException {
        URL url = URI.create("https://localhost:8443/health").toURL();
        WaitStrategy strategy = WaitStrategyHelper.waitFor(url);
        assertInstanceOf(HttpWaitStrategy.class, strategy);
    }

    @Test
    void shouldCreateHealthcheckStrategy() {
        WaitStrategy strategy = WaitStrategyHelper.waitForHealthcheck();
        assertInstanceOf(DockerHealthcheckWaitStrategy.class, strategy);
    }

    @Test
    void shouldCreateListeningPortStrategy() {
        WaitStrategy strategy = WaitStrategyHelper.waitForListeningPort();
        assertInstanceOf(HostPortWaitStrategy.class, strategy);
    }

    @Test
    void shouldCreateHttpWaitStrategyWithPath() {
        WaitStrategy strategy = WaitStrategyHelper.waitForHttp(
                "/_cluster/health", 0, 0,
                false, false,
                null, null, null);
        assertInstanceOf(HttpWaitStrategy.class, strategy);
    }

    @Test
    void shouldCreateHttpWaitStrategyWithTls() {
        WaitStrategy strategy = WaitStrategyHelper.waitForHttp(
                "/_cluster/health", 9200, 200,
                true, true,
                null, null, null);
        assertInstanceOf(HttpWaitStrategy.class, strategy);
    }

    @Test
    void shouldCreateHttpWaitStrategyWithBasicAuth() {
        WaitStrategy strategy = WaitStrategyHelper.waitForHttp(
                "/_cluster/health", 9200, 200,
                true, true,
                "admin", "changeit", null);
        assertInstanceOf(HttpWaitStrategy.class, strategy);
    }

    @Test
    void shouldCreateHttpWaitStrategyWithResponseContains() {
        WaitStrategy strategy = WaitStrategyHelper.waitForHttp(
                "/_cluster/health", 9200, 200,
                false, false,
                null, null, "\"status\":\"green\"");
        assertInstanceOf(HttpWaitStrategy.class, strategy);
    }

    @Test
    void shouldCreateHttpWaitStrategyWithAllOptions() {
        WaitStrategy strategy = WaitStrategyHelper.waitForHttp(
                "/_cluster/health", 9200, 200,
                true, true,
                "admin", "changeit",
                "\"status\":\"green\"");
        assertInstanceOf(HttpWaitStrategy.class, strategy);
    }
}
