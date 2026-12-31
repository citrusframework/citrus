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

package org.citrusframework.selenium.endpoint;

import org.junit.jupiter.api.Test;
import org.openqa.selenium.WebDriver;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class SeleniumBrowserAddressTest {

    @Test
    void knowsOnlyRemoteServer() {
        SeleniumBrowser browser = new SeleniumBrowser();
        browser.getEndpointConfiguration().setStartPageUrl("http://localhost:8080");
        assertThat(browser.getEndpointAddress()).isNull();

        browser.getEndpointConfiguration().setRemoteServerUrl("http://localhost:4444/wd/hub");
        assertThat(browser.getEndpointAddress()).isEqualTo("http://localhost:4444/wd/hub");
    }

    @Test
    void doesNotKnowAddressOfCustomWebDriver() {
        SeleniumBrowser browser = new SeleniumBrowser();
        browser.getEndpointConfiguration().setRemoteServerUrl("http://localhost:4444/wd/hub");
        browser.getEndpointConfiguration().setWebDriver(mock(WebDriver.class));

        assertThat(browser.getEndpointAddress()).isNull();
    }

    @Test
    void doesNotKnowAddressOfWebDriverSetOnBrowser() {
        SeleniumBrowser browser = new SeleniumBrowser();
        browser.getEndpointConfiguration().setRemoteServerUrl("http://localhost:4444/wd/hub");
        browser.setWebDriver(mock(WebDriver.class));

        assertThat(browser.getEndpointAddress()).isNull();
    }

    @Test
    void knowsRemoteAddressAfterCustomWebDriverWasStopped() {
        SeleniumBrowser browser = new SeleniumBrowser();
        browser.getEndpointConfiguration().setRemoteServerUrl("http://localhost:4444/wd/hub");
        browser.setWebDriver(mock(WebDriver.class));
        assertThat(browser.getEndpointAddress()).isNull();

        browser.stop();
        assertThat(browser.getEndpointAddress()).isEqualTo("http://localhost:4444/wd/hub");
    }
}
