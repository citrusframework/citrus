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

import org.citrusframework.spi.ReferenceResolver;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.openqa.selenium.MutableCapabilities;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class SeleniumBrowserBuilderTest {

    @Test
    public void shouldResolveOptionsBeanReferenceAndImplicitWait() {
        ReferenceResolver referenceResolver = Mockito.mock(ReferenceResolver.class);
        MutableCapabilities options = new MutableCapabilities();
        when(referenceResolver.resolve("browserOptions", MutableCapabilities.class)).thenReturn(options);

        SeleniumBrowserBuilder builder = new SeleniumBrowserBuilder();
        builder.setReferenceResolver(referenceResolver);
        builder.setOptions("browserOptions");
        builder.setImplicitWait(2500L);

        SeleniumBrowser browser = builder.build();

        Assertions.assertSame(options, browser.getEndpointConfiguration().getOptions());
        Assertions.assertEquals(Long.valueOf(2500L), browser.getEndpointConfiguration().getImplicitWait());
        verify(referenceResolver).resolve("browserOptions", MutableCapabilities.class);
    }

    @Test
    public void shouldApplyDirectOptionsAndImplicitWait() {
        MutableCapabilities options = new MutableCapabilities();

        SeleniumBrowser browser = new SeleniumBrowserBuilder()
                .options(options)
                .implicitWait(1500L)
                .build();

        Assertions.assertSame(options, browser.getEndpointConfiguration().getOptions());
        Assertions.assertEquals(Long.valueOf(1500L), browser.getEndpointConfiguration().getImplicitWait());
    }
}
